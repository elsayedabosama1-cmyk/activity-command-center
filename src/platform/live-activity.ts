// نشاط المشاريع من مصادر حية فقط. مفيش تاريخ من السجل المحلي بيتقدم كأنه حالة حالية.
// أي مشروع مالوش مصدر حي هنا، الواجهة بتشيل سطر «آخر نشاط» بتاعه بدل ما تعرض تاريخ قديم.
const GH = 'https://api.github.com/repos/';
const NEWS_URL = 'https://elsayedabosama3.github.io/mirsad-news/data/news.json';
// raw.githubusercontent بيخزّن نسخة على الـCDN لخمس دقايق؛ بنكسر الكاش بمعامل بيتغير كل ٥ دقايق
// عشان الكارت يعرض آخر ملف فعلي مش نسخة قديمة.
const bust = () => '?v=' + Math.floor(Date.now() / 300000);
const YT_URL = 'https://raw.githubusercontent.com/elsayedabosama1-cmyk/activity-command-center/main/data/youtube.json';
const FB_URL = 'https://raw.githubusercontent.com/elsayedabosama1-cmyk/activity-command-center/main/data/facebook.json';

export type ProjectActivity = { at: string; label: string; source: string; url: string; title?: string; empty?: boolean; fetchedAt?: string };
export type ActivityMap = Record<string, ProjectActivity>;

type Rule = { projectId: string; label: string; source: string; url: string; fetch: () => Promise<string | null> };

const iso = (v: unknown): string | null => {
    const t = typeof v === 'number' ? v : Date.parse(String(v || ''));
    return isFinite(t) ? new Date(t).toISOString() : null;
};

async function getJson(url: string): Promise<any> {
    const r = await fetch(url, { cache: 'no-store', headers: { accept: 'application/json' } });
    if (!r.ok) throw new Error('HTTP ' + r.status);
    return r.json();
}

const ghPushed = (repo: string) => async () => {
    const d = await getJson(GH + repo);
    return iso(d?.pushed_at);
};

const newsLatest = async () => {
    const d = await getJson(NEWS_URL);
    const items = Array.isArray(d?.news) ? d.news : [];
    let best: string | null = null;
    for (const n of items) {
        const t = iso(n?.at);
        if (t && (!best || Date.parse(t) > Date.parse(best))) best = t;
    }
    return best;
};

// السجل: المشاريع اللي عندنا لها مصدر حي مؤكد النسبة. اللي مش هنا بيتشال سطره.
const newestOf = (repos: string[]) => async () => {
    const times = await Promise.all(repos.map(async (r) => { try { return await ghPushed(r)(); } catch { return null; } }));
    const valid = times.filter((t): t is string => !!t).sort();
    return valid.length ? valid[valid.length - 1] : null;
};

export const ACTIVITY_RULES: Rule[] = [
    { projectId: 'P01', label: 'آخر خبر منشور على مِرصد', source: 'mirsad-news/data/news.json', url: 'https://elsayedabosama3.github.io/mirsad-news/', fetch: newsLatest },
    { projectId: 'P01', label: 'آخر تحديث على GitHub', source: 'mirsad-news', url: 'https://github.com/elsayedabosama3/mirsad-news', fetch: ghPushed('elsayedabosama3/mirsad-news') },
    { projectId: 'P06', label: 'آخر تحديث على GitHub', source: 'tagammu-gharbia', url: 'https://github.com/elsayedabosama1-cmyk/tagammu-gharbia', fetch: ghPushed('elsayedabosama1-cmyk/tagammu-gharbia') },
    { projectId: 'P09', label: 'آخر تحديث على GitHub', source: 'photo-cleaner + creative-gpt-studio-android', url: 'https://github.com/elsayedabosama1-cmyk?tab=repositories', fetch: newestOf(['elsayedabosama1-cmyk/photo-cleaner', 'elsayedabosama1-cmyk/creative-gpt-studio-android']) },
    { projectId: 'P11', label: 'آخر تحديث على GitHub', source: 'activity-command-center', url: 'https://github.com/elsayedabosama1-cmyk/activity-command-center', fetch: ghPushed('elsayedabosama1-cmyk/activity-command-center') },
];

