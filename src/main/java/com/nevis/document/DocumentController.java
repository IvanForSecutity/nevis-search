package com.nevis.document;

import jakarta.validation.Valid;
import java.net.URI;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/clients/{clientId}/documents")
class DocumentController {

    private final DocumentService documents;

    DocumentController(DocumentService documents) {
        this.documents = documents;
    }

    @PostMapping
    ResponseEntity<Document> create(@PathVariable UUID clientId, @Valid @RequestBody CreateDocumentRequest request) {
        var document = documents.create(clientId, request);
        var location = URI.create("/clients/" + clientId + "/documents/" + document.id());
        return ResponseEntity.created(location).body(document);
    }

    @GetMapping("/{id}")
    Document get(@PathVariable UUID clientId, @PathVariable UUID id) {
        return documents.get(clientId, id);
    }

    @GetMapping("/{id}/summary")
    DocumentSummary summary(@PathVariable UUID clientId, @PathVariable UUID id) {
        return documents.summary(clientId, id);
    }
}
