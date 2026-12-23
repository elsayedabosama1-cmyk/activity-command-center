CREATE TABLE IF NOT EXISTS sync_changes (
  seq INTEGER PRIMARY KEY AUTOINCREMENT,
  document_id TEXT NOT NULL,
  payload TEXT NOT NULL CHECK (json_valid(payload)),
  revision INTEGER NOT NULL CHECK (revision >= 1),
  updated_at TEXT NOT NULL,
  deleted_at TEXT
);

CREATE INDEX IF NOT EXISTS idx_sync_changes_document
  ON sync_changes(document_id, seq);

INSERT INTO sync_changes (document_id, payload, revision, updated_at, deleted_at)
SELECT id, payload, revision, updated_at, deleted_at FROM documents ORDER BY updated_at, id;

CREATE TRIGGER IF NOT EXISTS documents_sync_changes_insert
AFTER INSERT ON documents
BEGIN
  INSERT INTO sync_changes (document_id, payload, revision, updated_at, deleted_at)
  VALUES (NEW.id, NEW.payload, NEW.revision, NEW.updated_at, NEW.deleted_at);
END;

CREATE TRIGGER IF NOT EXISTS documents_sync_changes_update
AFTER UPDATE ON documents
BEGIN
  INSERT INTO sync_changes (document_id, payload, revision, updated_at, deleted_at)
  VALUES (NEW.id, NEW.payload, NEW.revision, NEW.updated_at, NEW.deleted_at);
END;
