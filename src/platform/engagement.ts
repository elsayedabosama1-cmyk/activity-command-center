// شاشة التفاعلات: بيانات حقيقية من data/engagement.json اللي بيجمعها GitHub Actions كل ٣٠ دقيقة.
// قواعد ثابتة:
//  - كل رقم بيظهر جنبه وقت سحبه من المصدر (fetched_at).
//  - أي رقم المصدر مرجّعوش، السطر بيتشال. مفيش صفر وهمي ولا شرطة.
//  - التعريفات مكتوبة تحت الشاشة: تفاعل = لايكات + كومنتات + مشاركات.
const URL = 'https://raw.githubusercontent.com/elsayedabosama1-cmyk/activity-command-center/main/data/engagement.json';
// raw.githubusercontent بيخزّن نسخة على الـCDN لخمس دقايق
const bust = () => '?v=' + Math.floor(Date.now() / 300000);

export type FbPost = { at?: string; url?: string; text?: string; likes?: number; comments?: number; shares?: number; engagement?: number };
export type FbPage = {
    name: string; page_id: string; fetched_at?: string; followers?: number; fans?: number;
    posts?: FbPost[]; week?: { likes: number; comments: number; shares: number; posts: number };
    followers_error?: string; posts_error?: string;
};
export type YtVideo = { id: string; url: string; title?: string; views?: number; likes?: number; fetched_at?: string; error?: string };
export type EngagementData = {
    generated_at?: string;
    facebook?: Record<string, FbPage>;
    youtube?: { channel?: { id: string; handle?: string; subscribers_text?: string }; videos?: YtVideo[]; fetched_at?: string };
    definitions?: Record<string, string>;
    facebook_error?: string;
    youtube_error?: string;
};

export async function fetchEngagement(): Promise<EngagementData> {
    const r = await fetch(URL + bust(), { cache: 'no-store', headers: { accept: 'application/json' } });
    if (!r.ok) throw new Error('HTTP ' + r.status);
    return r.json();
}

export const engagementOf = (w?: { likes: number; comments: number; shares: number }) =>
    w ? w.likes + w.comments + w.shares : null;

export const formatFetched = (iso?: string) => {
    if (!iso) return '';
    const t = Date.parse(iso);
    if (!isFinite(t)) return '';
    return ar(new Intl.DateTimeFormat('ar-EG', {
        timeZone: 'Africa/Cairo', day: 'numeric', month: 'short', hour: '2-digit', minute: '2-digit',
    }).format(new Date(t)));
};

const AR = '٠١٢٣٤٥٦٧٨٩';
// كل رقم في الشاشة عربي-هندي، سواء رقم من عندنا أو رقم جوه نص جاي من المصدر
export const ar = (v: string | number) => String(v).replace(/[0-9]/g, (d) => AR[Number(d)]);
export const num = (n?: number | null) =>
    typeof n === 'number' && isFinite(n) ? ar(new Intl.NumberFormat('en-US').format(n)) : null;
