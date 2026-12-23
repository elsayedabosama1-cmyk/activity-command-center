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

The GET cursor is a D1 rowid cursor, not a timestamp. The client must persist it locally and continue requesting while `hasMore` is true. The client must still perform a full initial pull (cursor 0) when no cursor has been saved.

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

The current repository is not a standalone build: it has no root package manifest or build configuration and imports private host APIs from `@instinct/files`. Do not replace those APIs with guessed packages. Recover the canonical source/build configuration from the original host first, then port the existing React/TypeScript UI into an Android-capable shell (prefer preserving the UI where compatible).

The Android app must use a durable local database (SQLite/Room or a verified equivalent), an outbox of pending mutations, persisted sync cursor, retry with backoff, conflict UI, and a visible offline/sync state. The current `useLocalState('acc-ops.v1')` is not a substitute for this database/outbox. Migrate the existing local operations without loss and test app restart, force-stop, offline edits, reconnect, duplicate delivery, simultaneous edits, and backup restore.

## Known limitations of this first backend slice

- No Android client adapter has been implemented.
- No token issuance or rotation endpoint exists; token provisioning is manual.
- No live Cloudflare account/database has been provisioned.
- No automated test suite or deployment has run in this environment.
- R2 is intentionally not provisioned until actual attachment/backup object-storage requirements are defined.
