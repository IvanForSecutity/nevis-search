package com.nevis.search;

import static org.assertj.core.api.Assertions.assertThat;

import com.nevis.TestDatabase;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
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

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestDatabase.class)
class ClientSearchTests {

    @Autowired
    MockMvcTester mvc;

    @Autowired
    JdbcClient jdbc;

    @BeforeEach
    void insertClients() {
        jdbc.sql("truncate clients cascade").update();
        insert("John", "Doe", "john.doe@neviswealth.com", "Retired teacher");
        insert("Anna", "Smith", "anna@example.com", "Saves 50% of her salary");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "NevisWealth", // part of the email, other case
            "john", "Doe", "John Doe", // name
            "teach", // part of the description
            "doe john", // any word order
            "john teacher", // words from different fields
            "  john   doe  " // extra spaces
    })
    void findsClient(String query) {
        assertFinds(search(query), "john.doe@neviswealth.com");
    }

    @Test
    void returnsTheWholeClient() {
        assertThat(search("NevisWealth")).bodyJson().isLenientlyEqualTo("""
                [{"type": "client", "client": {"first_name": "John", "last_name": "Doe",
                  "email": "john.doe@neviswealth.com", "description": "Retired teacher", "social_links": []}}]""");
    }

    @ParameterizedTest
    @ValueSource(strings = {"nobody", "john smith"}) // the second matches no single client on every word
    void returnsEmptyListIfNothingMatches(String query) {
        assertFinds(search(query));
    }

    @Test
    void treatsWildcardsAsPlainText() {
        assertFinds(search("50%"), "anna@example.com");
        assertFinds(search("j_hn"));
        assertFinds(search("\\"));
    }

    @Test
    void ranksExactThenPartialNameOrEmailThenDescription() {
        insert("Eve", "Hall", "eve@example.com", "Sister of Mark");
        insert("Zoe", "Markham", "zoe@example.com", null);
        insert("Mark", "Young", "my@example.com", null);

        assertFinds(search("mark"), "my@example.com", "zoe@example.com", "eve@example.com");
    }

    @Test
    void returnsTenClientsByDefault() {
        for (int i = 0; i < 12; i++) {
            insert("Sam", "Lee", "sam" + i + "@example.com", null);
        }

        assertThat(search("sam")).bodyJson().extractingPath("$").asArray().hasSize(10);
    }

    @Test
    void limitKeepsTheBestMatches() {
        insert("Eve", "Hall", "eve@example.com", "Sister of Mark");
        insert("Mark", "Young", "my@example.com", null);

        assertFinds(mvc.get().uri("/search?q=mark&limit=1").exchange(), "my@example.com");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "/search", "/search?q=", "/search?q=%20", "/search?q=a&limit=0", "/search?q=a&limit=101",
            "/search?q=a&limit=abc",
            "/search?q=%E2%80%83", // a Unicode space
            "/search?q=%00"
    })
    void rejectsInvalidRequest(String uri) {
        assertThat(mvc.get().uri(java.net.URI.create(uri)).exchange())
                .hasStatus(HttpStatus.BAD_REQUEST)
                .hasContentType(MediaType.APPLICATION_PROBLEM_JSON);
    }

    private MvcTestResult search(String query) {
        return mvc.get().uri("/search?q={q}", query).exchange();
    }

    private static void assertFinds(MvcTestResult result, String... emails) {
        assertThat(result).hasStatusOk();
        assertThat(result).bodyJson().extractingPath("$[*].client.email").asArray()
                .containsExactly((Object[]) emails);
    }

    private void insert(String firstName, String lastName, String email, String description) {
        jdbc.sql("insert into clients (first_name, last_name, email, description) values (?, ?, ?, ?)")
                .params(firstName, lastName, email, description)
                .update();
    }
}
