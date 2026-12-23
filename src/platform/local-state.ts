import { useCallback, useEffect, useState } from 'react';
const DB_NAME = 'activity-command-center';
const STORE = 'kv';
function openDb(): Promise<IDBDatabase> {
  return new Promise((resolve, reject) => {
    if (typeof indexedDB === 'undefined') return reject(new Error('IndexedDB unavailable'));
    const request = indexedDB.open(DB_NAME, 1);
    request.onupgradeneeded = () => { if (!request.result.objectStoreNames.contains(STORE)) request.result.createObjectStore(STORE, { keyPath: 'key' }); };
    request.onsuccess = () => resolve(request.result);
    request.onerror = () => reject(request.error ?? new Error('Could not open local database'));
  });
}
async function readValue<T>(key: string, fallback: T): Promise<T> {
  try {
    const db = await openDb();
    return await new Promise<T>((resolve, reject) => {
      const tx = db.transaction(STORE, 'readonly');
      const request = tx.objectStore(STORE).get(key);
      request.onsuccess = () => { db.close(); resolve(request.result ? request.result.value as T : fallback); };
      request.onerror = () => { db.close(); reject(request.error); };
    });
  } catch (error) {
    const raw = localStorage.getItem(key);
    if (raw !== null) return JSON.parse(raw) as T;
    throw error;
  }
}
async function writeValue<T>(key: string, value: T): Promise<void> {
  try {
    const db = await openDb();
    await new Promise<void>((resolve, reject) => {
      const tx = db.transaction(STORE, 'readwrite');
      tx.objectStore(STORE).put({ key, value });
      tx.oncomplete = () => { db.close(); resolve(); };
      tx.onerror = () => { db.close(); reject(tx.error); };
      tx.onabort = () => { db.close(); reject(tx.error ?? new Error('Local write aborted')); };
    });
  } catch (error) {
    try { localStorage.setItem(key, JSON.stringify(value)); } catch { throw error; }
  }
}
export function useLocalState<T>(key: string, initial: T): [T, (next: T | ((current: T) => T)) => void, { ready: boolean; error: string | null }] {
  const [value, setValue] = useState<T>(initial);
  const [ready, setReady] = useState(false);
  const [error, setError] = useState<string | null>(null);
  useEffect(() => {
    let active = true;
    readValue<T>(key, initial).then((stored) => { if (active) { setValue(stored); setReady(true); } })
      .catch((reason: unknown) => { if (active) { setError(reason instanceof Error ? reason.message : 'Local database read failed'); setReady(true); } });
    return () => { active = false; };
  }, [key]);
  const update = useCallback((next: T | ((current: T) => T)) => {
    setValue((current) => {
      const resolved = typeof next === 'function' ? (next as (current: T) => T)(current) : next;
      void writeValue(key, resolved).catch((reason: unknown) => setError(reason instanceof Error ? reason.message : 'Local database write failed'));
      return resolved;
    });
  }, [key]);
  return [value, update, { ready, error }];
}
