package com.nevis.document;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import com.anthropic.client.AnthropicClient;
import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Runs the real SDK against a local server that plays the Claude API. */
class ClaudeSummarizerTests {

    HttpServer server;
    AnthropicClient claude;
    ClaudeSummarizer summarizer;
    int status = 200;
    String response;
    String receivedRequest;

    @BeforeEach
    void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/", exchange -> {
            receivedRequest = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            var body = response.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
        claude = AnthropicOkHttpClient.builder()
                .baseUrl("http://localhost:" + server.getAddress().getPort())
                .apiKey("test")
                .maxRetries(0)
                .build();
        summarizer = new ClaudeSummarizer(claude, "test-model", "test");
    }

    @AfterEach
    void stopServer() {
        server.stop(0);
    }

    @Test
    void sendsTheDocumentAndReturnsTheText() {
        response = message("end_turn", " A short bill. ");

        assertThat(summarizer.summarize("Bill, March", "Amount due 84.20 GBP")).isEqualTo("A short bill.");
        assertThat(receivedRequest).contains("test-model", "Bill, March", "Amount due 84.20 GBP");
    }

    @Test
    void sendsNothingWithoutAnApiKey() {
        response = message("end_turn", "A short bill.");
        summarizer = new ClaudeSummarizer(claude, "test-model", "");

        assertUnavailable();
        assertThat(receivedRequest).isNull();
    }

    @ParameterizedTest
    @CsvSource({"refusal, Partial", "max_tokens, Partial", "end_turn, ''"})
    void rejectsIncompleteAnswers(String stopReason, String text) {
        response = message(stopReason, text);

        assertUnavailable();
    }

    @ParameterizedTest
    @CsvSource({"401, authentication_error", "429, rate_limit_error", "500, api_error"})
    void reportsApiErrorsAsUnavailable(int status, String type) {
        this.status = status;
        response = """
                {"type": "error", "error": {"type": "%s", "message": "No"}}""".formatted(type);

        assertUnavailable();
    }

    @Test
    void reportsConnectionErrorsAsUnavailable() {
        server.stop(0);

        assertUnavailable();
    }

    private void assertUnavailable() {
        assertThatExceptionOfType(SummaryUnavailableException.class)
                .isThrownBy(() -> summarizer.summarize("Bill", "Text"));
    }

    private static String message(String stopReason, String text) {
        return """
                {"id": "msg_1", "type": "message", "role": "assistant", "model": "test-model",
                 "content": [{"type": "text", "text": "%s"}], "stop_reason": "%s", "stop_sequence": null,
                 "usage": {"input_tokens": 1, "output_tokens": 1}}""".formatted(text, stopReason);
    }
}
