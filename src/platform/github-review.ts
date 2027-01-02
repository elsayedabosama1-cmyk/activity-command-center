// بيانات مراجعة المستودعات: بتتسحب في GitHub Action وتتكتب في data/github.json،
// والتطبيق بيقراها من raw.githubusercontent. مفيش أي توكن جوه الـAPK.
const GH_DATA = 'https://raw.githubusercontent.com/elsayedabosama1-cmyk/activity-command-center/main/data/github.json';

export type RepoReview = {
    full_name: string; url: string; ok?: boolean; error?: string;
    pushed_at?: string; private?: boolean; default_branch?: string;
    last_commit?: { message: string; author?: string; date?: string; sha?: string; url?: string };
    last_run?: { name?: string; status?: string; conclusion?: string; updated_at?: string; url?: string };
    open_prs?: number; open_issues?: number; branches?: number; dependabot?: number | null;
    limited?: string;
};
export type ReviewData = { generated_at: string; authenticated: boolean; repos: Record<string, RepoReview> };

// خريطة المشروع → مستودعاته. المشروع اللي مش هنا بيظهر زر مراجعة مقفول.
export const PROJECT_REPOS: Record<string, string[]> = {
    P01: ['elsayedabosama3/mirsad-news'],
    P06: ['elsayedabosama1-cmyk/tagammu-gharbia'],
    P08: ['elsayedabosama1-cmyk/montage-studio'],
    P09: ['elsayedabosama1-cmyk/photo-cleaner', 'elsayedabosama1-cmyk/creative-gpt-studio-android'],
    P11: ['elsayedabosama1-cmyk/activity-command-center'],
    P16: ['elsayedabosama3/mirsad-news'],
};

export async function fetchReviewData(): Promise<ReviewData | null> {
    try {
        const r = await fetch(GH_DATA + '?v=' + Math.floor(Date.now() / 300000), { cache: 'no-store', headers: { accept: 'application/json' } });
        if (!r.ok) return null;
        return (await r.json()) as ReviewData;
    } catch {
        return null;
    }
}

export const RUN_AR: Record<string, string> = { success: 'ناجح', failure: 'فاشل', cancelled: 'ملغي', in_progress: 'جاري', queued: 'في الانتظار', skipped: 'متخطى' };
