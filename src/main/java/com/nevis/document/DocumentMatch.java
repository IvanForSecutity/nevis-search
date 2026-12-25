package com.nevis.document;

import java.time.Instant;
import java.util.UUID;

/** A document found by search, with the passage that matched best. */
public record DocumentMatch(Info document, String snippet) {

    /** A document without its content. */
    public record Info(UUID id, UUID clientId, String title, Instant createdAt) {
    }
}
