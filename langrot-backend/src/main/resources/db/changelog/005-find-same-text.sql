--liquibase formatted sql

--changeset langrot:005-find-same-text
-- Finds a text that was saved before. A hash, because a long text does not fit in an index.
CREATE INDEX text_content_hash_idx ON text (md5(btrim(content, E' \t\r\n')));
