--liquibase formatted sql

--changeset langrot:012-languages
-- Everything from before is English.
ALTER TABLE collection ADD COLUMN language text NOT NULL DEFAULT 'en';
ALTER TABLE collection ALTER COLUMN language DROP DEFAULT;
DROP INDEX collection_name_idx;
DROP INDEX collection_default_idx;
CREATE UNIQUE INDEX collection_name_idx ON collection (language, lower(name));
CREATE UNIQUE INDEX collection_default_idx ON collection (language) WHERE is_default;
INSERT INTO collection (language, name, is_default) VALUES ('de', 'Default collection', true);

ALTER TABLE sentence ADD COLUMN language text NOT NULL DEFAULT 'en';
ALTER TABLE sentence ALTER COLUMN language DROP DEFAULT;
COMMENT ON COLUMN sentence.language IS 'Copied from the text for search';

ALTER TABLE sentence_word ADD COLUMN language text NOT NULL DEFAULT 'en';
ALTER TABLE sentence_word ALTER COLUMN language DROP DEFAULT;
COMMENT ON COLUMN sentence_word.language IS 'Copied from the text, because "war" and "die" are words of both languages';
DROP INDEX sentence_word_form_idx;
DROP INDEX sentence_word_base_form_idx;
CREATE INDEX sentence_word_form_idx ON sentence_word (language, f_unaccent(lower(form)), lemma);
CREATE INDEX sentence_word_base_form_idx ON sentence_word (language, lower(lemma));
