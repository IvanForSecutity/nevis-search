package com.nevis.document;

import com.anthropic.client.AnthropicClient;
import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import java.time.Duration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
class SummaryConfiguration {

    /** Reads the key from ANTHROPIC_API_KEY. Without one the service still starts, and only summaries fail. */
    @Bean
    AnthropicClient anthropicClient() {
        return AnthropicOkHttpClient.builder()
                .fromEnv()
                .timeout(Duration.ofSeconds(60)) // the caller is waiting
                .maxRetries(1)
                .build();
    }
}
