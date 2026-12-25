# nevis-search
Nevis Home Assignment: an API for wealth advisors to store clients and their documents, and to search both.

- [Live version](#live-version)
- [Run it](#run-it)
- [Try it](#try-it)
- [Endpoints](#endpoints)
- [Tests](#tests)
- [Tech decisions](#tech-decisions)
- [Design decisions](#design-decisions)

## Live version

The API runs at `https://nevis-search-689332053542.europe-west1.run.app`, on Google Cloud Run with a Neon Postgres database. Every request needs an API key, which I send separately:

```bash
API_KEY=paste-the-key-here
```

```bash
curl 'https://nevis-search-689332053542.europe-west1.run.app/search?q=NevisWealth' -H "X-API-Key: $API_KEY"
```

- The [API description](https://nevis-search-689332053542.europe-west1.run.app/openapi.yaml) needs no key.
- The first request after a quiet period can take about 20 seconds, because the service sleeps when nobody uses it.
- It has no Claude API key, so summaries return 503. To try them, run the service locally with your own key.
- Please add only made-up data, because everyone with the key can see it.

## Run it

You need Docker, with ports 8080 and 5432 free.

```bash
docker compose up --build
```

The API is ready at `http://localhost:8080` when the log says `Started NevisSearchApplication`. The first start takes longer, because it downloads the dependencies.

- **Other ports:** set `APP_PORT` or `DB_PORT`, e.g. `APP_PORT=8081 docker compose up --build`.
- **Summaries (optional):** they need a Claude API key. Put `ANTHROPIC_API_KEY=your-key` in a file named `.env` in this folder. Everything else works without it.
- **API key (optional):** set `NEVIS_API_KEY` the same way to require it on every request, in the `X-API-Key` header. Without it the API is open, which is fine locally.
- **Start over with an empty database:** `docker compose down -v`.

## Try it

The database starts empty, so first add a client:

```bash
curl localhost:8080/clients -H 'Content-Type: application/json' \
  -d '{"first_name": "John", "last_name": "Doe", "email": "john.doe@neviswealth.com", "description": "Plans to retire in 2030"}'
```

Copy the `id` from the response, and add two documents to this client:

```bash
CLIENT_ID=paste-the-id-here
```

```bash
curl localhost:8080/clients/$CLIENT_ID/documents -H 'Content-Type: application/json' \
  -d '{"title": "Electricity bill, March", "content": "Utility bill issued by Northern Power to John Doe, 12 High Street, Leeds."}'
```

```bash
curl localhost:8080/clients/$CLIENT_ID/documents -H 'Content-Type: application/json' \
  -d '{"title": "Last will and testament", "content": "I leave my house to my wife and the remainder of my estate to my two children."}'
```

### Find a client by part of the email

```bash
curl 'localhost:8080/search?q=NevisWealth'
```

```json
[
  {
    "type": "client",
    "client": {
      "id": "01a2ad0a-2740-7a85-8fa7-7b072e3071d8",
      "first_name": "John",
      "last_name": "Doe",
      "email": "john.doe@neviswealth.com",
      "description": "Plans to retire in 2030",
      "social_links": []
    }
  }
]
```

### Find a document by a related term

The bill contains neither "address" nor "proof".

```bash
curl 'localhost:8080/search?q=address%20proof'
```

```json
[
  {
    "type": "document",
    "document": {
      "id": "01a2ad0a-27bd-7a1c-b92b-7667a9ec7055",
      "client_id": "01a2ad0a-2740-7a85-8fa7-7b072e3071d8",
      "title": "Electricity bill, March",
      "created_at": "2026-12-25T11:50:53.629061Z"
    },
    "snippet": "Utility bill issued by Northern Power to John Doe, 12 High Street, Leeds."
  }
]
```

### More searches

| Search | Result |
| --- | --- |
| `/search?q=who%20inherits%20the%20house` | The will, found by meaning |
| `/search?q=retire` | John Doe, found by description |
| `/search?q=quantum%20physics` | `[]` |
| `/search?q=` | 400, see below |

Errors use one format, `application/problem+json`:

```json
{
  "detail": "Validation failed",
  "status": 400,
  "title": "Bad Request",
  "errors": [{ "field": "q", "message": "must not be blank" }]
}
```

## Endpoints

| Endpoint | Purpose | Errors |
| --- | --- | --- |
| `POST /clients` | Create a client | 400, 409 if the email is taken |
| `GET /clients/{id}` | Get a client | 400, 404 |
| `POST /clients/{id}/documents` | Add a document to a client | 400, 404 |
| `GET /clients/{id}/documents/{document_id}` | Get a document | 400, 404 |
| `GET /clients/{id}/documents/{document_id}/summary` | Get a short summary, written by Claude | 400, 404, 503 if unavailable |
| `GET /search?q=&limit=` | Search clients and documents. `limit` is 1 to 100 per type, 10 by default | 400 |

If the service is configured with an API key, every endpoint also returns 401 when the `X-API-Key` header is missing or wrong:

```bash
curl 'localhost:8080/search?q=NevisWealth' -H 'X-API-Key: your-key'
```

The full API description is in [openapi.yaml](src/main/resources/static/openapi.yaml). The running service also serves it at `http://localhost:8080/openapi.yaml`, without a key, and you can open it in [Swagger Editor](https://editor.swagger.io).

## Tests

You need Java 25 and Docker, which runs a temporary Postgres for the tests.

```bash
./mvnw test
```

They cover the endpoints, validation and errors, and search with the real embedding model. The Claude API is replaced by a fake, so no key is needed.

## Tech decisions

| Choice | Why | Considered instead |
| --- | --- | --- |
| Java 25, Spring Boot 4.2 | Latest LTS. Spring Boot is quick to bootstrap and prototype with: validation, database access and test support are built in | Spark (the Java web framework): lighter, but those parts need wiring by hand, and its last release was in 2022 |
| Postgres + pgvector | One database for data, keyword search and vector search. Uploads are transactional, with nothing to sync | Solr: stronger text search, but a second service to run, and documents would still need a primary copy elsewhere. Worth it with millions of documents that rarely change, or with heavy filtering |
| `bge-small-en-v1.5`, running inside the service | No API key, search sends nothing to other services, about 23 ms per passage | Three larger local models (no better, see below) and hosted embedding APIs |
| Plain SQL and Flyway | The search logic is SQL, so it stays visible | JPA/Hibernate: an extra mapping layer for a few simple tables, and most search queries would still be native SQL |
| Claude, for summaries only | Search works without any LLM or API key | An LLM in the search path |

## Design decisions

### Document search combines three signals

Searching "address proof" should find a utility bill, although the two share no words.

1. **Meaning:** embeddings find passages that mean something similar, even with no words in common.
2. **Keywords:** Postgres full-text search finds exact terms such as `INV-2291`.
3. **Term list:** a short list of domain vocabulary, e.g. "proof of address → utility bill, council tax, bank statement".

Examples from the test:

| Query | Finds | Through |
| --- | --- | --- |
| who inherits the house | Last will and testament | Meaning |
| sold the company | Solicitor's letter about a business sale | Meaning |
| INV-2291 | Invoice INV-2291 | Keywords and meaning |
| address proof | Electricity bill, council tax statement, bank statement | Term list |

I tested this on 18 sample documents. The table shows how many queries found an expected document.

| Setup | Successful queries (of 35) | "address proof" → utility bill |
| --- | --- | --- |
| bge-small alone | 27 | no |
| bge-base alone | 22 | no |
| arctic-embed-m alone | 26 | no |
| mxbai-large (quantized) alone | 27 | no |
| **bge-small + keywords + term list** | **31** | **yes** |

**Choosing the threshold:** a document matches by meaning if its similarity score is at least 0.63 and within 0.04 of the best match. I picked these values on 20 of the queries, for the best balance of right and wrong documents with no results for unrelated queries. The other 15 were a check: the chosen setup found 19 of the 20 and 12 of the 15. Both values are configurable.

No embedding model made the "address proof" link, and larger ones didn't help. None of the 15 unrelated queries (e.g. "quantum physics") returned anything with the chosen setup.

The sample is small, and the term list was written after the queries, so treat these numbers as a direction, not a benchmark.

### Why not an LLM in search

Wealth management paperwork is a well-known domain with a limited, stable vocabulary. A term list covers the common cases, is predictable, and is easy to review and extend.

If the list becomes the limit, the next step would be a fast, cheap decision model such as TypeSafe AI's Jev. It would map a query to one of the list's groups, e.g. "wage evidence" → proof of income. I left it out for now because it adds an external dependency and sends query text to a third party.

### Data model

A client has many documents, and a document is split into passages, because the embedding model reads at most 512 tokens at a time.

| Table | Main columns | Notes |
| --- | --- | --- |
| `clients` | `id`, `first_name`, `last_name`, `email`, `description`, `social_links` | Unique email, ignoring case. A trigram index over name, email and description finds parts of words, so "NevisWealth" matches `john.doe@neviswealth.com` |
| `documents` | `id`, `client_id`, `title`, `content`, `created_at`, `summary` | Belongs to a client. `summary` stays empty until first requested |
| `document_passages` | `id`, `document_id`, `position`, `content`, `embedding`, `keywords` | Used only for search. `embedding` holds 384 numbers for meaning, `keywords` holds the words for full-text search. Each passage includes the document title |

The term list is a configuration file in the service, not a table.

### Why documents are split into passages

The simpler option is one embedding per document and no passages table. It suits short notes, but trust deeds and contracts run to many pages. One embedding has to average the whole text, so a single relevant paragraph gets lost.

I compared both by padding the sample documents with neutral text. The table shows how many of the 35 queries found an expected document, using embeddings only. Each option had its own score thresholds, chosen on the same 20 queries as above.

| Document length | One embedding per document | Split into passages |
| --- | --- | --- |
| About 550 words | 21 | 26 |
| About 1,070 words | 8 | 26 |
| About 2,100 words | 13 | 26 |

The passages result doesn't change with length because the longer versions repeat the same neutral text. Real long documents would be harder.

Passages are at most 500 characters and end at a paragraph or sentence where possible. In the same test with documents of about 550 words, this found 26 queries, while 1,000 characters found 22 and returned more wrong documents.

The best-matching passage also becomes the snippet in search results. The cost is one more table and a small text splitter.

### API behaviour

- **In search results, matching clients come first, then matching documents**, each ranked within its type. Their scores aren't comparable, so none are exposed.
- **`limit` applies per type**, so many matching clients can't push out documents.
- **Search results carry a snippet**, not the full document text.
- **A 201 on upload means the document is searchable.**
- **Client email is unique** (409 on duplicates). This is my assumption, as the spec doesn't say.
- **Summaries are created on first request and stored**, so uploads never wait for an LLM. This is the only feature that sends document text outside the service, to the Claude API, and only when a summary is requested. Without a Claude API key it sends nothing and returns 503, and everything else works.
- **Vector search is exact**, with no approximate index, so no close match is skipped. An index can be added if the data grows.

### Known limits

- One shared API key, and it is optional. There are no user accounts, so everyone with the key can see all clients.
- English only.
- Documents are limited to 20,000 characters (about 10 pages), because uploads wait until the text is searchable.
- Some indirect queries still find nothing, e.g. "planning for dementia" → power of attorney.
- Typos are only partly tolerated. In a test, 8 of 20 misspelled queries still found their document; spelled correctly, all 20 did.
- Not included: update/delete, file uploads, typo correction, and limiting advisors to their own clients.
