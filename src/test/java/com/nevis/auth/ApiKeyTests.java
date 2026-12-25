package com.nevis.auth;

import static org.assertj.core.api.Assertions.assertThat;

import com.nevis.TestDatabase;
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

/** All other tests run without a configured key, which shows that the API is open then. */
@SpringBootTest(properties = "api-key=correct-key")
@AutoConfigureMockMvc
@Import(TestDatabase.class)
class ApiKeyTests {

    @Autowired
    MockMvcTester mvc;

    @Autowired
    JdbcClient jdbc;

    @Test
    void acceptsTheCorrectKey() {
        assertThat(mvc.get().uri("/search?q=John").header("X-API-Key", "correct-key")).hasStatusOk();
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "wrong", "correct-key-2", "CORRECT-KEY"})
    void rejectsAWrongKey(String key) {
        assertUnauthorized(mvc.get().uri("/search?q=John").header("X-API-Key", key).exchange());
    }

    @ParameterizedTest
    @ValueSource(strings = {"/search?q=John", "/clients/42", "/unknown", "/openapi.yaml/", "/openapi.yaml/../search?q=John"})
    void rejectsAMissingKey(String uri) {
        assertUnauthorized(mvc.get().uri(uri).exchange());
    }

    @Test
    void savesNothingWithoutAKey() {
        assertUnauthorized(mvc.post().uri("/clients").contentType(MediaType.APPLICATION_JSON).content("""
                {"first_name": "John", "last_name": "Doe", "email": "no-key@example.com"}""").exchange());

        assertThat(jdbc.sql("select count(*) from clients where email = 'no-key@example.com'")
                .query(Integer.class).single()).isZero();
    }

    @Test
    void apiDescriptionNeedsNoKey() {
        assertThat(mvc.get().uri("/openapi.yaml")).hasStatusOk();
    }

    private static void assertUnauthorized(MvcTestResult result) {
        assertThat(result).hasStatus(HttpStatus.UNAUTHORIZED).hasContentType(MediaType.APPLICATION_PROBLEM_JSON);
        assertThat(result).bodyJson().extractingPath("$.status").isEqualTo(401);
    }
}
