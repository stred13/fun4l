--liquibase formatted sql

--changeset langrot:003-search splitStatements:false
CREATE EXTENSION IF NOT EXISTS pg_trgm;
CREATE EXTENSION IF NOT EXISTS unaccent;

CREATE FUNCTION f_unaccent(text) RETURNS text
  LANGUAGE sql IMMUTABLE PARALLEL SAFE STRICT
  AS $$ SELECT public.unaccent('public.unaccent'::regdictionary, $1) $$;

ALTER TABLE sentence ADD COLUMN tsv tsvector GENERATED ALWAYS AS (
  setweight(to_tsvector('simple', f_unaccent(lower(body))), 'A') ||
  setweight(to_tsvector('simple', f_unaccent(lower(coalesce(lemmas, '')))), 'B') ||
  setweight(to_tsvector('simple', f_unaccent(lower(coalesce(note, '')))), 'C')
) STORED;

CREATE INDEX sentence_tsv_idx ON sentence USING gin (tsv);
CREATE INDEX sentence_trgm_idx ON sentence USING gin (f_unaccent(lower(body)) gin_trgm_ops);

-- Finds the base forms of a word: went gives go.
CREATE INDEX sentence_word_form_idx ON sentence_word (f_unaccent(lower(form)), lemma);

CREATE SEQUENCE vocabulary_seq INCREMENT BY 50;

CREATE TABLE vocabulary (
  id         bigint PRIMARY KEY,
  language   text NOT NULL,
  lemma      text NOT NULL,
  pos        text NOT NULL,
  meaning_en text,
  meaning_vi text,
  status     text NOT NULL CHECK (status IN ('LEARNING', 'KNOWN')),
  UNIQUE (language, lemma, pos)
);
