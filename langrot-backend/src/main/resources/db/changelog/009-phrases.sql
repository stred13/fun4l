--liquibase formatted sql

--changeset langrot:009-phrases
-- The files in resources/phrases fill these tables at startup.
CREATE TABLE phrase (
  id         bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  language   text NOT NULL,
  kind       text NOT NULL CHECK (kind IN ('PHRASAL_VERB', 'COLLOCATION')),
  text       text NOT NULL,
  match_key  text NOT NULL,
  source     text NOT NULL CHECK (source IN ('WIKTIONARY', 'APP', 'MINE')),
  meaning_vi text,
  hidden     boolean NOT NULL DEFAULT false,
  UNIQUE (language, match_key)
);
COMMENT ON COLUMN phrase.match_key IS 'The words that a sentence must have, without articles: make decision';
COMMENT ON COLUMN phrase.hidden IS 'The learner deleted it. The row stays, so that the files do not add it again.';

CREATE TABLE phrase_meaning (
  phrase_id  bigint NOT NULL REFERENCES phrase ON DELETE CASCADE,
  position   int NOT NULL,
  definition text NOT NULL,
  example    text NOT NULL,
  PRIMARY KEY (phrase_id, position)
);

-- Suggestions that the learner does not want to see again.
CREATE TABLE ignored_suggestion (
  language  text NOT NULL,
  match_key text NOT NULL,
  PRIMARY KEY (language, match_key)
);
