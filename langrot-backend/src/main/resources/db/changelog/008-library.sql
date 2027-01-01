--liquibase formatted sql

--changeset langrot:008-library
-- Separate tables, so that the library stays out of the learner's texts, search and graph.
CREATE TABLE library_item (
  id          bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  language    text NOT NULL,
  source      text NOT NULL,
  external_id text NOT NULL,
  type        text NOT NULL CHECK (type IN ('SENTENCE', 'CONVERSATION')),
  topic       text NOT NULL,
  content     text NOT NULL,
  status      text NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING', 'ANALYZED', 'FAILED')),
  text_id     bigint REFERENCES text ON DELETE SET NULL,
  UNIQUE (source, external_id)
);
COMMENT ON COLUMN library_item.text_id IS 'The text that the learner saved from this item';
CREATE INDEX library_item_topic_idx ON library_item (topic, type, id);
CREATE INDEX library_item_pending_idx ON library_item (id) WHERE status = 'PENDING';
-- Without it, deleting a text would read the whole library.
CREATE INDEX library_item_text_idx ON library_item (text_id);

CREATE TABLE library_item_rule (
  item_id bigint NOT NULL REFERENCES library_item ON DELETE CASCADE,
  rule_id text NOT NULL REFERENCES grammar_rule,
  PRIMARY KEY (item_id, rule_id)
);
CREATE INDEX library_item_rule_rule_idx ON library_item_rule (rule_id, item_id);
