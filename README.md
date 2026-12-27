# nevis-search
Nevis Home Assignment: an API for wealth advisors to store clients and their documents, and to search both.

- [Live version](#live-version)
- [Run it](#run-it)
- [Try it](#try-it)
- [Endpoints](#endpoints)
- [Tests](#tests)
- [Main decisions](#main-decisions)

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
- Summaries work here too. Requesting one sends the document to the Claude API.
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
| `POST /clients` | Create a client | 400, 409 if the email is taken, 413 if the request is over 500 KB |
| `GET /clients/{id}` | Get a client | 400, 404 |
| `POST /clients/{id}/documents` | Add a document to a client | 400, 404, 413 |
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

## Main decisions

- **Search combines meaning, exact words and a short term list.** The term list is what links "address proof" to a utility bill: none of the four embedding models I tried did.
- **Everything is in one Postgres database**, including the vectors, so there is no second search service to run or keep in sync.
- **Search uses no LLM.** The embedding model runs inside the service. Only summaries call Claude, and only when requested.

[DECISIONS.md](DECISIONS.md) has the reasons, the alternatives, the test results and the known limits.
