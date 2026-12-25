package com.nevis.search;

class DuplicateEmailException extends RuntimeException {

    DuplicateEmailException(String email) {
        super("A client with email " + email + " already exists");
    }
}
