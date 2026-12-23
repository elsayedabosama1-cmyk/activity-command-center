# Android + Cloudflare implementation notes

## Scope of this change

This branch adds the first backend slice and an Android web-shell scaffold. It does **not** yet produce an APK or deploy Cloudflare resources. No live endpoint or successful build is claimed.

## Sync contract

Base URL: the deployed Worker URL.

- `GET /health`: non-sensitive service health response.
- `GET /v1/sync?afterSeq=<integer>`: returns up to 500 change records, a monotonically increasing cursor, and `hasMore`.
- `POST /v1/sync`: accepts 1–100 mutations:
  ```json
  {
    "mutations": [
      {
        "mutationId": "client-generated-unique-id",
        "id": "stable-document-id",
        "baseRevision": 0,
        "payload": {"example": true}
      }
    ]
  }
  ```

A null payload is a tombstone (logical deletion). Each document uses compare-and-swap revisions. A stale base revision returns `conflict` with the current server version; clients must preserve both versions and resolve explicitly rather than overwrite silently. Repeated successful mutation IDs return `duplicate`.

The pull cursor is a monotonically increasing sequence from `sync_changes`, not a timestamp. Database triggers append a snapshot for each document insert/update, and the client persists `afterSeq`. This avoids skipping changes when multiple updates share the same timestamp or when a document changes while the client is paging. Apply migration `0002_sync_change_log.sql` before using the revised GET endpoint. Each accepted document write, its idempotency record, and the trigger-generated change-log entry are committed in one D1 batch transaction; a failed conditional write does not create a mutation record.

## Security requirements before production

- Deploy with HTTPS only.
- Set `SYNC_TOKEN` as a Worker secret; never commit it.
- The app must not contain a hard-coded shared token. For personal use, provision the token out-of-band and store it using Android Keystore-backed secure storage. A production multi-device login/token rotation flow is still required if this becomes a distributed product.
- Set `APP_ORIGIN` to the exact browser origin if browser access is needed. Native Android requests may omit Origin; CORS is not authentication.
- Keep D1 private behind the Worker. Do not expose database credentials.
- Review rate limits, request size, backup/restore, retention, and audit requirements before production data is stored.

## Local setup and deployment

1. Install Node.js LTS.
2. From `cloudflare/`, run `npm install`.
3. Create a D1 database named `activity-command-center` and replace `database_id` in `wrangler.toml`.
4. Set the secret: `npx wrangler secret put SYNC_TOKEN`.
5. Apply migrations: `npx wrangler d1 migrations apply activity-command-center --remote`.
6. Run `npm run typecheck`, then `npm run deploy`.
7. Verify `/health`, unauthorized rejection on `/v1/sync`, authorized initial pull, create/update, duplicate mutation, conflict, pagination across more than 500 changes, and tombstone behavior before connecting real data.

The current connector session cannot run npm/Cloudflare deployment, so those checks remain pending.

## Android conversion still required

The original repository had no standalone build configuration and imported private host APIs from `@instinct/files`. This branch adds a Vite/React/Capacitor build scaffold, removes `FileRouter`, and replaces the private `CopyButton`/`useLocalState` dependency with local implementations. The existing React/TypeScript UI is preserved. The local state hook currently uses IndexedDB with a localStorage fallback; this is persistent browser/WebView storage, not yet a verified native SQLite database.

The Android app still needs a durable local SQLite database, an outbox of pending mutations, persisted sync cursor, retry with backoff, conflict UI, and visible offline/sync state. The current `useLocalState('acc-ops.v1')` is not a substitute for this database/outbox. Migrate existing local operations without loss and test app restart, force-stop, offline edits, reconnect, duplicate delivery, simultaneous edits, and backup restore.

## Known limitations

- Capacitor Android project files have not yet been generated or built.
- The typed Cloudflare sync client exists but is not integrated into the React UI.
- The adapter requires an HTTPS endpoint and a bearer credential supplied at runtime; no credential is embedded in the APK.
- No token issuance or rotation endpoint exists; token provisioning is manual.
- No live Cloudflare account/database has been provisioned.
- No automated build/test workflow has completed; no deployment has run in this environment.
- R2 is intentionally not provisioned until actual attachment/backup object-storage requirements are defined.

## Current implementation checkpoint

The React entry point no longer imports the private `@instinct/files` package. The old `FileRouter` wrapper is removed, and copy buttons use the browser clipboard API with a fallback. Existing sections and data/engine modules are retained. The local persistence hook delays the main UI until stored operations are loaded and exposes local read/write errors.

The sync client implements health, paginated pull, and batched mutation calls. It deliberately does not persist credentials or enable automatic sync yet: that requires a native secure credential provider and an explicit conflict-resolution workflow in the UI. Do not place the bearer token in Vite environment variables, source files, or ordinary localStorage.
