--liquibase formatted sql

--changeset langrot:007-rule-categories
-- The catalog file fills these columns at startup.
ALTER TABLE grammar_rule
  ADD COLUMN category    text NOT NULL DEFAULT '',
  ADD COLUMN subcategory text,
  ADD COLUMN position    int NOT NULL DEFAULT 0;

--changeset langrot:007-analyze-again-for-new-rules
-- The earlier analyses do not know the new rules. The sentences and corrections stay until and after the new analysis.
UPDATE text SET status = 'PENDING' WHERE status = 'ANALYZED';
