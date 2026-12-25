package com.nevis.document;

import com.anthropic.client.AnthropicClient;
import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
class SummaryConfiguration {

    /** Without a key the service still starts, and only summaries fail. */
    @Bean
    AnthropicClient anthropicClient(@Value("${summary.api-key}") String apiKey) {
        return AnthropicOkHttpClient.builder()
                .apiKey(apiKey)
                .timeout(Duration.ofSeconds(60)) // the caller is waiting
                .maxRetries(1)
                .build();
    }
}
