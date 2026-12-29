-- جلسات الدخول بجوجل لمزامنة مركز القيادة.
-- الرمز يُخزَّن مُهشَّرًا فقط، والـnonce يُستهلك مرة واحدة لمنع إعادة استخدام التوكن.
CREATE TABLE IF NOT EXISTS sessions (
  token_hash TEXT PRIMARY KEY,
  email      TEXT NOT NULL,
  created_at TEXT NOT NULL DEFAULT (strftime('%Y-%m-%dT%H:%M:%fZ','now')),
  expires_at TEXT NOT NULL,
  revoked    INTEGER NOT NULL DEFAULT 0
);

CREATE TABLE IF NOT EXISTS used_nonces (
  nonce_hash TEXT PRIMARY KEY,
  expires_at TEXT NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_sessions_expiry ON sessions(expires_at);
