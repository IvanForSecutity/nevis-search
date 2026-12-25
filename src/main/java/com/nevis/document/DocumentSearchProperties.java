package com.nevis.document;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("document-search")
record DocumentSearchProperties(double minSimilarity, double maxGap, List<RelatedTerms> relatedTerms) {

    /** A query that contains one of the queries also finds documents that contain one of the documents phrases. */
    record RelatedTerms(List<String> queries, List<String> documents) {
    }
}
