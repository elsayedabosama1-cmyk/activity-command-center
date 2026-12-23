import { Capacitor } from '@capacitor/core';
import { CapacitorSQLite, SQLiteConnection, type SQLiteDBConnection } from '@capacitor-community/sqlite';
import { SecureStoragePlugin } from 'capacitor-secure-storage-plugin';

const DB_NAME = 'activity_command_center';
const LEGACY_DB = 'activity-command-center';
const OPS_KEY = 'acc-ops.v1';
let nativeDbPromise: Promise<SQLiteDBConnection> | null = null;
let writeChain: Promise<unknown> = Promise.resolve();

function serializeWrite<T>(task: () => Promise<T>): Promise<T> {
  const next = writeChain.then(task, task);
  writeChain = next.catch(() => undefined);
  return next;
}

export type QueuedMutation = {
  id: number;
  mutation_id: string;
  document_id: string;
  base_revision: number;
  payload: string;
};

const sqlite = new SQLiteConnection(CapacitorSQLite);

function isNative(): boolean {
  return Capacitor.isNativePlatform();
}

async function openNativeDb(): Promise<SQLiteDBConnection> {
  if (!isNative()) throw new Error('Native SQLite is available only inside the Android/iOS app');
  if (!nativeDbPromise) {
    nativeDbPromise = (async () => {
      const consistency = await sqlite.checkConnectionsConsistency();
      const exists = await sqlite.isConnection(DB_NAME, false);
      const db = consistency.result && exists.result
        ? await sqlite.retrieveConnection(DB_NAME, false)
        : await sqlite.createConnection(DB_NAME, false, 'no-encryption', 1, false);
      await db.open();
      await db.execute('PRAGMA journal_mode = WAL;');
      await db.execute('PRAGMA foreign_keys = ON;');
      await db.execute(`CREATE TABLE IF NOT EXISTS app_kv (
        key TEXT PRIMARY KEY NOT NULL,
        value TEXT NOT NULL,
        updated_at TEXT NOT NULL
      );`);
      await db.execute(`CREATE TABLE IF NOT EXISTS sync_documents (
        id TEXT PRIMARY KEY NOT NULL,
        payload TEXT NOT NULL,
        revision INTEGER NOT NULL DEFAULT 0,
        confirmed_revision INTEGER NOT NULL DEFAULT 0,
        updated_at TEXT NOT NULL
      );`);
      await db.execute(`CREATE TABLE IF NOT EXISTS sync_outbox (
        id INTEGER PRIMARY KEY AUTOINCREMENT,
        mutation_id TEXT NOT NULL UNIQUE,
        document_id TEXT NOT NULL,
        base_revision INTEGER NOT NULL,
        payload TEXT NOT NULL,
        created_at TEXT NOT NULL
      );`);
      const documentColumns = await db.query('PRAGMA table_info(sync_documents)');
      if (!(documentColumns.values ?? []).some((column: any) => column.name === 'confirmed_revision')) {
        await db.execute('ALTER TABLE sync_documents ADD COLUMN confirmed_revision INTEGER NOT NULL DEFAULT 0;');
        // Older builds stored the optimistic local revision in revision. Reconstruct
        // the last server-confirmed revision from the still-pending outbox count.
        await db.execute(`UPDATE sync_documents
          SET confirmed_revision = MAX(0, revision - (
            SELECT COUNT(*) FROM sync_outbox WHERE sync_outbox.document_id = sync_documents.id
          ));`);
      }
      await db.execute('CREATE INDEX IF NOT EXISTS idx_sync_outbox_document ON sync_outbox(document_id, id);');
      await db.execute(`CREATE TABLE IF NOT EXISTS sync_state (
        key TEXT PRIMARY KEY NOT NULL,
        value TEXT NOT NULL
      );`);
      await db.execute(`CREATE TABLE IF NOT EXISTS sync_conflicts (
        id INTEGER PRIMARY KEY AUTOINCREMENT,
        mutation_id TEXT NOT NULL,
        document_id TEXT NOT NULL,
        local_payload TEXT NOT NULL,
        server_payload TEXT,
        created_at TEXT NOT NULL,
        resolved_at TEXT
      );`);
      return db;
    })().catch((error) => {
      nativeDbPromise = null;
      throw error;
    });
  }
  return nativeDbPromise;
}

