create extension if not exists vector;
create extension if not exists pg_trgm;

create table clients (
    id           uuid   primary key default uuidv7(),
    first_name   text   not null,
    last_name    text   not null,
    email        text   not null,
    description  text,
    social_links text[] not null default '{}',
    -- Everything client search looks at, in one column, so one index covers it.
    search_text  text   not null generated always as (
        first_name || ' ' || last_name || ' ' || email || ' ' || coalesce(description, '')
    ) stored
);

create unique index clients_email_unique on clients (lower(email));
create index clients_search_text_trgm on clients using gin (search_text gin_trgm_ops);

create table documents (
    id         uuid        primary key default uuidv7(),
    client_id  uuid        not null references clients (id),
    title      text        not null,
    content    text        not null,
    created_at timestamptz not null default now(),
    summary    text
);

-- Documents are searched by passage. The title is part of both embedding and keywords,
-- but not of content, which is what search results show as the snippet.
-- There is no index on embedding on purpose: vector search is exact.
create table document_passages (
    id          uuid        primary key default uuidv7(),
    document_id uuid        not null references documents (id),
    position    int         not null,
    content     text        not null,
    embedding   vector(384) not null,
    keywords    tsvector    not null,
    unique (document_id, position)
);

create index document_passages_keywords on document_passages using gin (keywords);
