package com.nevis.document;

import dev.langchain4j.model.embedding.EmbeddingModel;
import dev.langchain4j.model.embedding.onnx.bgesmallenv15.BgeSmallEnV15EmbeddingModel;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(DocumentSearchProperties.class)
class DocumentSearchConfiguration {

    /** Runs inside this service, so document text is never sent anywhere. */
    @Bean
    EmbeddingModel embeddingModel() {
        return new BgeSmallEnV15EmbeddingModel();
    }
}
