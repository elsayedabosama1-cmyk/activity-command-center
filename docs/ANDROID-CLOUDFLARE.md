# Android + Cloudflare implementation notes

## Scope of this change

This branch adds the first backend slice only:
- Cloudflare Worker HTTP API under `cloudflare/src/index.ts`.
- D1 schema for versioned documents and idempotency keys.
- Wrangler and TypeScript project configuration.

It does **not** yet convert the existing React UI into an Android APK, and it does not deploy Cloudflare resources. No APK or live endpoint is claimed.

## Sync contract

Base URL: the deployed Worker URL.

- `GET /health`: non-sensitive service health response.
- `GET /v1/sync?since=<cursor>`: returns up to 500 documents, a cursor, and `hasMore`.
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

The GET cursor is the returned `{since, afterId}` pair based on `updated_at` and document ID. This is update-aware: changed older documents move forward in the ordering when their `updated_at` changes. Persist both cursor fields locally and continue requesting while `hasMore` is true. Start with empty `since` and `afterId` values for the initial pull.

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
7. Verify `/health`, unauthorized rejection on `/v1/sync`, authorized initial pull, create/update, duplicate mutation, conflict, and tombstone behavior before connecting real data.

The current connector session cannot run npm/Cloudflare deployment, so those checks remain pending.

## Android conversion still required

The original repository had no standalone build configuration and imported private host APIs from `@instinct/files`. This branch now adds a Vite/React/Capacitor build scaffold, removes `FileRouter` and replaces the private `CopyButton`/`useLocalState` dependency with local implementations. The existing React/TypeScript UI is preserved. The local state hook now uses IndexedDB with a localStorage fallback; this is persistent browser/WebView storage, not yet a verified native SQLite database.

The Android app must use a durable local database (SQLite/Room or a verified equivalent), an outbox of pending mutations, persisted sync cursor, retry with backoff, conflict UI, and a visible offline/sync state. The current `useLocalState('acc-ops.v1')` is not a substitute for this database/outbox. Migrate the existing local operations without loss and test app restart, force-stop, offline edits, reconnect, duplicate delivery, simultaneous edits, and backup restore.

## Known limitations of this first backend slice

- Capacitor Android project files have not yet been generated or built.
- A typed Cloudflare sync client adapter exists at `src/platform/cloudflare-sync.ts`, but it is not yet integrated into the React UI.
- The adapter requires an HTTPS endpoint and a bearer credential supplied at runtime; no credential is embedded in the APK.
- No token issuance or rotation endpoint exists; token provisioning is manual.
- No live Cloudflare account/database has been provisioned.
- No automated build/test workflow has completed; no deployment has run in this environment.
- R2 is intentionally not provisioned until actual attachment/backup object-storage requirements are defined.

## Current implementation checkpoint

The React entry point no longer imports the private `@instinct/files` package. The old `FileRouter` wrapper is removed, and the copy buttons use the browser clipboard API with a fallback. Existing sections and data/engine modules are retained. The new local persistence hook delays the main UI until the stored operation list is loaded, and exposes local read/write errors.

The sync client in `src/platform/cloudflare-sync.ts` implements health, paginated pull, and batched mutation calls. It deliberately does not persist credentials or enable automatic sync yet: that requires a native secure credential provider and an explicit conflict-resolution workflow in the UI. Do not place the bearer token in Vite environment variables, source files, or ordinary localStorage.