// قناة يوتيوب مرصد الاقتصادية: الـRSS مبيسمحش بـCORS، فسحب الـRSS بيتم في GitHub Action
// وبيتكتب في data/youtube.json، والتطبيق بيقراه من raw.githubusercontent (CORS مفتوح).
async function youtubeLatest(): Promise<ProjectActivity | null> {
    try {
        const d = await getJson(YT_URL + bust());
        const vids: any[] = Array.isArray(d?.videos) ? d.videos : [];
        const handle = d?.channel?.handle || '@mirsad.economy';
        if (!vids.length) return { at: '', label: 'القناة متربطة — مفيش فيديوهات منشورة', source: 'youtube.com/' + handle, url: 'https://www.youtube.com/' + handle, empty: true };
        const first = vids.slice().sort((a, b) => Date.parse(b.published) - Date.parse(a.published))[0];
        const at = iso(first?.published);
        if (!at) return null;
        return { at, label: 'آخر فيديو على يوتيوب', source: 'youtube.com/' + handle, url: String(first?.url || 'https://www.youtube.com/' + handle), title: String(first?.title || ''), fetchedAt: iso(d?.generated_at) || undefined };
    } catch {
        return null;
    }
}

// فيسبوك: التوكن بيقعد في GitHub Secrets، والـAction بيسحب آخر بوست لكل صفحة
// ويكتب data/facebook.json. التطبيق بيقرا الملف بس — مفيش أي توكن جوه الـAPK.
async function facebookPages(): Promise<ActivityMap> {
    const map: ActivityMap = {};
    try {
        const d = await getJson(FB_URL + bust());
        const pages = (d && d.pages) || {};
        for (const pid of Object.keys(pages)) {
            const rec = pages[pid] || {};
            const name = String(rec.name || 'صفحة فيسبوك');
            if (rec.status === 'ok' && rec.post_at) {
                map[pid] = { at: iso(rec.post_at) || '', label: 'آخر بوست على فيسبوك — ' + name, source: 'facebook.com', url: String(rec.url || ''), title: String(rec.text || ''), fetchedAt: iso(rec.fetched_at) || iso(d?.generated_at) || undefined };
            } else if (rec.status === 'empty') {
                map[pid] = { at: '', label: 'الصفحة متربطة — مفيش نشاط مسجّل', source: 'facebook.com', url: '', empty: true };
            }
        }
    } catch { /* الملف لسه مش موجود: نسيبه بدون مصدر بدل ما نخترع تاريخ */ }
    return map;
}

async function githubDataAt(): Promise<string | undefined> {
    try {
        const d = await getJson('https://raw.githubusercontent.com/elsayedabosama1-cmyk/activity-command-center/main/data/github.json' + bust());
        return iso(d?.generated_at) || undefined;
    } catch { return undefined; }
}

export async function fetchProjectActivity(): Promise<{ map: ActivityMap; errors: string[] }> {
    const map: ActivityMap = {};
    const errors: string[] = [];
    await Promise.all(ACTIVITY_RULES.map(async (r) => {
        try {
            const at = await r.fetch();
            if (at) {
                const prev = map[r.projectId];
                if (!prev || Date.parse(at) > Date.parse(prev.at)) map[r.projectId] = { at, label: r.label, source: r.source, url: r.url };
            }
            else errors.push('مصدر ' + r.projectId + ' رجع فاضي');
        } catch (e) {
            errors.push('مصدر ' + r.projectId + ': ' + (e instanceof Error ? e.message : 'فشل'));
        }
    }));
    const ghAt = await githubDataAt();
    if (ghAt) for (const k of Object.keys(map)) if (map[k].label === 'آخر تحديث على GitHub') map[k].fetchedAt = ghAt;
    const yt = await youtubeLatest();
    if (yt) map['P17'] = yt;
    const fb = await facebookPages();
    Object.assign(map, fb);
    return { map, errors };
}

export const DATA_MAX_AGE_H = 24;
export function isStale(isoDate?: string | null, now = new Date()): boolean {
    if (!isoDate) return true;
    const t = Date.parse(isoDate);
    if (!isFinite(t)) return true;
    return (now.getTime() - t) / 3600000 > DATA_MAX_AGE_H;
}
