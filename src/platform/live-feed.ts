// تغذية حية للتطبيق: أخبار منصة مِرصد + أسعار الذهب + شبكة الرادار.
// كل رقم في شاشة الرصد يأتي من هذه المصادر؛ لا أرقام مصطنعة ولا حالة تجريبية.

const NEWS_URL = 'https://elsayedabosama3.github.io/mirsad-news/data/news.json';
const GOLD_URL = 'https://elsayedabosama3.github.io/mirsad-news/data/gold.json';
const RADAR_URL = 'https://raw.githubusercontent.com/elsayedabosama1-cmyk/personal-radar/main/data/radar.json';
const CACHE_KEY = 'acc-live.v2';

export type NewsItem = { id: string; title: string; body: string; cat: string; src: string; url: string; img: string; at: number };
export type NewsFeed = { version: number; items: NewsItem[]; categories: string[] };
export type GoldKarat = { sell: number; buy: number; confirmed: boolean };
export type GoldQuote = {
  updatedAt: string; currency: string; confirmed: boolean;
  karat: Record<string, GoldKarat>;
  pound: number | null; ounceUsd: number | null; usdEgp: number | null; silver999: number | null;
};
export type RadarSource = {
  key: string; name: string; scope?: string | null; category?: string | null; platform?: string | null;
  url?: string | null; status?: string; items_24h?: number; error?: string | null;
};
export type RadarItem = {
  id: string; title: string; url?: string; source?: string; source_name?: string;
  platform?: string; published_at?: string; collected_at?: string; excerpt?: string;
};
export type RadarTopic = {
  id: string; title: string; category?: string; items?: RadarItem[];
  item_count?: number; source_count?: number; first_seen_at?: string; last_activity_at?: string;
  status?: string; geo_scope?: string; trend_score?: number; trend_state?: string; trend_state_label?: string;
  sentiment_label?: string; confidence?: number; summary?: string;
};
export type RadarSnapshot = {
  generated_at: string; window_hours?: number;
  counts: { topics: number; items: number; multi_source_topics: number; sources_ok: number; sources_failed: number };
  sources: RadarSource[]; topics: RadarTopic[];
};
export type LiveSnapshot = {
  fetchedAt: string;
  news: NewsFeed | null;
  gold: GoldQuote | null;
  radar: RadarSnapshot | null;
  errors: string[];
};

async function getJson(url: string): Promise<any> {
  const response = await fetch(url, { cache: 'no-store', headers: { accept: 'application/json' } });
  if (!response.ok) throw new Error('HTTP ' + response.status + ' من ' + new URL(url).host);
  return response.json();
}

function num(value: unknown): number | null {
  const n = Number(value);
  return isFinite(n) && n > 0 ? n : null;
}

export async function fetchNews(): Promise<NewsFeed> {
  const data = await getJson(NEWS_URL);
  const raw = Array.isArray(data?.news) ? data.news : null;
  if (!raw) throw new Error('ملف أخبار مِرصد لا يحتوي قائمة أخبار');
  const items: NewsItem[] = raw
    .map((n: any, i: number) => ({
      id: String(n?.id || n?.rn || 'n' + i),
      title: String(n?.t || '').trim(),
      body: String(n?.b || '').trim(),
      cat: String(n?.cat || 'عام').trim() || 'عام',
      src: String(n?.src || 'مِرصد').trim() || 'مِرصد',
      url: String(n?.srcUrl || n?.realUrl || '').trim(),
      img: String(n?.img || '').trim(),
      at: Number(n?.at) || 0,
    }))
    .filter((n: NewsItem) => n.title.length > 0)
    .sort((a: NewsItem, b: NewsItem) => b.at - a.at);
  const categories = [...new Set(items.map((n) => n.cat))].slice(0, 8);
  return { version: Number(data?.version) || 0, items, categories };
}

