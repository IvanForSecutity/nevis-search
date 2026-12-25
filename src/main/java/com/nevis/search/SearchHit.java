package com.nevis.search;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.nevis.client.Client;
import com.nevis.document.DocumentMatch;

/** One search result: either a client, or a document with a snippet. Fields of the other type are left out. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record SearchHit(String type, Client client, DocumentMatch.Info document, String snippet) {

    static SearchHit of(Client client) {
        return new SearchHit("client", client, null, null);
    }

    static SearchHit of(DocumentMatch match) {
        return new SearchHit("document", null, match.document(), match.snippet());
    }
}
