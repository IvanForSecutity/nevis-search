package com.nevis.error;

import java.util.UUID;

public class NotFoundException extends RuntimeException {

    /** @param type what was not found, e.g. "Client" */
    public NotFoundException(String type, UUID id) {
        super(type + " " + id + " not found");
    }
}
