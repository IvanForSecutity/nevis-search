package com.nevis.document;

import com.nevis.client.ClientNotFoundException;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

@Service
class DocumentService {

    private final JdbcClient jdbc;
    private final DocumentSearch search;
    private final Summarizer summarizer;
    private final TransactionTemplate transaction;

    DocumentService(
            JdbcClient jdbc, DocumentSearch search, Summarizer summarizer, TransactionTemplate transaction) {
        this.jdbc = jdbc;
        this.search = search;
        this.summarizer = summarizer;
        this.transaction = transaction;
    }

    /**
     * Saves the document and makes it searchable.
     *
     * @throws ClientNotFoundException if there is no such client
     */
    Document create(UUID clientId, CreateDocumentRequest request) {
        var passages = search.prepare(request.title(), request.content());
        return transaction.execute(status -> {
            var document = insert(clientId, request);
            search.add(document, passages);
            return document;
        });
    }

    private Document insert(UUID clientId, CreateDocumentRequest request) {
        // Selecting from clients inserts nothing if the client doesn't exist.
        return jdbc.sql("""
                insert into documents (client_id, title, content)
                select id, :title, :content from clients where id = :clientId
                returning *""")
                .param("clientId", clientId)
                .param("title", request.title())
                .param("content", request.content())
                .query(DocumentService::toDocument)
                .optional()
                .orElseThrow(() -> new ClientNotFoundException(clientId));
    }

    /** @throws DocumentNotFoundException if this client has no such document */
    Document get(UUID clientId, UUID id) {
        return jdbc.sql("select * from documents where id = :id and client_id = :clientId")
                .param("id", id)
                .param("clientId", clientId)
                .query(DocumentService::toDocument)
                .optional()
                .orElseThrow(() -> new DocumentNotFoundException(id));
    }

    /**
     * Writes the summary on the first request and stores it for later ones.
     *
     * @throws DocumentNotFoundException if this client has no such document
     * @throws SummaryUnavailableException if the summary can't be written right now
     */
    DocumentSummary summary(UUID clientId, UUID id) {
        var document = get(clientId, id);
        var summary = jdbc.sql("select summary from documents where id = :id")
                .param("id", id)
                .query(String.class)
                .optional()
                .orElseGet(() -> writeSummary(document));
        return new DocumentSummary(summary);
    }

    private String writeSummary(Document document) {
        var summary = summarizer.summarize(document.title(), document.content());
        // If another request stored a summary in the meantime, keep that one, so everyone sees the same text.
        return jdbc.sql("update documents set summary = coalesce(summary, :summary) where id = :id returning summary")
                .param("summary", summary)
                .param("id", document.id())
                .query(String.class)
                .single();
    }

    private static Document toDocument(ResultSet row, int rowNumber) throws SQLException {
        return new Document(
                row.getObject("id", UUID.class),
                row.getObject("client_id", UUID.class),
                row.getString("title"),
                row.getString("content"),
                row.getObject("created_at", OffsetDateTime.class).toInstant());
    }
}
