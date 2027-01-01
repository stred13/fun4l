--liquibase formatted sql

--changeset langrot:010-collections
CREATE TABLE collection (
  id         bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  name       text NOT NULL,
  is_default boolean NOT NULL DEFAULT false
);
COMMENT ON COLUMN collection.is_default IS 'Texts go here if no other collection is chosen. It cannot be deleted.';
CREATE UNIQUE INDEX collection_name_idx ON collection (lower(name));
CREATE UNIQUE INDEX collection_default_idx ON collection (is_default) WHERE is_default;
INSERT INTO collection (name, is_default) VALUES ('Default collection', true);

ALTER TABLE text ADD COLUMN collection_id bigint REFERENCES collection;
UPDATE text SET collection_id = (SELECT id FROM collection WHERE is_default);
ALTER TABLE text ALTER COLUMN collection_id SET NOT NULL;
CREATE INDEX text_collection_idx ON text (collection_id, created_at DESC, id DESC);
