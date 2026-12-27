package com.nevis.document;

import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.model.embedding.EmbeddingModel;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

/** Finds documents by meaning, keywords and related terms. DECISIONS.md explains why it needs all three. */
@Service
public class DocumentSearch {

    private final JdbcClient jdbc;
    private final EmbeddingModel embeddingModel;
    private final DocumentSearchProperties properties;

    /** Every query of the term list, paired with every phrase it is related to. */
    private final List<String> relatedQueries = new ArrayList<>();
    private final List<String> relatedPhrases = new ArrayList<>();

    DocumentSearch(JdbcClient jdbc, EmbeddingModel embeddingModel, DocumentSearchProperties properties) {
        this.jdbc = jdbc;
        this.embeddingModel = embeddingModel;
        this.properties = properties;
        for (var related : properties.relatedTerms()) {
            for (var query : related.queries()) {
                for (var phrase : related.documents()) {
                    relatedQueries.add(query);
                    relatedPhrases.add(phrase);
                }
            }
        }
    }

    record Passages(List<String> texts, List<String> embeddings) {
    }

    /** Takes seconds for long documents, so call it outside a transaction. */
    Passages prepare(String title, String content) {
        var passages = PassageSplitter.split(content);
        var embeddings = embeddingModel.embedAll(passages.stream()
                        .map(passage -> TextSegment.from(title + ". " + passage))
                        .toList())
                .content().stream()
                .map(embedding -> Arrays.toString(embedding.vector()))
                .toList();
        return new Passages(passages, embeddings);
    }

    /** Makes a saved document searchable. */
    void add(Document document, Passages passages) {
        jdbc.sql("""
                insert into document_passages (document_id, position, content, embedding, keywords)
                select :documentId, position, content, embedding::vector,
                       to_tsvector('english', :title || '. ' || content)
                from unnest(:passages::text[], :embeddings::text[]) with ordinality
                     as passage (content, embedding, position)""")
                .param("documentId", document.id())
                .param("title", document.title())
                .param("passages", passages.texts().toArray(String[]::new))
                .param("embeddings", passages.embeddings().toArray(String[]::new))
                .update();
    }

    /**
     * Documents with a passage that matches, best first. Each document appears once, with its best passage.
     * Passages that contain all words of the query, or a phrase related to it, come before those that are only similar.
     */
    public List<DocumentMatch> search(String query, int limit) {
        return jdbc.sql("""
                with query as (
                    select :embedding::vector as embedding,
                           plainto_tsquery('english', :query) || (
                               select coalesce(string_agg(phraseto_tsquery('english', phrase)::text, ' | '), '')::tsquery
                               from unnest(:relatedQueries::text[], :relatedPhrases::text[]) as related (query, phrase)
                               where to_tsvector('english', :query) @@ plainto_tsquery('english', related.query)
                           ) as keywords
                ), scored as (
                    select passage.document_id, passage.position, passage.content,
                           1 - (passage.embedding <=> query.embedding) as similarity,
                           passage.keywords @@ query.keywords as has_keywords
                    from document_passages passage cross join query
                ), best_passages as (
                    select distinct on (document_id) *
                    from scored
                    where has_keywords
                       or similarity >= greatest(:minSimilarity, (select max(similarity) from scored) - :maxGap)
                    order by document_id, has_keywords desc, similarity desc, position
                )
                select document.id, document.client_id, document.title, document.created_at, passage.content as snippet
                from best_passages passage join documents document on document.id = passage.document_id
                order by passage.has_keywords desc, passage.similarity desc, document.id
                limit :limit""")
                .param("embedding", Arrays.toString(embeddingModel.embed(query).content().vector()))
                .param("query", query)
                .param("relatedQueries", relatedQueries.toArray(String[]::new))
                .param("relatedPhrases", relatedPhrases.toArray(String[]::new))
                .param("minSimilarity", properties.minSimilarity())
                .param("maxGap", properties.maxGap())
                .param("limit", limit)
                .query(DocumentSearch::toMatch)
                .list();
    }

    private static DocumentMatch toMatch(ResultSet row, int rowNumber) throws SQLException {
        var document = new DocumentMatch.Info(
                row.getObject("id", UUID.class),
                row.getObject("client_id", UUID.class),
                row.getString("title"),
                row.getObject("created_at", OffsetDateTime.class).toInstant());
        return new DocumentMatch(document, row.getString("snippet"));
    }
}
