package com.nevis.search;

import com.nevis.client.Client;

/** One search result. Documents will be added as a second type. */
public record SearchHit(String type, Client client) {

    static SearchHit of(Client client) {
        return new SearchHit("client", client);
    }
}
