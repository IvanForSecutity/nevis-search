package com.nevis.document;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** The limits keep uploads to a few seconds, because every passage is embedded together with the title. */
public record CreateDocumentRequest(
        @NotBlank @Size(max = 500) String title,
        @NotBlank @Size(max = 100_000) String content) {
}