function run(db: SQLiteDBConnection, sql: string, values: (string | number | null)[] = [], transaction = true) {
  return db.run(sql, values as never, transaction);
}
function query(db: SQLiteDBConnection, sql: string, values: (string | number | null)[] = []) {
  return db.query(sql, values as never);
}
function newId(): string {
  return typeof crypto !== 'undefined' && 'randomUUID' in crypto
    ? crypto.randomUUID()
    : `m-${Date.now().toString(36)}-${Math.random().toString(36).slice(2)}`;
}

async function readLegacyValue<T>(key: string): Promise<T | null> {
  try {
    if (typeof indexedDB !== 'undefined') {
      const value = await new Promise<T | null>((resolve, reject) => {
        const request = indexedDB.open(LEGACY_DB, 1);
        request.onerror = () => reject(request.error);
        request.onsuccess = () => {
          const db = request.result;
          if (!db.objectStoreNames.contains('kv')) { db.close(); resolve(null); return; }
          const get = db.transaction('kv', 'readonly').objectStore('kv').get(key);
          get.onsuccess = () => { db.close(); resolve(get.result ? get.result.value as T : null); };
          get.onerror = () => { db.close(); reject(get.error); };
        };
      });
      if (value !== null) return value;
    }
  } catch { /* Try the legacy localStorage fallback below. */ }
  try {
    const raw = localStorage.getItem(key);
    return raw === null ? null : JSON.parse(raw) as T;
  } catch {
    return null;
  }
}

async function saveNativeValue(db: SQLiteDBConnection, key: string, value: unknown, enqueue: boolean): Promise<void> {
  const encoded = JSON.stringify(value);
  const now = new Date().toISOString();
  await db.beginTransaction();
  try {
    await run(db, 'INSERT INTO app_kv(key,value,updated_at) VALUES(?,?,?) ON CONFLICT(key) DO UPDATE SET value=excluded.value,updated_at=excluded.updated_at', [key, encoded, now], false);
    if (enqueue && key === OPS_KEY) {
      const current = await query(db, 'SELECT confirmed_revision FROM sync_documents WHERE id = ?', [key]);
      const pending = await query(db, 'SELECT COUNT(*) AS count FROM sync_outbox WHERE document_id = ?', [key]);
      // The confirmed revision advances only after a server acknowledgement.
      // Pending mutations reserve the following sequential server revisions.
      const confirmedRevision = Number(current.values?.[0]?.confirmed_revision ?? 0);
      const pendingCount = Number(pending.values?.[0]?.count ?? 0);
      const baseRevision = confirmedRevision + pendingCount;
      const nextRevision = baseRevision + 1;
      await run(db, `INSERT INTO sync_documents(id,payload,revision,confirmed_revision,updated_at)
        VALUES(?,?,?,?,?)
        ON CONFLICT(id) DO UPDATE SET payload=excluded.payload,revision=excluded.revision,updated_at=excluded.updated_at`,
        [key, encoded, nextRevision, confirmedRevision, now], false);
      await run(db, 'INSERT INTO sync_outbox(mutation_id,document_id,base_revision,payload,created_at) VALUES(?,?,?,?,?)', [newId(), key, baseRevision, encoded, now], false);
    }
    await db.commitTransaction();
  } catch (error) {
    await db.rollbackTransaction().catch(() => undefined);
    throw error;
  }
}

