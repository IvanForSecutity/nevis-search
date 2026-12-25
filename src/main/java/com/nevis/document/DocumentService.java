package com.nevis.document;

import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class DocumentService {

    /**
     * Saves the document and makes it searchable.
     *
     * @throws com.nevis.client.ClientNotFoundException if there is no such client
     */
    Document create(UUID clientId, CreateDocumentRequest request) {
        throw new UnsupportedOperationException("Not implemented yet");
    }

    /** @throws DocumentNotFoundException if this client has no such document */
    Document get(UUID clientId, UUID id) {
        throw new UnsupportedOperationException("Not implemented yet");
    }

    /**
     * Writes the summary on the first request and stores it for later ones.
     *
     * @throws DocumentNotFoundException if this client has no such document
     * @throws SummaryUnavailableException if the summary can't be written right now
     */
    DocumentSummary summary(UUID clientId, UUID id) {
        throw new UnsupportedOperationException("Not implemented yet");
    }

    /** Documents that match by meaning, keywords or the term list, best first. Each document appears once. */
    public List<DocumentMatch> search(String query, int limit) {
        return List.of(); // Not implemented yet. Doesn't throw, so client search keeps working.
    }
}
