package com.nevis.search;

import java.util.UUID;

class ClientNotFoundException extends RuntimeException {

    ClientNotFoundException(UUID id) {
        super("Client " + id + " not found");
    }
}
