import { Capacitor } from '@capacitor/core';
import { CloudflareSyncClient } from './cloudflare-sync';
import {
  applyRemoteDocument, getConflictCount, getOutboxBatch, getSyncCursor, getSyncEndpoint,
  getSyncToken, markMutationApplied, preserveConflict, saveSyncCursor,
} from './local-db';

export type SyncReport = {
  status: 'synced' | 'offline' | 'not-configured' | 'failed';
  pushed: number;
  pulled: number;
  conflicts: number;
  message: string;
};

let activeSync: Promise<SyncReport> | null = null;

export function syncOnce(): Promise<SyncReport> {
  if (activeSync) return activeSync;
  activeSync = performSync().finally(() => { activeSync = null; });
  return activeSync;
}

async function performSync(): Promise<SyncReport> {
  if (!Capacitor.isNativePlatform()) {
    return { status: 'not-configured', pushed: 0, pulled: 0, conflicts: 0, message: 'المزامنة الحية متاحة من تطبيق Android المثبت فقط' };
  }
  if (typeof navigator !== 'undefined' && !navigator.onLine) {
    return { status: 'offline', pushed: 0, pulled: 0, conflicts: await getConflictCount(), message: 'لا يوجد اتصال بالإنترنت؛ التعديلات محفوظة في الطابور المحلي' };
  }
  const endpoint = await getSyncEndpoint();
  const token = await getSyncToken();
  if (!endpoint || !token) {
    return { status: 'not-configured', pushed: 0, pulled: 0, conflicts: await getConflictCount(), message: 'أدخل عنوان خادم المزامنة ومفتاحه من الإعدادات لتفعيل المزامنة' };
  }

  const client = new CloudflareSyncClient(endpoint, token);
  await client.health();

  const pulled = await client.pullAll({ afterSeq: await getSyncCursor() });
  let appliedPulls = 0;
  for (const remote of pulled.documents) {
    // The server stores tombstones as JSON `null`. The app's single operations
    // document is an array, so a remote delete must become an empty array rather
    // than writing JavaScript null into state and crashing the dashboard.
    const payload = remote.deleted_at && remote.id === 'acc-ops.v1' ? '[]' : remote.payload;
    if (await applyRemoteDocument(remote.id, payload, remote.revision)) appliedPulls++;
  }
  await saveSyncCursor(pulled.cursor.afterSeq);

  let pushed = 0;
  const blocked = new Set<string>();
  for (let page = 0; page < 1000; page++) {
    const batch = await getOutboxBatch(100);
    if (!batch.length) break;
    const sendable = batch.filter((item) => !blocked.has(item.document_id));
    for (const item of batch) {
      if (blocked.has(item.document_id)) {
        await preserveConflict(item, null);
      }
    }
    if (!sendable.length) break;
    const results = await client.push(sendable.map((item) => ({
      mutationId: item.mutation_id,
      id: item.document_id,
      baseRevision: item.base_revision,
      payload: JSON.parse(item.payload) as unknown,
    })));
    for (let i = 0; i < results.length; i++) {
      const result = results[i];
      const item = sendable[i];
      if (result.status === 'applied' || result.status === 'duplicate') {
        await markMutationApplied(item, result.revision);
        pushed++;
      } else {
        await preserveConflict(item, result.server ? result.server.payload : null);
        blocked.add(item.document_id);
      }
    }
    if (page === 999) throw new Error('Sync outbox exceeded the 1000-batch safety limit');
  }
  const conflicts = await getConflictCount();
  return {
    status: conflicts > 0 ? 'failed' : 'synced',
    pushed,
    pulled: appliedPulls,
    conflicts,
    message: conflicts > 0
      ? `تمت المزامنة مع ${conflicts} تعارض يحتاج مراجعة؛ لم يتم استبدال التعديلات المحلية`
      : `اكتملت المزامنة؛ رُفع ${pushed} تعديل واستُقبل ${appliedPulls} تحديث`,
  };
}