export async function fetchGold(): Promise<GoldQuote> {
  const data = await getJson(GOLD_URL);
  const details = data?.details && typeof data.details === 'object' ? data.details : {};
  const karat: Record<string, GoldKarat> = {};
  for (const key of ['24', '21', '18']) {
    const row = details[key] || {};
    const sell = num(row.sell);
    if (sell !== null) karat[key] = { sell, buy: num(row.buy) ?? sell, confirmed: row.confirmed === true };
  }
  if (Object.keys(karat).length === 0) throw new Error('ملف أسعار الذهب لا يحتوي عيارات صالحة');
  return {
    updatedAt: String(data?.updatedAt || data?.silverUpdatedAt || ''),
    currency: String(data?.currency || 'EGP'),
    confirmed: data?.confirmed === true,
    karat,
    pound: num(data?.goldPound),
    ounceUsd: num(data?.ounceUsd),
    usdEgp: num(data?.usdGoldDollar),
    silver999: num(data?.silver999),
  };
}

export async function fetchRadar(): Promise<RadarSnapshot> {
  const data = await getJson(RADAR_URL);
  if (!data?.counts || !Array.isArray(data?.topics)) throw new Error('ملف الرادار لا يحتوي البيانات المتوقعة');
  return {
    generated_at: String(data.generated_at || ''),
    window_hours: Number(data.window_hours) || undefined,
    counts: {
      topics: Number(data.counts.topics) || 0,
      items: Number(data.counts.items) || 0,
      multi_source_topics: Number(data.counts.multi_source_topics) || 0,
      sources_ok: Number(data.counts.sources_ok) || 0,
      sources_failed: Number(data.counts.sources_failed) || 0,
    },
    sources: Array.isArray(data.sources) ? data.sources : [],
    topics: Array.isArray(data.topics) ? data.topics : [],
  };
}

function reason(value: unknown): string {
  return value instanceof Error ? value.message : 'تعذر جلب البيانات';
}

export async function fetchLive(): Promise<LiveSnapshot> {
  const [news, gold, radar] = await Promise.allSettled([fetchNews(), fetchGold(), fetchRadar()]);
  const errors: string[] = [];
  if (news.status === 'rejected') errors.push('أخبار مِرصد: ' + reason(news.reason));
  if (gold.status === 'rejected') errors.push('أسعار الذهب: ' + reason(gold.reason));
  if (radar.status === 'rejected') errors.push('الرادار: ' + reason(radar.reason));
  const snapshot: LiveSnapshot = {
    fetchedAt: new Date().toISOString(),
    news: news.status === 'fulfilled' ? news.value : null,
    gold: gold.status === 'fulfilled' ? gold.value : null,
    radar: radar.status === 'fulfilled' ? radar.value : null,
    errors,
  };
  if (snapshot.news || snapshot.gold || snapshot.radar) saveCache(snapshot);
  return snapshot;
}

export function saveCache(snapshot: LiveSnapshot): void {
  try { localStorage.setItem(CACHE_KEY, JSON.stringify(snapshot)); } catch { /* التخزين ممتلئ أو ممنوع */ }
}

export function readCache(): LiveSnapshot | null {
  try {
    const raw = localStorage.getItem(CACHE_KEY);
    if (!raw) return null;
    const parsed = JSON.parse(raw) as LiveSnapshot;
    return parsed && parsed.fetchedAt ? parsed : null;
  } catch { return null; }
}

export function timeShort(iso: string): string {
  const t = Date.parse(iso);
  if (!isFinite(t)) return '';
  return new Date(t).toLocaleTimeString('ar-EG', { timeZone: 'Africa/Cairo', hour: '2-digit', minute: '2-digit' });
}

export function timeAgo(iso?: string | number | null): string {
  if (iso === undefined || iso === null) return '';
  const t = typeof iso === 'number' ? iso : Date.parse(iso);
  if (!isFinite(t) || t <= 0) return '';
  const minutes = Math.round((Date.now() - t) / 60000);
  if (minutes < 1) return 'الآن';
  if (minutes < 60) return 'منذ ' + minutes + ' دقيقة';
  const hours = Math.round(minutes / 60);
  if (hours < 24) return 'منذ ' + hours + ' ساعة';
  return 'منذ ' + Math.round(hours / 24) + ' يوم';
}
