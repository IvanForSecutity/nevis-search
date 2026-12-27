package com.nevis.document;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.nevis.TestDatabase;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestDatabase.class)
class DocumentApiTests {

    static final String BILL = """
            {"title": "Electricity bill, March", "content": "Utility bill issued by Northern Power"}""";

    @Autowired
    MockMvcTester mvc;

    @Autowired
    JdbcClient jdbc;

    @MockitoSpyBean
    DocumentSearch search;

    UUID clientId;

    @BeforeEach
    void insertClient() {
        jdbc.sql("truncate clients cascade").update();
        clientId = insertClient("john@example.com");
    }

    @Test
    void createsDocument() {
        var result = post(clientId, BILL);

        assertThat(result).hasStatus(HttpStatus.CREATED);
        assertThat(result).bodyJson().isLenientlyEqualTo(BILL);
        assertThat(result).bodyJson().extractingPath("$.client_id").isEqualTo(clientId.toString());
        assertThat(result).bodyJson().extractingPath("$.created_at").asString().endsWith("Z");
        var id = jdbc.sql("select id from documents").query(UUID.class).single();
        assertThat(result).bodyJson().extractingPath("$.id").isEqualTo(id.toString());
        assertThat(result).hasHeader("Location", "/clients/" + clientId + "/documents/" + id);
    }

    @Test
    void getsTheDocumentThatWasCreated() throws Exception {
        var created = post(clientId, BILL);
        assertThat(created).hasStatus(HttpStatus.CREATED);

        var result = mvc.get().uri(created.getResponse().getHeader("Location")).exchange();

        assertThat(result).hasStatusOk();
        assertThat(result).bodyJson().isEqualTo(created.getResponse().getContentAsString(), JsonCompareMode.STRICT);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            {"content": "Text"}               | title
            {"title": " ", "content": "Text"} | title
            {"title": "Bill"}                 | content
            {"title": "Bill", "content": ""}  | content
            """)
    void rejectsInvalidDocument(String body, String field) {
        var result = post(clientId, body);

        assertProblem(result, HttpStatus.BAD_REQUEST);
        assertThat(result).bodyJson().extractingPath("$.errors[*].field").asArray().containsExactly(field);
    }

    @Test
    void rejectsTooLongDocument() {
        var result = post(clientId, """
                {"title": "%s", "content": "%s"}""".formatted("x".repeat(501), "x".repeat(20_001)));

        assertProblem(result, HttpStatus.BAD_REQUEST);
        assertThat(result).bodyJson().extractingPath("$.errors[*].field").asArray()
                .containsExactlyInAnyOrder("title", "content");
    }

    @Test
    void acceptsTheLargestDocumentWithEveryCharacterEscaped() {
        assertThat(post(clientId, """
                {"title": "%s", "content": "%s"}""".formatted("\\u00e9".repeat(500), "\\u00e9".repeat(20_000))))
                .hasStatus(HttpStatus.CREATED);
    }

    @Test
    void rejectsTooLargeRequest() {
        assertProblem(post(clientId, """
                {"title": "Bill", "content": "%s"}""".formatted("x".repeat(600_000))), HttpStatus.CONTENT_TOO_LARGE);
    }

    @Test
    void savesNothingIfTheDocumentCannotBeMadeSearchable() {
        doThrow(new IllegalStateException()).when(search).add(any(), any());

        assertProblem(post(clientId, BILL), HttpStatus.INTERNAL_SERVER_ERROR);
        assertThat(jdbc.sql("select count(*) from documents").query(Integer.class).single()).isZero();
    }

    @Test
    void rejectsDocumentForUnknownClientBeforeTheSlowPart() {
        assertProblem(post(UUID.randomUUID(), BILL), HttpStatus.NOT_FOUND);
        verify(search, never()).prepare(any(), any());
    }

    @Test
    void returnsNotFoundForUnknownDocument() {
        assertProblem(get(clientId, UUID.randomUUID()), HttpStatus.NOT_FOUND);
    }

    @Test
    void returnsNotFoundForDocumentOfAnotherClient() {
        var anotherClient = insertClient("anna@example.com");
        var id = jdbc.sql("insert into documents (client_id, title, content) values (?, 'Bill', 'Text') returning id")
                .param(anotherClient).query(UUID.class).single();

        assertThat(get(anotherClient, id)).hasStatusOk();
        assertProblem(get(clientId, id), HttpStatus.NOT_FOUND);
    }

    @Test
    void rejectsIdsThatAreNotUuids() {
        assertProblem(mvc.get().uri("/clients/42/documents/" + UUID.randomUUID()).exchange(), HttpStatus.BAD_REQUEST);
        assertProblem(mvc.get().uri("/clients/" + clientId + "/documents/42").exchange(), HttpStatus.BAD_REQUEST);
    }

    private MvcTestResult post(UUID client, String body) {
        return mvc.post().uri("/clients/{id}/documents", client)
                .contentType(MediaType.APPLICATION_JSON).content(body).exchange();
    }

    private MvcTestResult get(UUID client, UUID id) {
        return mvc.get().uri("/clients/{client}/documents/{id}", client, id).exchange();
    }

    private UUID insertClient(String email) {
        return jdbc.sql("insert into clients (first_name, last_name, email) values ('A', 'B', ?) returning id")
                .param(email).query(UUID.class).single();
    }

    private static void assertProblem(MvcTestResult result, HttpStatus status) {
        assertThat(result).hasStatus(status).hasContentType(MediaType.APPLICATION_PROBLEM_JSON);
    }
}