export async function getLocalValue<T>(key: string, fallback: T): Promise<T> {
  if (!isNative()) {
    try {
      if (typeof indexedDB !== 'undefined') {
        const value = await new Promise<T | null>((resolve, reject) => {
          const request = indexedDB.open(LEGACY_DB, 1);
          request.onerror = () => reject(request.error);
          request.onsuccess = () => {
            const db = request.result;
            if (!db.objectStoreNames.contains('kv')) { db.close(); resolve(null); return; }
            const get = db.transaction('kv', 'readonly').objectStore('kv').get(key);
            get.onsuccess = () => { db.close(); resolve(get.result ? get.result.value as T : null); };
            get.onerror = () => { db.close(); reject(get.error); };
          };
        });
        if (value !== null) return value;
      }
    } catch { /* Try localStorage below. */ }
    try {
      const raw = localStorage.getItem(key);
      return raw === null ? fallback : JSON.parse(raw) as T;
    } catch {
      throw new Error('Local storage unavailable');
    }
  }

  const db = await openNativeDb();
  const found = await query(db, 'SELECT value FROM app_kv WHERE key = ?', [key]);
  if (found.values?.length) return JSON.parse(String(found.values[0].value)) as T;

  const legacy = await readLegacyValue<T>(key);
  if (legacy !== null) {
    // Copy first, verify the committed row, and leave the legacy copy untouched.
    await saveNativeValue(db, key, legacy, key === OPS_KEY);
    const verify = await query(db, 'SELECT value FROM app_kv WHERE key = ?', [key]);
    if (!verify.values?.length || String(verify.values[0].value) !== JSON.stringify(legacy)) {
      throw new Error('Legacy data migration verification failed; the old copy was retained');
    }
    return legacy;
  }
  await saveNativeValue(db, key, fallback, false);
  return fallback;
}

export function setLocalValue<T>(key: string, value: T): Promise<void> {
  const task = async () => {
    if (isNative()) {
      const db = await openNativeDb();
      await saveNativeValue(db, key, value, true);
      return;
    }
    try {
      const db = await new Promise<IDBDatabase>((resolve, reject) => {
        const request = indexedDB.open(LEGACY_DB, 1);
        request.onupgradeneeded = () => { if (!request.result.objectStoreNames.contains('kv')) request.result.createObjectStore('kv', { keyPath: 'key' }); };
        request.onsuccess = () => resolve(request.result);
        request.onerror = () => reject(request.error);
      });
      await new Promise<void>((resolve, reject) => {
        const tx = db.transaction('kv', 'readwrite');
        tx.objectStore('kv').put({ key, value });
        tx.oncomplete = () => { db.close(); resolve(); };
        tx.onerror = () => { db.close(); reject(tx.error); };
        tx.onabort = () => { db.close(); reject(tx.error ?? new Error('Local write aborted')); };
      });
    } catch (error) {
      try { localStorage.setItem(key, JSON.stringify(value)); }
      catch { throw error; }
    }
  };
  const next = writeChain.then(task, task);
  writeChain = next.catch(() => undefined);
  return next;
}

export async function getOutboxBatch(limit = 100): Promise<QueuedMutation[]> {
  const db = await openNativeDb();
  const result = await query(db, 'SELECT id,mutation_id,document_id,base_revision,payload FROM sync_outbox ORDER BY id LIMIT ?', [limit]);
  return (result.values ?? []) as unknown as QueuedMutation[];
}

export async function getSyncCursor(): Promise<number> {
  const db = await openNativeDb();
  const result = await query(db, "SELECT value FROM sync_state WHERE key = 'afterSeq'");
  return Number(result.values?.[0]?.value ?? 0);
}

export function saveSyncCursor(cursor: number): Promise<void> {
  return serializeWrite(async () => {
    const db = await openNativeDb();
    await run(db, "INSERT INTO sync_state(key,value) VALUES('afterSeq',?) ON CONFLICT(key) DO UPDATE SET value=excluded.value", [String(cursor)]);
  });
}

export function markMutationApplied(item: QueuedMutation, revision: number): Promise<void> {
  return serializeWrite(async () => {
    const db = await openNativeDb();
    await db.beginTransaction();
    try {
      await run(db, 'DELETE FROM sync_outbox WHERE id = ?', [item.id], false);
      await run(db, 'UPDATE sync_documents SET confirmed_revision = MAX(confirmed_revision, ?), revision = MAX(revision, ?) WHERE id = ?', [revision, revision, item.document_id], false);
      await db.commitTransaction();
    } catch (error) {
      await db.rollbackTransaction().catch(() => undefined);
      throw error;
    }
  });
}

