package com.nevis.search;

import static org.assertj.core.api.Assertions.assertThat;

import com.nevis.TestDatabase;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.json.JsonMapper;

/** Uses the real embedding model, so these tests check what search really finds. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestDatabase.class)
class DocumentSearchTests {

    static final String FILLER = """
            Personal data is processed in line with applicable data protection law. We keep records for as long \
            as we are required to do so and restrict access to people who need it for their work. Requests \
            should be sent to the data protection officer at our registered office.

            """;

    @Autowired
    MockMvcTester mvc;

    @Autowired
    JdbcClient jdbc;

    @Autowired
    JsonMapper json;

    UUID clientId;

    @BeforeEach
    void uploadDocuments() {
        jdbc.sql("truncate clients cascade").update();
        clientId = insertClient("Anna", "anna@example.com", null);
        upload("Electricity bill, March", """
                Utility bill issued by Northern Power to John Doe, 12 High Street, Leeds LS1 4AB. \
                Billing period 1 to 31 March. Usage 312 kWh. Amount due 84.20 GBP by 15 April.""");
        upload("Passport copy", """
                Certified copy of a British passport. Surname Doe, given names John Michael. \
                Date of birth 4 May 1971. Date of expiry 12 June 2031. Certified as a true copy of the original.""");
        upload("Invoice INV-2291", """
                Invoice INV-2291 for the annual advisory fee. Services: financial planning and portfolio review. \
                Net 2,400 GBP, VAT 480 GBP, payable within 30 days.""");
        upload("Last will and testament", """
                I revoke all previous wills. I appoint my wife as executor. I leave my house to my wife \
                and the remainder of my estate in equal shares to my two children.""");
        upload("Letter from solicitor, business sale", """
                We confirm that Mrs Khan received 1.8 million GBP on completion of the sale of her shares \
                in Khan Logistics Ltd. The proceeds were paid from our client account to her on 3 July.""");
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            address proof          | Electricity bill, March
            Proof of Address       | Electricity bill, March
            who inherits the house | Last will and testament
            sold the company       | Letter from solicitor, business sale
            INV-2291               | Invoice INV-2291
            """)
    void findsDocument(String query, String title) {
        assertFindsDocuments(search(query), title);
    }

    @ParameterizedTest
    @ValueSource(strings = {"quantum physics", "chocolate cake recipe", "asdfgh"})
    void returnsEmptyListForUnrelatedQuery(String query) {
        var result = search(query);

        assertThat(result).hasStatusOk();
        assertThat(result).bodyJson().extractingPath("$").asArray().isEmpty();
    }

    @Test
    void leavesOutDocumentsMuchLessSimilarThanTheBestOne() {
        upload("Company accounts", "The company made a profit of 80,000 GBP last year.");

        // Without the solicitor's letter, the accounts would be similar enough.
        assertFindsDocuments(search("selling a business"), "Letter from solicitor, business sale");
    }

    @Test
    void searchesTitles() {
        upload("Zebra folder", "Nothing special here.");

        assertFindsDocuments(search("zebra"), "Zebra folder");
    }

    @Test
    void returnsTheDocumentWithASnippetButNotItsContent() {
        var result = search("INV-2291");

        assertThat(result).bodyJson().extractingPath("$[0].type").isEqualTo("document");
        assertThat(result).bodyJson().extractingPath("$[0].document").asMap()
                .containsOnlyKeys("id", "client_id", "title", "created_at")
                .containsEntry("client_id", clientId.toString());
        assertThat(result).bodyJson().extractingPath("$[0].snippet").asString().contains("annual advisory fee");
        assertThat(result).bodyJson().doesNotHavePath("$[0].client");
    }

    @Test
    void returnsALongDocumentOnceWithItsBestPassage() {
        var filler = FILLER.repeat(12);
        upload("Yearly letter", filler + "Early repayment charges apply to the mortgage.\n\n" + filler);

        // The title belongs to every passage, so every passage matches.
        assertFindsFirstAndOnce(search("yearly letter"), "Yearly letter");

        var result = search("early repayment charges");
        assertFindsFirstAndOnce(result, "Yearly letter");
        assertThat(result).bodyJson().extractingPath("$[0].snippet").asString()
                .contains("Early repayment charges")
                .hasSizeLessThan(filler.length());
    }

    @Test
    void showsTheBestOfSeveralMatchingPassages() {
        upload("Yearly letter", "This page does not cover your mortgage.\n\n" + FILLER.repeat(3)
                + "The mortgage balance is 240,000 GBP. The mortgage rate is fixed until 2029.");

        assertThat(search("mortgage")).bodyJson().extractingPath("$[0].snippet").asString()
                .contains("mortgage balance");
    }

    @Test
    void returnsClientsFirstAndLimitsEachType() {
        insertClient("Bob", "bob@example.com", "Paid invoice INV-2291");
        insertClient("Carl", "carl@example.com", "Disputes invoice INV-2291");
        upload("Reminder", "Invoice INV-2291 is overdue.");

        assertThat(search("INV-2291")).bodyJson().extractingPath("$[*].type").asArray()
                .containsExactly("client", "client", "document", "document");
        assertThat(mvc.get().uri("/search?q=INV-2291&limit=1").exchange()).bodyJson()
                .extractingPath("$[*].type").asArray().containsExactly("client", "document");
    }

    private MvcTestResult search(String query) {
        return mvc.get().uri("/search?q={q}", query).exchange();
    }

    private static void assertFindsDocuments(MvcTestResult result, String... titles) {
        assertThat(result).hasStatusOk();
        assertThat(result).bodyJson().extractingPath("$[*].document.title").asArray()
                .containsExactly((Object[]) titles);
    }

    /** Allows weaker matches after the expected document. */
    private static void assertFindsFirstAndOnce(MvcTestResult result, String title) {
        assertThat(result).bodyJson().extractingPath("$[*].document.title").asArray()
                .startsWith(title).containsOnlyOnce(title);
    }

    private void upload(String title, String content) {
        var result = mvc.post().uri("/clients/{id}/documents", clientId).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("title", title, "content", content))).exchange();
        assertThat(result).hasStatus(HttpStatus.CREATED);
    }

    private UUID insertClient(String firstName, String email, String description) {
        return jdbc.sql("""
                insert into clients (first_name, last_name, email, description) values (?, 'Lee', ?, ?)
                returning id""").params(firstName, email, description).query(UUID.class).single();
    }
}
