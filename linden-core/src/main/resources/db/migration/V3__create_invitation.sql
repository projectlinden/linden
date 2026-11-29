-- A one-time invitation link to join a circle (ADR-0009). The link carries a random secret; only its SHA-256
-- fingerprint is stored – never the secret itself, and never who used the link.
CREATE TABLE invitation
(
    id                   uuid PRIMARY KEY,
    circle_id            uuid        NOT NULL REFERENCES circle (id) ON DELETE CASCADE,
    invited_by           uuid        NOT NULL REFERENCES app_user (id) ON DELETE CASCADE,
    token_hash           bytea       NOT NULL UNIQUE CHECK (octet_length(token_hash) = 32),
    created_at           timestamptz NOT NULL DEFAULT now(),
    expires_at           timestamptz NOT NULL DEFAULT (now() + interval '72 hours'),
    used_at              timestamptz,
    cancelled_at         timestamptz,
    account_requested_at timestamptz,
    CHECK (expires_at > created_at)
);

-- The owner's list of open invitations looks up by circle.
CREATE INDEX invitation_circle_id_idx ON invitation (circle_id);
