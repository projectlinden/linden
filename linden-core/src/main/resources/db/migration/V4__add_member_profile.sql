-- The member's name for this circle (and later an optional nickname). Written by people, so it is content: stored only
-- as a sealed profile (first byte = format version, 0 = fake lock). The server never reads it. NULL until the member
-- sets one – shown as "Member".
ALTER TABLE circle_member
    ADD COLUMN profile bytea CHECK (octet_length(profile) BETWEEN 1 AND 4096);
