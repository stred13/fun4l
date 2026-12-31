--liquibase formatted sql

--changeset langrot:006-find-base-forms
-- Finds the sentences with a word in any form.
CREATE INDEX sentence_word_base_form_idx ON sentence_word (lower(lemma));
