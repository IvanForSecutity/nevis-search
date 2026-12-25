package com.nevis.document;

import java.util.UUID;

public class DocumentNotFoundException extends RuntimeException {

    DocumentNotFoundException(UUID id) {
        super("Document " + id + " not found");
    }
}
