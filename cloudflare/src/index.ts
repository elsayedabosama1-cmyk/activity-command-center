export interface Env {
  DB: D1Database;
  SYNC_TOKEN: string;
  APP_ORIGIN: string;
}

type Mutation = {
  mutationId: string;
  id: string;
  baseRevision: number;
  payload: unknown | null;
};

const json = (body: unknown, status = 200, headers: HeadersInit = {}) =>
  new Response(JSON.stringify(body), {
    status,
    headers: { "content-type": "application/json; charset=utf-8", "cache-control": "no-store", ...headers },
  });

function cors(request: Request, env: Env): Headers {
  const origin = request.headers.get("Origin");
  const headers = new Headers({ "Vary": "Origin" });
  if (origin && origin === env.APP_ORIGIN) {
    headers.set("Access-Control-Allow-Origin", origin);
    headers.set("Access-Control-Allow-Methods", "GET, POST, OPTIONS");
    headers.set("Access-Control-Allow-Headers", "Authorization, Content-Type");
    headers.set("Access-Control-Max-Age", "600");
  }
  return headers;
}

function authorized(request: Request, env: Env): boolean {
  const supplied = request.headers.get("Authorization") ?? "";
  const expected = `Bearer ${env.SYNC_TOKEN}`;
  if (!env.SYNC_TOKEN || supplied.length !== expected.length) return false;
  let diff = 0;
  for (let i = 0; i < expected.length; i++) diff |= supplied.charCodeAt(i) ^ expected.charCodeAt(i);
  return diff === 0;
}

function validMutation(value: unknown): value is Mutation {
  if (!value || typeof value !== "object") return false;
  const m = value as Record<string, unknown>;
  return typeof m.mutationId === "string" && m.mutationId.length >= 8 && m.mutationId.length <= 128
    && typeof m.id === "string" && m.id.length >= 1 && m.id.length <= 160
    && Number.isSafeInteger(m.baseRevision) && (m.baseRevision as number) >= 0
    && (m.payload === null || (m.payload !== undefined && JSON.stringify(m.payload).length <= 512_000));
}

async function applyMutation(db: D1Database, m: Mutation) {
  const prior = await db.prepare("SELECT resulting_revision FROM mutations WHERE mutation_id = ?")
    .bind(m.mutationId).first<{ resulting_revision: number }>();
  if (prior) return { mutationId: m.mutationId, status: "duplicate", revision: prior.resulting_revision };

  const current = await db.prepare("SELECT revision, payload, updated_at, deleted_at FROM documents WHERE id = ?")
    .bind(m.id).first<{ revision: number; payload: string; updated_at: string; deleted_at: string | null }>();
  const currentRevision = current?.revision ?? 0;
  if (currentRevision !== m.baseRevision) {
    return { mutationId: m.mutationId, status: "conflict", server: current ?? null };
  }

  const nextRevision = currentRevision + 1;
  const now = new Date().toISOString();
  const payload = JSON.stringify(m.payload);
  const deletedAt = m.payload === null ? now : null;

  // D1 batch is transactional. Record the idempotency key only when the
  // conditional document write succeeds; the change-log trigger runs in
  // the same transaction as that write.
  const batch = await db.batch([
    db.prepare(`
      INSERT INTO documents (id, payload, revision, updated_at, deleted_at)
      VALUES (?, ?, ?, ?, ?)
      ON CONFLICT(id) DO UPDATE SET
        payload = excluded.payload,
        revision = excluded.revision,
        updated_at = excluded.updated_at,
        deleted_at = excluded.deleted_at
      WHERE documents.revision = ?
    `).bind(m.id, payload, nextRevision, now, deletedAt, m.baseRevision),
    db.prepare(`
      INSERT INTO mutations (mutation_id, document_id, resulting_revision, created_at)
      SELECT ?, ?, ?, ? WHERE changes() = 1
    `).bind(m.mutationId, m.id, nextRevision, now),
  ]);

  if ((batch[0]?.meta.changes ?? 0) !== 1 || (batch[1]?.meta.changes ?? 0) !== 1) {
    const latest = await db.prepare("SELECT revision, payload, updated_at, deleted_at FROM documents WHERE id = ?")
      .bind(m.id).first();
    return { mutationId: m.mutationId, status: "conflict", server: latest ?? null };
  }
  return { mutationId: m.mutationId, status: "applied", revision: nextRevision };
}

export default {
  async fetch(request: Request, env: Env): Promise<Response> {
    const headers = cors(request, env);
    const url = new URL(request.url);
    if (request.method === "OPTIONS") {
      if (!headers.has("Access-Control-Allow-Origin")) return new Response(null, { status: 403 });
      return new Response(null, { status: 204, headers });
    }
    if (url.pathname === "/health" && request.method === "GET") {
      return json({ ok: true, service: "activity-command-center-sync" }, 200, headers);
    }
    if (url.pathname !== "/v1/sync") return json({ error: "not_found" }, 404, headers);
    if (!authorized(request, env)) return json({ error: "unauthorized" }, 401, headers);

    if (request.method === "GET") {
      const rawCursor = url.searchParams.get("afterSeq") ?? "0";
      const afterSeq = Number(rawCursor);
      if (!Number.isSafeInteger(afterSeq) || afterSeq < 0) return json({ error: "invalid_cursor" }, 400, headers);
      const rows = await env.DB.prepare(
        "SELECT document_id AS id, payload, revision, updated_at, deleted_at, seq FROM sync_changes WHERE seq > ? ORDER BY seq LIMIT 500"
      ).bind(afterSeq).all<{ id: string; payload: string; revision: number; updated_at: string; deleted_at: string | null; seq: number }>();
      const last = rows.results[rows.results.length - 1];
      const cursor = { afterSeq: last?.seq ?? afterSeq };
      return json({
        documents: rows.results.map(({ seq: _seq, ...document }) => document),
        cursor,
        hasMore: rows.results.length === 500,
      }, 200, headers);
    }

    if (request.method === "POST") {
      const length = Number(request.headers.get("Content-Length") ?? "0");
      if (length > 1_000_000) return json({ error: "payload_too_large" }, 413, headers);
      let body: unknown;
      try { body = await request.json(); } catch { return json({ error: "invalid_json" }, 400, headers); }
      const mutations = (body as { mutations?: unknown })?.mutations;
      if (!Array.isArray(mutations) || mutations.length < 1 || mutations.length > 100 || !mutations.every(validMutation)) {
        return json({ error: "invalid_mutations" }, 400, headers);
      }
      const results = [];
      for (const mutation of mutations) results.push(await applyMutation(env.DB, mutation));
      return json({ results }, 200, headers);
    }
    return json({ error: "method_not_allowed" }, 405, headers);
  },
};
