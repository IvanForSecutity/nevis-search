package com.nevis.client;

import java.util.UUID;

public class ClientNotFoundException extends RuntimeException {

    ClientNotFoundException(UUID id) {
        super("Client " + id + " not found");
    }
}
