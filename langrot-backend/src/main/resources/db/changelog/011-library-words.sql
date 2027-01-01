--liquibase formatted sql

--changeset langrot:011-library-words
-- The words of a library item, to find phrases in any form. One row per item keeps the table small.
CREATE TABLE library_item_words (
  item_id   bigint PRIMARY KEY REFERENCES library_item ON DELETE CASCADE,
  terms     text[] NOT NULL,
  sentences json NOT NULL
);
COMMENT ON COLUMN library_item_words.terms IS 'Every form and base form in lower case, to find the items that can have a phrase';
CREATE INDEX library_item_words_terms_idx ON library_item_words USING gin (terms);

-- The earlier analyses did not keep the words. The rules stay until and after the new analysis.
UPDATE library_item SET status = 'PENDING' WHERE status = 'ANALYZED';
