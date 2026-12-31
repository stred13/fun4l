--liquibase formatted sql

--changeset langrot:002-grammar-rules
CREATE SEQUENCE sentence_rule_seq INCREMENT BY 50;

CREATE TABLE grammar_rule (
  id             text PRIMARY KEY,
  language       text NOT NULL,
  name           text NOT NULL,
  structure      text NOT NULL,
  explanation_en text NOT NULL,
  explanation_vi text NOT NULL,
  level          text NOT NULL,
  basic          boolean NOT NULL
);

CREATE TABLE sentence_rule (
  id          bigint PRIMARY KEY,
  sentence_id bigint NOT NULL REFERENCES sentence ON DELETE CASCADE,
  rule_id     text NOT NULL REFERENCES grammar_rule,
  spans       jsonb NOT NULL,
  origin      text NOT NULL CHECK (origin IN ('AUTO', 'MANUAL')),
  removed     boolean NOT NULL,
  UNIQUE (sentence_id, rule_id)
);
COMMENT ON COLUMN sentence_rule.spans IS 'One list of spans for each place where the rule matches';
CREATE INDEX sentence_rule_rule_idx ON sentence_rule (rule_id);
