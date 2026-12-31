--liquibase formatted sql

--changeset langrot:004-vocabulary-sentences
-- Finds the sentences of a saved word.
CREATE INDEX sentence_word_lemma_idx ON sentence_word (lemma, pos);
