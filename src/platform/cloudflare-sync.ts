export type SyncMutation = {
  mutationId: string;
  id: string;
  baseRevision: number;
  payload: unknown | null;
};
export type RemoteDocument = {
  id: string;
  payload: string;
  revision: number;
  updated_at: string;
  deleted_at: string | null;
};
export type SyncCursor = { since: string; afterId: string };
export type SyncPull = { documents: RemoteDocument[]; cursor: SyncCursor; hasMore: boolean };
export type SyncMutationResult =
  | { mutationId: string; status: 'applied' | 'duplicate'; revision: number }
  | { mutationId: string; status: 'conflict'; server: RemoteDocument | null };

export class CloudflareSyncClient {
  constructor(private readonly baseUrl: string, private readonly token: string) {
    if (!/^https:\/\//i.test(baseUrl)) throw new Error('Sync endpoint must use HTTPS');
    if (!token.trim()) throw new Error('A sync credential is required');
  }

  private async request<T>(path: string, init: RequestInit = {}): Promise<T> {
    const response = await fetch(new URL(path, this.baseUrl), {
      ...init,
      headers: {
        Authorization: `Bearer ${this.token}`,
        Accept: 'application/json',
        ...(init.body ? { 'Content-Type': 'application/json' } : {}),
        ...init.headers,
      },
      cache: 'no-store',
    });
    if (!response.ok) {
      const message = await response.text().catch(() => '');
      throw new Error(`Sync request failed (${response.status}): ${message.slice(0, 240)}`);
    }
    return response.json() as Promise<T>;
  }

  async pullAll(start: SyncCursor = { since: '', afterId: '' }): Promise<{ documents: RemoteDocument[]; cursor: SyncCursor }> {
    const documents: RemoteDocument[] = [];
    let cursor = start;
    for (let page = 0; page < 1000; page++) {
      const params = new URLSearchParams({ since: cursor.since, afterId: cursor.afterId });
      const result = await this.request<SyncPull>(`/v1/sync?${params.toString()}`);
      documents.push(...result.documents);
      cursor = result.cursor;
      if (!result.hasMore) return { documents, cursor };
    }
    throw new Error('Sync pull exceeded the 1000-page safety limit');
  }

  async push(mutations: SyncMutation[]): Promise<SyncMutationResult[]> {
    if (mutations.length < 1 || mutations.length > 100) throw new Error('A sync batch must contain 1–100 mutations');
    const result = await this.request<{ results: SyncMutationResult[] }>('/v1/sync', {
      method: 'POST',
      body: JSON.stringify({ mutations }),
    });
    return result.results;
  }

  async health(): Promise<{ ok: boolean; service: string }> {
    return this.request('/health');
  }
}
