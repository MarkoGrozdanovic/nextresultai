-- One row per comment. A deleted comment keeps its row and its text, but the API never shows the text.
CREATE TABLE comments (
    -- Grows with every comment, so it is also the order and the cursor of the list.
    id          bigint      GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    -- Starts with the provider, for example 'sim:7'.
    match_id    text        NOT NULL,
    -- The user in Keycloak ("sub"), and the name when the comment was written.
    author_id   text        NOT NULL,
    author_name text        NOT NULL,
    text        text        NOT NULL CHECK (char_length(text) BETWEEN 1 AND 500),
    created_at  timestamptz NOT NULL,
    -- NULL means not deleted.
    deleted_at  timestamptz
);

CREATE INDEX comments_match_idx ON comments (match_id, id DESC);
