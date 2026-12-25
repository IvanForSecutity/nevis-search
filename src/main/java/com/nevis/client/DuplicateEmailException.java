package com.nevis.client;

public class DuplicateEmailException extends RuntimeException {

    DuplicateEmailException(String email) {
        super("A client with email " + email + " already exists");
    }
}
