package com.nevis.document;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.nevis.TestDatabase;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestDatabase.class)
class DocumentSummaryTests {

    @MockitoBean
    Summarizer summarizer;

    @Autowired
    MockMvcTester mvc;

    @Autowired
    JdbcClient jdbc;

    UUID clientId;
    UUID documentId;

    @BeforeEach
    void insertDocument() {
        jdbc.sql("truncate clients cascade").update();
        clientId = jdbc.sql("insert into clients (first_name, last_name, email) values ('A', 'B', 'a@b.com') returning id")
                .query(UUID.class).single();
        documentId = jdbc.sql("insert into documents (client_id, title, content) values (?, 'Bill', 'Text') returning id")
                .param(clientId).query(UUID.class).single();
    }

    @Test
    void writesTheSummaryOnceAndStoresIt() {
        when(summarizer.summarize("Bill", "Text")).thenReturn("A short bill.");

        assertSummary(summary(documentId), "A short bill.");
        assertSummary(summary(documentId), "A short bill.");

        verify(summarizer, times(1)).summarize(any(), any());
    }

    @Test
    void keepsTheSummaryThatWasStoredFirst() {
        when(summarizer.summarize("Bill", "Text")).thenAnswer(call -> {
            // Another request finishes while this one is still waiting for its summary.
            jdbc.sql("update documents set summary = 'First.' where id = ?").param(documentId).update();
            return "Second.";
        });

        assertSummary(summary(documentId), "First.");
        assertSummary(summary(documentId), "First.");
    }

    @Test
    void failsIfTheSummaryIsUnavailableAndWorksLater() {
        when(summarizer.summarize("Bill", "Text"))
                .thenThrow(new SummaryUnavailableException(new RuntimeException("secret detail")))
                .thenReturn("A short bill.");

        var failed = summary(documentId);
        assertThat(failed).hasStatus(HttpStatus.SERVICE_UNAVAILABLE)
                .hasContentType(MediaType.APPLICATION_PROBLEM_JSON)
                .bodyText().doesNotContain("secret detail");

        assertSummary(summary(documentId), "A short bill.");
    }

    @Test
    void returnsNotFoundForUnknownDocument() {
        assertThat(summary(UUID.randomUUID())).hasStatus(HttpStatus.NOT_FOUND);
        verifyNoInteractions(summarizer);
    }

    @Test
    void uploadDoesNotWriteASummary() {
        var result = mvc.post().uri("/clients/{id}/documents", clientId).contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"title": "Letter", "content": "Text"}""").exchange();

        assertThat(result).hasStatus(HttpStatus.CREATED);
        verifyNoInteractions(summarizer);
    }

    private MvcTestResult summary(UUID id) {
        return mvc.get().uri("/clients/{client}/documents/{id}/summary", clientId, id).exchange();
    }

    private static void assertSummary(MvcTestResult result, String summary) {
        assertThat(result).hasStatusOk();
        assertThat(result).bodyJson().extractingPath("$.summary").isEqualTo(summary);
    }
}
