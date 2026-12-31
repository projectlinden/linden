-- A glimt. Its text, tiny blurs, photo keys and mentions are content: sealed on the phone and stored only as an
-- encrypted payload (first byte = format version, 0 = fake lock). The server never reads it.
CREATE TABLE post
(
    id          uuid PRIMARY KEY,
    circle_id   uuid        NOT NULL REFERENCES circle (id) ON DELETE CASCADE,
    author_id   uuid        REFERENCES app_user (id) ON DELETE SET NULL, -- empty = a deleted account ("Former member")
    created_at  timestamptz NOT NULL DEFAULT now(),
    payload     bytea       NOT NULL CHECK (octet_length(payload) BETWEEN 1 AND 65536),
    photo_count integer     NOT NULL CHECK (photo_count BETWEEN 0 AND 4),
    finished_at timestamptz,
    CHECK (photo_count > 0 OR finished_at IS NOT NULL)                   -- without photos there is nothing to wait for
);

-- The feed: one circle's finished glimt, newest first (ties broken by id, so the cursor never skips one).
CREATE INDEX post_feed_idx ON post (circle_id, created_at DESC, id DESC) WHERE finished_at IS NOT NULL;
-- Deleting an account empties author_id on all its glimt – without this, a scan of every glimt.
CREATE INDEX post_author_id_idx ON post (author_id);

-- One uploaded photo file of a glimt. The file itself (sealed) lies in object storage; its key is built from these
-- ids by the server, so it is not stored. The primary key makes each slot possible exactly once.
CREATE TABLE post_file
(
    post_id    uuid    NOT NULL REFERENCES post (id) ON DELETE CASCADE,
    position   integer NOT NULL CHECK (position BETWEEN 1 AND 4),
    size       text    NOT NULL CHECK (size IN ('preview', 'full')),
    byte_count integer NOT NULL CHECK (byte_count BETWEEN 1 AND 8388608),
    PRIMARY KEY (post_id, position, size),
    CHECK (size = 'full' OR byte_count <= 262144) -- a preview at most 256 KB
);

-- Files in object storage still to be removed – a background job empties it and retries what fails.
-- No foreign keys on purpose: the rows they came from are already gone.
CREATE TABLE file_to_delete
(
    storage_key text PRIMARY KEY CHECK (length(storage_key) BETWEEN 1 AND 200),
    added_at    timestamptz NOT NULL DEFAULT now(),
    attempts    integer     NOT NULL DEFAULT 0 CHECK (attempts >= 0)
);