export function preserveConflict(item: QueuedMutation, serverPayload: string | null): Promise<void> {
  return serializeWrite(async () => {
    const db = await openNativeDb();
    await db.beginTransaction();
    try {
      await run(db, 'INSERT INTO sync_conflicts(mutation_id,document_id,local_payload,server_payload,created_at) VALUES(?,?,?,?,?)',
        [item.mutation_id, item.document_id, item.payload, serverPayload, new Date().toISOString()], false);
      await run(db, 'DELETE FROM sync_outbox WHERE id = ?', [item.id], false);
      await db.commitTransaction();
    } catch (error) {
      await db.rollbackTransaction().catch(() => undefined);
      throw error;
    }
  });
}

export function applyRemoteDocument(id: string, payload: string, revision: number): Promise<boolean> {
  return serializeWrite(async () => {
    const db = await openNativeDb();
    const pending = await query(db, 'SELECT id FROM sync_outbox WHERE document_id = ? LIMIT 1', [id]);
    const conflicts = await query(db, 'SELECT id FROM sync_conflicts WHERE document_id = ? AND resolved_at IS NULL LIMIT 1', [id]);
    const current = await query(db, 'SELECT revision FROM sync_documents WHERE id = ?', [id]);
    if (pending.values?.length || conflicts.values?.length || Number(current.values?.[0]?.revision ?? 0) > revision) return false;
    await db.beginTransaction();
    try {
      await run(db, 'INSERT INTO app_kv(key,value,updated_at) VALUES(?,?,?) ON CONFLICT(key) DO UPDATE SET value=excluded.value,updated_at=excluded.updated_at', [id, payload, new Date().toISOString()], false);
      await run(db, `INSERT INTO sync_documents(id,payload,revision,confirmed_revision,updated_at) VALUES(?,?,?,?,?)
        ON CONFLICT(id) DO UPDATE SET payload=excluded.payload,revision=excluded.revision,
        confirmed_revision=excluded.confirmed_revision,updated_at=excluded.updated_at
        WHERE excluded.revision >= sync_documents.revision`,
        [id, payload, revision, revision, new Date().toISOString()], false);
      await db.commitTransaction();
      if (typeof window !== 'undefined') window.dispatchEvent(new CustomEvent('acc-local-state-updated', { detail: { key: id, payload } }));
      return true;
    } catch (error) {
      await db.rollbackTransaction().catch(() => undefined);
      throw error;
    }
  });
}

export async function getConflictCount(): Promise<number> {
  const db = await openNativeDb();
  const result = await query(db, 'SELECT COUNT(*) AS count FROM sync_conflicts WHERE resolved_at IS NULL');
  return Number(result.values?.[0]?.count ?? 0);
}

export async function getSyncEndpoint(): Promise<string> {
  const db = await openNativeDb();
  const result = await query(db, "SELECT value FROM sync_state WHERE key = 'endpoint'");
  return String(result.values?.[0]?.value ?? '');
}

export function setSyncEndpoint(endpoint: string): Promise<void> {
  return serializeWrite(async () => {
    const db = await openNativeDb();
    await run(db, "INSERT INTO sync_state(key,value) VALUES('endpoint',?) ON CONFLICT(key) DO UPDATE SET value=excluded.value", [endpoint.trim()]);
  });
}

export async function getSyncToken(): Promise<string> {
  if (!isNative()) return '';
  try { const result = await SecureStoragePlugin.get({ key: 'activity-command-center-sync-token' }); return result.value; }
  catch { return ''; }
}

export async function setSyncToken(token: string): Promise<void> {
  if (!isNative()) throw new Error('يجب إدخال مفتاح المزامنة من تطبيق Android المثبت؛ التخزين الآمن غير متاح في المتصفح.');
  if (!token.trim()) throw new Error('مفتاح المزامنة فارغ');
  await SecureStoragePlugin.set({ key: 'activity-command-center-sync-token', value: token.trim() });
}
