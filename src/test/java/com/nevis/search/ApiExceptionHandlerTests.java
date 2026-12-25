package com.nevis.search;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

class ApiExceptionHandlerTests {

    @RestController
    static class FailingController {

        @GetMapping("/fail")
        String fail() {
            throw new IllegalStateException("secret detail");
        }
    }

    @Test
    void hidesDetailsOfUnexpectedErrors() {
        var mvc = MockMvcTester.of(List.of(new FailingController()),
                builder -> builder.setControllerAdvice(new ApiExceptionHandler()).build());

        assertThat(mvc.get().uri("/fail").exchange())
                .hasStatus(HttpStatus.INTERNAL_SERVER_ERROR)
                .hasContentType(MediaType.APPLICATION_PROBLEM_JSON)
                .bodyText().contains("Unexpected error").doesNotContain("secret detail");
    }
}
