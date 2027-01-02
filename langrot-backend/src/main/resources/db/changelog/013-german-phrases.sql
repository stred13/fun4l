--liquibase formatted sql

--changeset langrot:013-german-phrases
ALTER TABLE phrase DROP CONSTRAINT phrase_kind_check;
ALTER TABLE phrase ADD CONSTRAINT phrase_kind_check
  CHECK (kind IN ('PHRASAL_VERB', 'COLLOCATION', 'SEPARABLE_VERB', 'VERB_PREPOSITION'));
