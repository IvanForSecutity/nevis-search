package com.nevis.search;

import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
class ClientService {

    /** @throws DuplicateEmailException if another client has this email, ignoring case */
    Client create(CreateClientRequest request) {
        throw new UnsupportedOperationException("Not implemented yet");
    }

    /** @throws ClientNotFoundException if there is no such client */
    Client get(UUID id) {
        throw new UnsupportedOperationException("Not implemented yet");
    }

    /**
     * Clients where every word of the query appears in the name, email or description, ignoring case.
     * Exact name or email matches come first, then partial name or email matches, then the rest.
     */
    List<Client> search(String query, int limit) {
        throw new UnsupportedOperationException("Not implemented yet");
    }
}
