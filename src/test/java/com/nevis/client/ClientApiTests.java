package com.nevis.client;

import static org.assertj.core.api.Assertions.assertThat;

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
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestDatabase.class)
class ClientApiTests {

    static final String JOHN = """
            {"first_name": "John", "last_name": "Doe", "email": "john.doe@neviswealth.com",
             "description": "Retired teacher", "social_links": ["https://linkedin.com/in/johndoe"]}""";

    @Autowired
    MockMvcTester mvc;

    @Autowired
    JdbcClient jdbc;

    @BeforeEach
    void deleteClients() {
        jdbc.sql("truncate clients cascade").update();
    }

    @Test
    void createsClient() {
        var result = post(JOHN);

        assertThat(result).hasStatus(HttpStatus.CREATED);
        assertThat(result).bodyJson().isLenientlyEqualTo(JOHN);
        var id = jdbc.sql("select id from clients").query(UUID.class).single();
        assertThat(result).bodyJson().extractingPath("$.id").isEqualTo(id.toString());
        assertThat(result).hasHeader("Location", "/clients/" + id);
    }

    @Test
    void createsClientWithRequiredFieldsOnly() {
        var result = post("""
                {"first_name": "John", "last_name": "Doe", "email": "john@example.com"}""");

        assertThat(result).hasStatus(HttpStatus.CREATED);
        assertThat(result).bodyJson().extractingPath("$.description").isNull();
        assertThat(result).bodyJson().extractingPath("$.social_links").asArray().isEmpty();
    }

    @Test
    void rejectsDuplicateEmailIgnoringCase() {
        insertJohn();

        var result = post("""
                {"first_name": "Johnny", "last_name": "D", "email": "John.Doe@NevisWealth.com"}""");

        assertProblem(result, HttpStatus.CONFLICT);
        assertThat(jdbc.sql("select count(*) from clients").query(Integer.class).single()).isEqualTo(1);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            {"last_name": "Doe", "email": "a@b.com"}                                             | first_name
            {"first_name": " ", "last_name": "Doe", "email": "a@b.com"}                          | first_name
            {"first_name": "John", "email": "a@b.com"}                                           | last_name
            {"first_name": "John", "last_name": "Doe"}                                           | email
            {"first_name": "John", "last_name": "Doe", "email": "not-an-email"}                  | email
            {"first_name": "John", "last_name": "Doe", "email": "a@b.com", "social_links": [""]} | social_links[0]
            """)
    void rejectsInvalidClient(String body, String field) {
        var result = post(body);

        assertProblem(result, HttpStatus.BAD_REQUEST);
        assertThat(result).bodyJson().extractingPath("$.errors[*].field").asArray().containsExactly(field);
    }

    @Test
    void rejectsTooLongFields() {
        var link = "\"https://example.com\",";
        var result = post("""
                {"first_name": "%s", "last_name": "%s", "email": "%s@example.com", "description": "%s",
                 "social_links": ["%s", %s "https://example.com"]}""".formatted("x".repeat(201), "x".repeat(201),
                "x".repeat(5_000), "x".repeat(5_001), "x".repeat(2_001), link.repeat(19)));

        assertProblem(result, HttpStatus.BAD_REQUEST);
        assertThat(result).bodyJson().extractingPath("$.errors[*].field").asArray().containsExactlyInAnyOrder(
                "first_name", "last_name", "email", "description", "social_links", "social_links[0]");
    }

    @Test
    void rejectsMalformedJson() {
        assertProblem(post("{not json"), HttpStatus.BAD_REQUEST);
    }

    @Test
    void rejectsTextTheDatabaseCannotStore() {
        var result = post("""
                {"first_name": "John\\u0000", "last_name": "Doe", "email": "john@example.com"}""");

        assertProblem(result, HttpStatus.BAD_REQUEST);
    }

    @Test
    void rejectsBodyThatIsNotJson() {
        var result = mvc.post().uri("/clients").contentType(MediaType.TEXT_PLAIN).content("John").exchange();

        assertProblem(result, HttpStatus.UNSUPPORTED_MEDIA_TYPE);
    }

    @Test
    void createdClientIsSearchable() {
        assertThat(post(JOHN)).hasStatus(HttpStatus.CREATED);

        assertThat(mvc.get().uri("/search?q=NevisWealth").exchange()).bodyJson()
                .extractingPath("$[*].client.email").asArray().containsExactly("john.doe@neviswealth.com");
    }

    @Test
    void getsClient() {
        var id = insertJohn();

        var result = mvc.get().uri("/clients/{id}", id).exchange();

        assertThat(result).hasStatusOk();
        assertThat(result).bodyJson().isLenientlyEqualTo(JOHN);
        assertThat(result).bodyJson().extractingPath("$.id").isEqualTo(id.toString());
    }

    @Test
    void returnsNotFoundForUnknownClient() {
        assertProblem(mvc.get().uri("/clients/{id}", UUID.randomUUID()).exchange(), HttpStatus.NOT_FOUND);
    }

    @Test
    void rejectsIdThatIsNotAUuid() {
        assertProblem(mvc.get().uri("/clients/42").exchange(), HttpStatus.BAD_REQUEST);
    }

    private MvcTestResult post(String body) {
        return mvc.post().uri("/clients").contentType(MediaType.APPLICATION_JSON).content(body).exchange();
    }

    private UUID insertJohn() {
        return jdbc.sql("""
                insert into clients (first_name, last_name, email, description, social_links)
                values ('John', 'Doe', 'john.doe@neviswealth.com', 'Retired teacher',
                        '{https://linkedin.com/in/johndoe}')
                returning id""").query(UUID.class).single();
    }

    private static void assertProblem(MvcTestResult result, HttpStatus status) {
        assertThat(result).hasStatus(status).hasContentType(MediaType.APPLICATION_PROBLEM_JSON);
        assertThat(result).bodyJson().extractingPath("$.status").isEqualTo(status.value());
    }
}
