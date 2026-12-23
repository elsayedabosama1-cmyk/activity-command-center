# Android + Cloudflare implementation notes

## Current scope

The branch now contains a Capacitor 7 Android shell, a native SQLite persistence adapter, a legacy-data migration path, a durable local outbox, a Cloudflare sync client, and secure credential storage. This is implementation code, not a claim that a signed/release APK or live Cloudflare service has been deployed. CI builds a debug APK artifact; live device testing and backend provisioning remain required.

## Local database and migration

- Android uses `@capacitor-community/sqlite@7.0.3` and a database named `activity_command_center` in the app-private database directory.
- Tables: `app_kv` (application state), `sync_documents` (local document revision), `sync_outbox` (durable pending mutations), `sync_state` (endpoint/cursor), and `sync_conflicts` (preserved local/server versions).
- The current editable state key is `acc-ops.v1`. On first native startup, if it is absent from SQLite, the app reads the old `activity-command-center` IndexedDB store and then the old localStorage fallback when that storage is accessible in the same WebView origin. It writes the value to SQLite, reads it back to verify, and leaves the old copy untouched. The migrated state is placed in the outbox so it can be uploaded after credentials and the server are configured.
- Browser storage is origin-isolated. If the old dashboard was used on a different hosted website origin, Android cannot read that website's IndexedDB automatically. Settings therefore includes a JSON paste/import action: copy the old app's `localEdits` JSON and merge it into the new app. The importer validates operation types and deduplicates by operation type, record ID, and timestamp; it never clears existing edits.
- Each edit writes the local value, reserves the next server revision, and appends an outbox mutation in one explicit SQLite transaction. `confirmed_revision` tracks only server acknowledgements; queued edits reserve `confirmed_revision + pending outbox count`. Existing databases are upgraded in place and reconstruct the confirmed revision from their prior revision/outbox state. The outbox survives app close/restart and offline periods.
- Browser preview continues to use IndexedDB with localStorage fallback; it does not pretend to be native SQLite.
- SQLite currently uses the plugin's non-encrypted database mode. Do not store highly sensitive material in the data document until an encryption/key lifecycle decision is implemented. The sync bearer token is separate and uses the Android Keystore-backed secure-storage plugin.

## Outbox and sync behavior

- On app startup, after local data loads, the app attempts sync. It also retries when connectivity returns and after local edits. Transient network failures use bounded exponential retry (up to six attempts, capped at 60 seconds); offline state waits for the connectivity event.
- Pull uses the persisted monotonically increasing `afterSeq` cursor.
- Remote snapshots are applied only when no local pending mutation or unresolved conflict exists and the incoming revision is not stale.
- Local mutations are sent in order in batches of at most 100. Applied/duplicate acknowledgements remove their outbox row and update the confirmed revision.
- A stale revision is copied into `sync_conflicts`; its outbox row is stopped so it is not retried forever. The local current value remains intact. The Settings screen displays the conflict count. A full interactive merge/resolution screen is still required before multi-device production use.
- The client requires HTTPS and an endpoint plus bearer token. The endpoint is stored in SQLite; the token is stored using `capacitor-secure-storage-plugin@0.12.0`, whose Capacitor 7 release uses Android Keystore-backed storage. The token is not bundled in JavaScript or Vite environment variables.

## Cloudflare sync contract

- `GET /health`: service health.
- `GET /v1/sync?afterSeq=<integer>`: up to 500 change records and a monotonic cursor.
- `POST /v1/sync`: 1–100 mutations containing `mutationId`, `id`, `baseRevision`, and `payload`.
- A null payload is a tombstone. Document writes use compare-and-swap revisions. Repeated successful mutation IDs return `duplicate`.
- Migration `0002_sync_change_log.sql` creates the append-only change sequence. D1 triggers append each inserted/updated snapshot.
- Each accepted document write, idempotency record, and trigger-generated change-log row are committed in one D1 batch transaction.

## Cloudflare deployment

1. Install Node.js LTS.
2. From `cloudflare/`, run `npm install`.
3. Create D1 database `activity-command-center` and replace `database_id` in `wrangler.toml`.
4. Set `SYNC_TOKEN` using `npx wrangler secret put SYNC_TOKEN`.
5. Apply migrations: `npx wrangler d1 migrations apply activity-command-center --remote`.
6. Run `npm run typecheck`, then `npm run deploy`.
7. Test health, unauthorized access, initial upload, duplicate mutation, conflict, pagination beyond 500 changes, and tombstones before entering real data.

No live Cloudflare account/database has been provisioned from this session.

## Android build

GitHub Actions now installs dependencies, runs typecheck/Vite build, generates the Capacitor Android project, syncs native plugins, builds `assembleDebug`, and uploads `app-debug.apk` as a workflow artifact for 14 days. The Android project is generated during CI rather than committed as generated boilerplate. A successful workflow is required before calling the APK build complete.

## Remaining verification and product work

- Run the new CI workflow to completion and fix any TypeScript/Gradle issues it exposes.
- Install the APK on a physical Android device and test first-launch migration, migration verification, JSON import from a different browser origin, force-stop/restart persistence, airplane-mode edits, reconnection, duplicate delivery, remote updates, and simultaneous edits.
- Provision D1/Worker and configure the endpoint/token in Settings.
- Add an interactive conflict review/merge workflow and tests for conflict recovery.
- Add explicit backup/restore for the SQLite database and outbox.
- Decide whether the local database must be encrypted at rest and implement a safe key lifecycle if required.
- R2 is not provisioned until attachments or large backup objects require it.

## Safety guarantees and non-claims

The migration never deletes the old IndexedDB/localStorage value. It verifies the SQLite copy before returning the migrated value. Local edits and their outbox rows are committed together. Conflicts are preserved rather than silently replacing the local state. However, these are code-level protections until they pass physical-device tests; no successful end-to-end sync, Cloudflare deployment, or release-signed APK is claimed yet.
