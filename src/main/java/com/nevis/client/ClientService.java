package com.nevis.client;

import com.nevis.error.NotFoundException;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

@Service
public class ClientService {

    private final JdbcClient jdbc;

    ClientService(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** @throws DuplicateEmailException if another client has this email, ignoring case */
    Client create(CreateClientRequest request) {
        var socialLinks = request.socialLinks() == null ? List.<String>of() : request.socialLinks();
        try {
            return jdbc.sql("""
                    insert into clients (first_name, last_name, email, description, social_links)
                    values (:firstName, :lastName, :email, :description, :socialLinks)
                    returning *""")
                    .param("firstName", request.firstName())
                    .param("lastName", request.lastName())
                    .param("email", request.email())
                    .param("description", request.description())
                    .param("socialLinks", socialLinks.toArray(String[]::new))
                    .query(ClientService::toClient)
                    .single();
        } catch (DuplicateKeyException e) {
            throw new DuplicateEmailException(request.email());
        }
    }

    /** @throws NotFoundException if there is no such client */
    public Client get(UUID id) {
        return jdbc.sql("select * from clients where id = :id")
                .param("id", id)
                .query(ClientService::toClient)
                .optional()
                .orElseThrow(() -> new NotFoundException("Client", id));
    }

    /**
     * Clients where every word of the query appears in the name, email or description, ignoring case.
     * Exact name or email matches come first, then partial name or email matches, then the rest.
     */
    public List<Client> search(String query, int limit) {
        var words = List.of(query.strip().split("\\s+"));
        // One condition per word, because "ilike all (array)" can't use the trigram index.
        var everyWordMatches = IntStream.rangeClosed(1, words.size())
                .mapToObj(i -> "search_text ilike (:patterns::text[])[" + i + "]")
                .collect(Collectors.joining(" and "));
        return jdbc.sql("""
                select * from clients
                where %s
                order by
                    case
                        when lower(:query) in (lower(first_name), lower(last_name),
                                               lower(first_name || ' ' || last_name), lower(email)) then 1
                        when first_name || ' ' || last_name || ' ' || email ilike all (:patterns) then 2
                        else 3
                    end,
                    last_name, first_name, id
                limit :limit""".formatted(everyWordMatches))
                .param("patterns", words.stream().map(ClientService::containsPattern).toArray(String[]::new))
                .param("query", String.join(" ", words))
                .param("limit", limit)
                .query(ClientService::toClient)
                .list();
    }

    /** Escapes the wildcards of "like", so they match as plain text. */
    private static String containsPattern(String word) {
        return "%" + word.replaceAll("([\\\\%_])", "\\\\$1") + "%";
    }

    private static Client toClient(ResultSet row, int rowNumber) throws SQLException {
        return new Client(
                row.getObject("id", UUID.class),
                row.getString("first_name"),
                row.getString("last_name"),
                row.getString("email"),
                row.getString("description"),
                List.of((String[]) row.getArray("social_links").getArray()));
    }
}
