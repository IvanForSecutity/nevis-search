package com.nevis.auth;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/** Requires the configured key in the X-API-Key header. Without a configured key, the API is open. */
@Component
class ApiKeyFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(ApiKeyFilter.class);

    private final String apiKey;

    ApiKeyFilter(@Value("${api-key}") String apiKey) {
        this.apiKey = apiKey;
        if (apiKey.isBlank()) {
            log.warn("NEVIS_API_KEY is not set, so anyone who can reach this service can read and add data");
        }
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return apiKey.isBlank() || "/openapi.yaml".equals(request.getRequestURI());
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (isCorrect(request.getHeader("X-API-Key"))) {
            chain.doFilter(request, response);
            return;
        }
        response.setStatus(HttpStatus.UNAUTHORIZED.value());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.getWriter().write("""
                {"detail":"The X-API-Key header is missing or wrong","status":401,"title":"Unauthorized"}""");
    }

    private boolean isCorrect(String key) {
        // Takes the same time wherever the keys differ, so response times don't help to guess the key.
        return key != null && MessageDigest.isEqual(
                key.getBytes(StandardCharsets.UTF_8), apiKey.getBytes(StandardCharsets.UTF_8));
    }
}
