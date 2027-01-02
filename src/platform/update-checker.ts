// ============================================================================
// UpdateChecker — وحدة مستقلة قابلة للنقل لأي تطبيق من تطبيقات المستخدم.
// ----------------------------------------------------------------------------
// إزاي تنقلها لتطبيق تاني:
//   1. انسخ الملف زي ما هو إلى src/platform/update-checker.ts.
//   2. عدّل RELEASE_REPO لاسم المستودع بتاع التطبيق التاني (owner/repo).
//   3. نادي checkForUpdate() في useEffect أول ما التطبيق يفتح، وكمان لما يرجع
//      للتطبيق (visibilitychange). واعرض <UpdateBanner/> أو سطر الإعدادات.
//   4. النسخة الحالية بتتقرأ من APP_VERSION (خليها متطابقة مع versionCode في
//      build.gradle — الأفضل تمررها من env وقت البناء).
// مفيش أي توكن ولا إعداد سيرفر: بتقرأ releases العامة من GitHub API.
// ============================================================================

export const RELEASE_REPO = 'elsayedabosama1-cmyk/activity-command-center';
export const APP_VERSION = { name: '1.5.1', code: 13 };

const API = `https://api.github.com/repos/${RELEASE_REPO}/releases/latest`;
const LAST_CHECK_KEY = 'acc-update-check.v1';
const DISMISS_KEY = 'acc-update-dismissed.v1';

export type UpdateInfo = {
    available: boolean;
    latestName: string;
    latestCode: number;
    apkUrl: string;
    releaseUrl: string;
    checkedAt: string;
};
export type CheckState = { info: UpdateInfo | null; lastCheckedAt: string | null; error: boolean };

const parseCode = (name: string, body: string): number => {
    const fromName = /vc(\d+)/i.exec(name);
    if (fromName) return Number(fromName[1]);
    const fromBody = /versionCode[^\d]{0,10}(\d+)/i.exec(body || '');
    return fromBody ? Number(fromBody[1]) : 0;
};

// فشل الشبكة أو المستودع: بنرجّع آخر نتيجة محفوظة، ومبنرميش خطأ للمستخدم.
export async function checkForUpdate(): Promise<CheckState> {
    const prev = readState();
    try {
        const r = await fetch(API, { cache: 'no-store', headers: { accept: 'application/vnd.github+json' } });
        if (!r.ok) throw new Error('HTTP ' + r.status);
        const rel = await r.json();
        const assets: any[] = Array.isArray(rel?.assets) ? rel.assets : [];
        const apk = assets.find((a) => String(a?.name || '').toLowerCase().endsWith('.apk'));
        const code = parseCode(String(rel?.tag_name || ''), String(rel?.body || '')) || parseCode(String(apk?.name || ''), '');
        const info: UpdateInfo = {
            available: code > APP_VERSION.code,
            latestName: String(rel?.tag_name || ''),
            latestCode: code,
            apkUrl: String(apk?.browser_download_url || ''),
            releaseUrl: String(rel?.html_url || ''),
            checkedAt: new Date().toISOString(),
        };
        writeState({ info, lastCheckedAt: info.checkedAt, error: false });
        return { info, lastCheckedAt: info.checkedAt, error: false };
    } catch {
        return { ...prev, error: true };
    }
}

function readState(): CheckState {
    try {
        const raw = localStorage.getItem(LAST_CHECK_KEY);
        if (!raw) return { info: null, lastCheckedAt: null, error: false };
        const d = JSON.parse(raw);
        return { info: d.info || null, lastCheckedAt: d.lastCheckedAt || null, error: !!d.error };
    } catch {
        return { info: null, lastCheckedAt: null, error: false };
    }
}
function writeState(s: CheckState) {
    try { localStorage.setItem(LAST_CHECK_KEY, JSON.stringify(s)); } catch { /* التخزين مش متاح */ }
}

// الشريط يظهر مرة في اليوم بحد أقصى، ولو المستخدم قفله يفضل متاح في الإعدادات.
export function shouldShowBanner(info: UpdateInfo | null): boolean {
    if (!info?.available) return false;
    try {
        const last = localStorage.getItem(DISMISS_KEY);
        if (!last) return true;
        const at = Date.parse(last);
        return !isFinite(at) || Date.now() - at > 86400000;
    } catch {
        return true;
    }
}
export function dismissBanner() {
    try { localStorage.setItem(DISMISS_KEY, new Date().toISOString()); } catch { /* ignore */ }
}
