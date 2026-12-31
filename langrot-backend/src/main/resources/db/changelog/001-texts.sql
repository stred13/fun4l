--liquibase formatted sql

--changeset langrot:001-texts
CREATE SEQUENCE text_seq INCREMENT BY 50;
CREATE SEQUENCE sentence_seq INCREMENT BY 50;
CREATE SEQUENCE sentence_word_seq INCREMENT BY 50;

CREATE TABLE text (
  id         bigint PRIMARY KEY,
  language   text NOT NULL,
  content    text NOT NULL,
  note       text,
  source     text,
  status     text NOT NULL CHECK (status IN ('PENDING', 'ANALYZED', 'FAILED')),
  created_at timestamptz NOT NULL
);
CREATE INDEX text_newest_idx ON text (created_at DESC, id DESC);

CREATE TABLE sentence (
  id       bigint PRIMARY KEY,
  text_id  bigint NOT NULL REFERENCES text ON DELETE CASCADE,
  position integer NOT NULL,
  body     text NOT NULL,
  lemmas   text NOT NULL,
  note     text
);
COMMENT ON COLUMN sentence.note IS 'Copied from the text for search';
CREATE INDEX sentence_text_idx ON sentence (text_id, position);

CREATE TABLE sentence_word (
  id           bigint PRIMARY KEY,
  sentence_id  bigint NOT NULL REFERENCES sentence ON DELETE CASCADE,
  start_offset integer NOT NULL,
  end_offset   integer NOT NULL,
  form         text NOT NULL,
  lemma        text NOT NULL,
  pos          text NOT NULL,
  features     text NOT NULL
);
COMMENT ON COLUMN sentence_word.start_offset IS 'UTF-16 code units from the start of the sentence';
CREATE INDEX sentence_word_sentence_idx ON sentence_word (sentence_id, start_offset);
