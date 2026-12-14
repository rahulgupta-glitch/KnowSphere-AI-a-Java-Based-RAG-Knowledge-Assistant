CREATE EXTENSION IF NOT EXISTS vector;

CREATE TABLE app_user (
    id            uuid PRIMARY KEY,
    email         varchar(254) NOT NULL,
    display_name  varchar(80)  NOT NULL,
    password_hash varchar(100) NOT NULL,
    role          varchar(16)  NOT NULL DEFAULT 'USER' CHECK (role IN ('USER', 'ADMIN')),
    created_at    timestamptz  NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX ux_app_user_email ON app_user (lower(email));

CREATE TABLE knowledge_space (
    id         uuid PRIMARY KEY,
    name       varchar(120) NOT NULL,
    owner_id   uuid         NOT NULL REFERENCES app_user (id) ON DELETE CASCADE,
    created_at timestamptz  NOT NULL DEFAULT now()
);

CREATE TABLE space_member (
    space_id uuid        NOT NULL REFERENCES knowledge_space (id) ON DELETE CASCADE,
    user_id  uuid        NOT NULL REFERENCES app_user (id) ON DELETE CASCADE,
    role     varchar(16) NOT NULL CHECK (role IN ('OWNER', 'MEMBER')),
    PRIMARY KEY (space_id, user_id)
);
CREATE INDEX ix_space_member_user ON space_member (user_id);

CREATE TABLE document (
    id              uuid PRIMARY KEY,
    space_id        uuid         NOT NULL REFERENCES knowledge_space (id) ON DELETE CASCADE,
    uploaded_by     uuid         NOT NULL REFERENCES app_user (id) ON DELETE CASCADE,
    original_name   varchar(255) NOT NULL,
    content_type    varchar(100) NOT NULL,
    size_bytes      bigint       NOT NULL,
    content_hash    char(64)     NOT NULL,
    storage_key     varchar(100) NOT NULL,
    status          varchar(16)  NOT NULL CHECK (status IN ('PENDING', 'PROCESSING', 'COMPLETED', 'FAILED')),
    error_message   varchar(300),
    page_count      int,
    chunk_count     int          NOT NULL DEFAULT 0,
    embedding_model varchar(100),
    created_at      timestamptz  NOT NULL DEFAULT now(),
    updated_at      timestamptz  NOT NULL DEFAULT now()
);
-- Duplicate protection: the same file content cannot be indexed twice in one space.
CREATE UNIQUE INDEX ux_document_space_hash ON document (space_id, content_hash);
CREATE INDEX ix_document_space ON document (space_id, created_at DESC);
CREATE INDEX ix_document_status ON document (status, updated_at);

CREATE TABLE chunk (
    id            uuid PRIMARY KEY,
    document_id   uuid        NOT NULL REFERENCES document (id) ON DELETE CASCADE,
    space_id      uuid        NOT NULL,            -- denormalised so retrieval can filter by space in one query
    chunk_index   int         NOT NULL,
    page          int,
    section       varchar(255),
    content       text        NOT NULL,
    content_hash  char(64)    NOT NULL,
    embedding     vector(768) NOT NULL,
    created_at    timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT ux_chunk_doc_index UNIQUE (document_id, chunk_index),
    CONSTRAINT ux_chunk_doc_hash  UNIQUE (document_id, content_hash)
);
CREATE INDEX ix_chunk_space ON chunk (space_id);
CREATE INDEX ix_chunk_embedding ON chunk USING hnsw (embedding vector_cosine_ops);
CREATE INDEX ix_chunk_fts ON chunk USING gin (to_tsvector('english', content));

CREATE TABLE conversation (
    id         uuid PRIMARY KEY,
    user_id    uuid         NOT NULL REFERENCES app_user (id) ON DELETE CASCADE,
    space_id   uuid         NOT NULL REFERENCES knowledge_space (id) ON DELETE CASCADE,
    title      varchar(120) NOT NULL,
    created_at timestamptz  NOT NULL DEFAULT now(),
    updated_at timestamptz  NOT NULL DEFAULT now()
);
CREATE INDEX ix_conversation_user ON conversation (user_id, updated_at DESC);

CREATE TABLE message (
    id                uuid PRIMARY KEY,
    conversation_id   uuid        NOT NULL REFERENCES conversation (id) ON DELETE CASCADE,
    role              varchar(12) NOT NULL CHECK (role IN ('USER', 'ASSISTANT')),
    content           text        NOT NULL,
    status            varchar(32),
    citations         jsonb       NOT NULL DEFAULT '[]'::jsonb,
    prompt_tokens     int,
    completion_tokens int,
    latency_ms        int,
    created_at        timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX ix_message_conversation ON message (conversation_id, created_at);

CREATE TABLE support_message (
    id         uuid PRIMARY KEY,
    user_id    uuid,
    name       varchar(80)   NOT NULL,
    email      varchar(254)  NOT NULL,
    subject    varchar(150)  NOT NULL,
    body       varchar(4000) NOT NULL,
    status     varchar(16)   NOT NULL DEFAULT 'RECEIVED',
    created_at timestamptz   NOT NULL DEFAULT now()
);

CREATE TABLE eval_run (
    id           uuid PRIMARY KEY,
    created_by   uuid        NOT NULL REFERENCES app_user (id) ON DELETE CASCADE,
    space_id     uuid        NOT NULL,
    dataset_size int         NOT NULL,
    k            int         NOT NULL,
    metrics      jsonb       NOT NULL,
    created_at   timestamptz NOT NULL DEFAULT now()
);
