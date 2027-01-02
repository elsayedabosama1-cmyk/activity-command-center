import React, { useEffect, useMemo, useRef, useState } from 'react';
import { useLocalState } from './platform/local-state';
import { syncOnce } from './platform/sync-engine';
import { Capacitor } from '@capacitor/core';
import { getSyncEndpoint, setSyncEndpoint, setSyncToken } from './platform/local-db';
import {
    BASE, Data, Op, Rec, STAGES, STAGE_AR, RIGHTS_AR, TASK_STATUSES, REQ_STATUSES, OPEN,
    applyOps, audit, cairoDay, fmtDate, fmtDay, integrity, intelligence, isOverdue, kpis, pname, projectStats, search, toCSV, norm,
} from './engine';
import { MindMap } from './MindMap';
import { fetchLive, readCache, timeShort, timeAgo, type LiveSnapshot } from './platform/live-feed';
import { fetchProjectActivity, isStale, type ActivityMap } from './platform/live-activity';
import { fetchReviewData, PROJECT_REPOS, RUN_AR, type ReviewData, type RepoReview } from './platform/github-review';
import { fetchEngagement, engagementOf, formatFetched, num, ar, type EngagementData, type FbPage, type YtVideo } from './platform/engagement';
import { APP_VERSION, checkForUpdate, dismissBanner, shouldShowBanner, type CheckState } from './platform/update-checker';
import { HelpSupportScreen } from './platform/help-support';
import { PUBLISHING_POLICIES, PublishingDestination } from './publishing-policy';

type Sel = { kind: string; id: string } | null;
const NAV: [string, string, string][] = [
    ['overview', 'الرئيسية', '◈'], ['mediaops', 'إدارة المشروعات الإعلامية', '▣'], ['newsintel', 'الرصد والتحليل والتنبؤ', '⌕'], ['projects', 'المشروعات', '▤'], ['mindmap', 'الخرائط الذهنية', '✺'], ['tasks', 'المهام', '☑'],
    ['videos', 'الفيديوهات', '▶'], ['engagement', 'التفاعلات', '◔'], ['accounts', 'الحسابات', '◎'], ['rules', 'التعليمات الدائمة', '✎'], ['help', 'المساعدة والدعم', '⛨'], ['log', 'سجل النشاط', '≣'],
    ['files', 'الملفات', '❐'], ['audit', 'التدقيق اليومي', '✔'], ['settings', 'الإعدادات', '⚙'],
];
const NAV_SHORT: Record<string, string> = { overview: 'الرئيسية', mediaops: 'الإعلامي', newsintel: 'الرصد', projects: 'المشروعات', mindmap: 'الخرائط' };
const STATUS_CLR: Record<string, string> = { 'مكتمل': 'ok', 'قيد التنفيذ': 'cy', 'مفتوح': 'cy', 'بانتظار قرار': 'wa', 'متعثر': 'er', 'ملغي': 'mu', 'غير مؤكد': 'vi', 'نشط': 'ok', 'متوقف': 'wa', 'معلّق': 'wa', 'مغلق': 'mu', 'غير مفعّل': 'mu', 'محذوف': 'mu', 'مسودة': 'vi', 'قيد الاختبار': 'vi', 'تعذّر': 'er', 'مسجّل': 'cy', 'منفّذ': 'ok', 'سارية': 'ok', 'ملغاة': 'mu' };
const Badge = ({ s }: { s: string }) => <span className={'cc-badge cc-b-' + (STATUS_CLR[s] || 'mu')}>{s}</span>;
const KIND_AR: Record<string, string> = { project: 'مشروع', request: 'طلب', task: 'مهمة', instruction: 'تعليمة', video: 'فيديو', account: 'حساب', file: 'ملف', event: 'حدث' };

function useCount(n: number) {
    const [v, setV] = useState(0);
    useEffect(() => { let raf = 0; const t0 = performance.now(); const tick = (t: number) => { const k = Math.min(1, (t - t0) / 700); setV(Math.round(n * (1 - Math.pow(1 - k, 3)))); if (k < 1) raf = requestAnimationFrame(tick); }; raf = requestAnimationFrame(tick); return () => cancelAnimationFrame(raf); }, [n]);
    return v;
}
function Kpi({ label, value, hint, tone, onClick }: { label: string; value: number; hint?: string; tone?: string; onClick?: () => void }) {
    const v = useCount(value);
    return <button type="button" className={'cc-card cc-kpi cc-t-' + (tone || 'cy')} onClick={onClick}><span className="cc-kpi-l">{label}</span><span className="cc-kpi-v">{v}</span>{hint && <span className="cc-kpi-h">{hint}</span>}</button>;
}
const Empty = ({ t }: { t: string }) => <div className="cc-empty">{t}</div>;
const Sec = ({ title, children, right }: { title: string; children: React.ReactNode; right?: React.ReactNode }) => <section className="cc-card cc-sec"><div className="cc-sec-h"><h3>{title}</h3>{right}</div>{children}</section>;
const CopyButton = ({ text, label, compact }: { text: string; label: string; compact?: boolean }) => <button type="button" className={'cc-btn' + (compact ? ' ghost' : '')} onClick={async () => { try { await navigator.clipboard.writeText(text); } catch { const area = document.createElement('textarea'); area.value = text; document.body.appendChild(area); area.select(); document.execCommand('copy'); area.remove(); } }}>{label}</button>;

export function App() {
    const [ops, setOps, saved] = useLocalState<Op[]>('acc-ops.v1', []);
    const [view, setView] = useState('overview');
    const [proj, setProj] = useState<string | null>(null);
    const [sel, setSel] = useState<Sel>(null);
    const [now, setNow] = useState(new Date());
    const [syncedAt, setSyncedAt] = useState(new Date());
    const [loading, setLoading] = useState(false);
    const [menu, setMenu] = useState(false);
    const [q, setQ] = useState('');
    const [syncMsg, setSyncMsg] = useState('');
    const [syncReport, setSyncReport] = useState<any>(null);
    const retryTimer = useRef<number | null>(null);
    const retryCount = useRef(0);
    const runCloudSync = async () => {
        try {
            const report = await syncOnce();
            setSyncReport(report);
            if (report.status === 'synced' || report.status === 'not-configured') retryCount.current = 0;
        } catch (reason) {
            setSyncReport({ status: 'failed', message: reason instanceof Error ? reason.message : 'تعذرت المزامنة' });
            if (navigator.onLine && retryCount.current < 6) {
                const delay = Math.min(60000, 2000 * (2 ** retryCount.current));
                retryCount.current += 1;
                if (retryTimer.current !== null) window.clearTimeout(retryTimer.current);
                retryTimer.current = window.setTimeout(() => { void runCloudSync(); }, delay);
            }
        }
    };
    const d = useMemo(() => applyOps(ops), [ops, syncedAt]);
    const k = useMemo(() => kpis(d, now), [d, now]);
    const ic = useMemo(() => integrity(d), [d]);
    const [activity, setActivity] = useState<ActivityMap>({});
    const insights = useMemo(() => intelligence(d, now), [d, now]);
    const [review, setReview] = useState<string | null>(null);
    const [reviewData, setReviewData] = useState<ReviewData | null>(null);
    const [upd, setUpd] = useState<CheckState>({ info: null, lastCheckedAt: null, error: false });
    const runCheck = React.useCallback(() => { checkForUpdate().then(setUpd).catch(() => {}); }, []);
    useEffect(() => {
        runCheck();
        const onVis = () => { if (document.visibilityState === 'visible') runCheck(); };
        document.addEventListener('visibilitychange', onVis);
        return () => document.removeEventListener('visibilitychange', onVis);
    }, [runCheck]);
    useEffect(() => { let live = true; fetchReviewData().then((r) => { if (live) setReviewData(r); }).catch(() => {}); return () => { live = false; }; }, []);
    useEffect(() => { let live = true; fetchProjectActivity().then((r) => { if (live) setActivity(r.map); }).catch(() => {}); return () => { live = false; }; }, []);
    useEffect(() => { setLoading(true); const t = setTimeout(() => setLoading(false), 500); return () => clearTimeout(t); }, []);
    useEffect(() => { const t = setInterval(() => { setNow(new Date()); }, 60000); return () => clearInterval(t); }, []);
    useEffect(() => {
        if (!saved.ready) return;
        const timer = window.setTimeout(() => { void runCloudSync(); }, 900);
        const onOnline = () => { void runCloudSync(); };
        window.addEventListener('online', onOnline);
        return () => { window.clearTimeout(timer); if (retryTimer.current !== null) window.clearTimeout(retryTimer.current); window.removeEventListener('online', onOnline); };
    }, [saved.ready, ops]);
    const sync = () => { const t = new Date(); setNow(t); setSyncedAt(t); setSyncMsg('أُعيد حساب كل شيء من البيانات المضمنة في هذه النسخة'); setTimeout(() => setSyncMsg(''), 4000); };
    const push = (o: Op) => setOps([...(ops || []), o]);
    const nid = (p: string, col: Rec[]) => p + 'L' + String(col.filter((x) => x.local).length + 1).padStart(3, '0');
    const go = (v: string) => { setView(v); setMenu(false); setSel(null); if (v !== 'projects') setProj(null); window.scrollTo?.(0, 0); };
    const open = (kind: string, id: string) => { if (kind === 'project') { setView('projects'); setProj(id); setSel(null); } else if (kind === 'event') { setSel({ kind, id }); } else setSel({ kind, id }); };
    const hits = useMemo(() => search(d, q), [d, q]);
    const dbOk = ic.every((c) => c.ok);

    return <div className="cc-root" dir="rtl" lang="ar">
        <aside className={'cc-side' + (menu ? ' is-open' : '')}>
            <div className="cc-brand"><span className="cc-logo">◈</span><div><b>مركز القيادة الإعلامي</b><small>نسخة الذكاء</small></div></div>
            <nav>{NAV.map(([id, label, ic2]) => <button key={id} type="button" className={'cc-nav' + (view === id ? ' is-on' : '')} onClick={() => go(id)}><span>{ic2}</span>{label}</button>)}</nav>
            <div className="cc-side-f"><div className={'cc-dot ' + (dbOk ? 'ok' : 'er')} />{dbOk ? 'قاعدة البيانات سليمة' : 'مشاكل في سلامة البيانات'}</div>
        </aside>
        <div className="cc-main">
            <header className="cc-top">
                <button type="button" className="cc-burger" aria-label="القائمة" onClick={() => setMenu(!menu)}>☰</button>
                <div className="cc-search"><input value={q} onChange={(e) => setQ(e.target.value)} placeholder="بحث في كل شيء…" aria-label="بحث عام" />
                    {q.trim() && <div className="cc-results">{Object.keys(hits).length === 0 ? <div className="cc-empty">لا نتائج</div> : Object.entries(hits).map(([g, hs]) => <div key={g}><h4>{g} <i>{hs.length}</i></h4>{hs.slice(0, 5).map((h) => <button type="button" key={h.id} onClick={() => { open(h.kind, h.id); setQ(''); }}><b>{h.title.slice(0, 80)}</b><small>{h.sub}</small></button>)}</div>)}</div>}</div>
                <div className="cc-top-r">
                    <div className="cc-sync"><small>آخر إعادة احتساب</small><b>{syncedAt.toLocaleTimeString('ar-EG', { timeZone: 'Africa/Cairo', hour: '2-digit', minute: '2-digit', second: '2-digit' })}</b><small>{syncReport?.message || 'حالة المزامنة: جارٍ التحقق'}</small></div>
                    <button type="button" className="cc-btn cc-recalc" onClick={sync} aria-label="إعادة احتساب"><span className="cc-recalc-i" aria-hidden="true">⟳</span><span className="cc-recalc-t">إعادة احتساب</span></button>
                    <button type="button" className="cc-btn ghost" onClick={() => go('settings')}>تصدير ونسخ احتياطي</button>
                </div>
            </header>
            {syncMsg && <div className="cc-toast">{syncMsg}</div>}
            {!saved.ready && <div className="cc-toast">جارٍ تحميل البيانات المحفوظة على هذا الجهاز…</div>}{saved.error && <div className="cc-toast">تعذر حفظ البيانات محليًا: {saved.error}</div>}
            {shouldShowBanner(upd.info) && upd.info && <div className="cc-upd">
                <span>فيه تحديث جديد <b>{upd.info.latestName}</b> — إنت على {APP_VERSION.name}</span>
                <div>
                    <a className="cc-btn" href={upd.info.apkUrl || upd.info.releaseUrl} target="_blank" rel="noreferrer noopener">نزّل الآن</a>
                    <button type="button" className="cc-btn ghost" onClick={() => { dismissBanner(); setUpd({ ...upd }); }}>لاحقًا</button>
                </div>
            </div>}
            <main className="cc-body">
                {loading || !saved.ready ? <div className="cc-skel"><i /><i /><i /><i /></div> : <>
                    {view === 'overview' && <Overview d={d} k={k} now={now} open={open} go={go} activity={activity} />}
                    {view === 'mediaops' && <MediaOperations />}
                    {view === 'newsintel' && <NewsIntelligence />}
                    {view === 'projects' && <Projects d={d} now={now} proj={proj} setProj={setProj} open={open} insights={insights} activity={activity} onReview={setReview} />}
                    {view === 'mindmap' && <MindMap d={d} now={now} open={open} />}
                    {view === 'tasks' && <Tasks d={d} now={now} open={open} push={push} nid={nid} ops={ops} onReview={setReview} />}
                    {view === 'videos' && <Videos d={d} open={open} push={push} />}
                    {view === 'engagement' && <Engagement />}
                    {view === 'accounts' && <Accounts d={d} open={open} />}
                    {view === 'rules' && <Rules d={d} insights={insights} open={open} />}
                    {view === 'log' && <Log d={d} open={open} push={push} nid={nid} />}
                    {review && <ReviewPanel projectId={review} d={d} data={reviewData} onClose={() => setReview(null)} push={push} />}
                    {view === 'help' && <HelpSupportScreen upd={upd} runCheck={runCheck} />}
                    {view === 'files' && <Files d={d} open={open} />}
                    {view === 'audit' && <Audit d={d} now={now} open={open} />}
                    {view === 'settings' && <Settings d={d} ops={ops || []} setOps={setOps} saved={saved} ic={ic} syncedAt={syncedAt} syncReport={syncReport} runCloudSync={runCloudSync} upd={upd} runCheck={runCheck} />}
                </>}
            </main>
        </div>
        {sel && <Drawer d={d} sel={sel} close={() => setSel(null)} open={open} push={push} />}
        <nav className="cc-bottom">{NAV.slice(0, 5).map(([id, label, ic2]) => <button key={id} type="button" className={view === id ? 'is-on' : ''} onClick={() => go(id)}><span>{ic2}</span>{NAV_SHORT[id] || label}</button>)}<button type="button" onClick={() => setMenu(!menu)}><span>☰</span>المزيد</button></nav>
    </div>;
}


// ---------- Media projects command panel ----------
const MEDIA_DESTINATIONS: { id: PublishingDestination; project: string; channel: string; category: string; summary: string; access: string }[] = [
    { id: 'mersad_facebook', project: 'مرصد الاقتصادية', channel: 'Facebook', category: 'اقتصاد وأسواق', summary: 'الأخبار الاقتصادية والذهب والطاقة والبترول والتعدين والغلال والمحاصيل.', access: 'مستقل عن قناة YouTube' },
    { id: 'mersad_youtube', project: 'مرصد الاقتصادية', channel: 'YouTube', category: 'فيديو اقتصادي', summary: 'الفيديوهات والتقارير والشورتس الاقتصادية المخصصة للقناة.', access: 'وجهة نشر مستقلة' },
    { id: 'by_the_way', project: 'By the way', channel: 'Facebook', category: 'محتوى عام', summary: 'الرياضة والفن والفعاليات والاقتصاد والموضوعات العامة.', access: 'نشر مباشر ضمن الاختصاص' },
    { id: 'betwqit_elmahalla', project: 'بتوقيت المحلة', channel: 'Facebook', category: 'محلي وشأن عام', summary: 'المحلة الكبرى والغربية والسياسة والرياضة والاقتصاد والخدمات.', access: 'اعتماد مسبق لكل منشور' },
    { id: 'tagammoa', project: 'حزب التجمع', channel: 'Facebook', category: 'نشاط حزبي', summary: 'نشاط الحزب وأعضائه وفق المحتوى الذي يحدده المستخدم فقط.', access: 'محتوى محدد ومعتمد فقط' },
    { id: 'ahmed_belal', project: 'النائب أحمد بلال البرلسي', channel: 'Facebook', category: 'نشاط نيابي', summary: 'النشاط النيابي والبيانات واللقاءات التي يحددها المستخدم فقط.', access: 'محتوى محدد ومعتمد فقط' },
];
function MediaOperations() {
    const [filter, setFilter] = useState('الكل');
    const [selected, setSelected] = useState<PublishingDestination | null>(null);
    const [searchText, setSearchText] = useState('');
    const policies = PUBLISHING_POLICIES;
    const rows = MEDIA_DESTINATIONS.filter((item) => {
        const policy = policies.find((p) => p.destination === item.id)!;
        const mode = policy.mode === 'direct' ? 'نشر مباشر' : policy.mode === 'approval_required' ? 'موافقة مسبقة' : 'محتوى معتمد';
        return (filter === 'الكل' || mode === filter) && (item.project + item.channel + item.category + item.summary).toLowerCase().includes(searchText.trim().toLowerCase());
    });
    const active = MEDIA_DESTINATIONS.find((item) => item.id === selected);
    const activePolicy = policies.find((p) => p.destination === selected);
    return <div className="cc-grid cc-mediaops">
        <section className="cc-mediaops-hero">
            <div><span className="cc-section-kicker">MEDIA PORTFOLIO CONTROL</span><h1>إدارة المشروعات الإعلامية</h1><p>لوحة تحكم مركزية لمتابعة الوجهات الست، مع استقلال كل صفحة وقناة في الاختصاص والصلاحيات.</p></div>
            <div className="cc-mediaops-total"><b>06</b><span>وجهات تشغيلية</span><small>5 صفحات + قناة YouTube</small></div>
        </section>
        <div className="cc-mediaops-summary">
            <article><small>نشر مباشر</small><b>03</b><span>مرصد Facebook وYouTube وBy the way</span></article>
            <article><small>موافقة إلزامية</small><b>01</b><span>بتوقيت المحلة</span></article>
            <article><small>محتوى يحدده المستخدم</small><b>02</b><span>حزب التجمع والنائب</span></article>
            <article><small>حالة الربط</small><b>غير متحقق</b><span>لا يوجد فحص حي للحسابات في هذه النسخة</span></article>
        </div>
        <section className="cc-news-section">
            <div className="cc-news-heading"><div><span className="cc-section-kicker">DESTINATION DIRECTORY</span><h2>دليل الصفحات والقنوات</h2><p>كل وجهة لها بطاقة مستقلة؛ لا توريث للصلاحيات ولا دمج بين حسابات النشر.</p></div><div className="cc-news-count">{rows.length} <small>وجهات</small></div></div>
            <div className="cc-news-tools"><div className="cc-news-filters">{['الكل','نشر مباشر','موافقة مسبقة','محتوى معتمد'].map((x)=><button key={x} type="button" className={filter===x?'active':''} onClick={()=>setFilter(x)}>{x}</button>)}</div><input value={searchText} onChange={(e)=>setSearchText(e.target.value)} placeholder="ابحث عن صفحة أو قناة..." aria-label="بحث المشروعات الإعلامية"/></div>
            <div className="cc-mediaops-cards">{rows.map((item)=>{
                const policy=policies.find((p)=>p.destination===item.id)!;
                const mode=policy.mode==='direct'?'نشر مباشر':policy.mode==='approval_required'?'موافقة مسبقة':'محتوى معتمد';
                const tone=policy.mode==='direct'?'green':policy.mode==='approval_required'?'gold':'violet';
                return <button type="button" key={item.id} className={'cc-media-card '+(selected===item.id?'selected':'')} onClick={()=>setSelected(selected===item.id?null:item.id)}>
                    <div className="cc-media-card-top"><span className="cc-media-platform">{item.channel}</span><span className={'cc-media-mode '+tone}>{mode}</span></div>
                    <h3>{item.project}</h3><small>{item.category}</small><p>{item.summary}</p>
                    <div className="cc-media-card-foot"><span>حالة الاتصال</span><b>غير متحقق</b></div>
                    <div className="cc-media-card-foot"><span>سياسة الوجهة</span><b>{item.access}</b></div>
                </button>;
            })}</div>
            {rows.length===0 && <div className="cc-empty">لا توجد وجهات مطابقة.</div>}
            {active && activePolicy && <div className="cc-media-detail">
                <div><span className="cc-section-kicker">DESTINATION POLICY</span><h3>{active.project} · {active.channel}</h3><p>{activePolicy.scope}</p></div>
                <div className="cc-media-detail-grid"><div><small>نمط التفويض</small><b>{activePolicy.mode==='direct'?'نشر مباشر ضمن الاختصاص':activePolicy.mode==='approval_required'?'موافقة المستخدم قبل النشر':'المستخدم يحدد المحتوى ويعتمده'}</b></div><div><small>إعدادات الحساب والحذف</small><b>غير مسموح بها من صلاحية النشر</b></div><div><small>عنوان المشروع الخارجي</small><b>لم يُسجل رابط موثوق بعد</b></div><div><small>الاتصال بالمنصة</small><b>لم يتم التحقق منه</b></div></div>
            </div>}
        </section>
        <section className="cc-mediaops-note"><b>قاعدة تشغيل مركزية</b><p>هذه اللوحة تعرض السياسة المعتمدة فقط. لا تنفذ نشرًا ولا تفحص اتصالًا خارجيًا. لا يظهر رابط فتح المشروع إلا بعد تسجيل عنوانه والتحقق منه، ولا تتحول حالة «نشر مباشر» إلى اتصال فعلي قبل تفعيل تكامل المنصة.</p></section>
    </div>;
}

// ---------- Media news intelligence (live sources) ----------
function NewsIntelligence() {
    const [live, setLive] = useState<LiveSnapshot | null>(null);
    const [cached, setCached] = useState<LiveSnapshot | null>(null);
    const [busy, setBusy] = useState(false);
    const [err, setErr] = useState('');
    const [cat, setCat] = useState('الكل');
    const [sigFilter, setSigFilter] = useState('الكل');
    const [sigQuery, setSigQuery] = useState('');
    const [sigShown, setSigShown] = useState(50);
    const [openTopic, setOpenTopic] = useState<string | null>(null);
    const refresh = React.useCallback(async () => {
        setBusy(true);
        try {
            const snap = await fetchLive();
            setLive(snap);
            setErr(snap.errors.length ? snap.errors.join(' · ') : '');
        } catch (e) {
            setErr(e instanceof Error ? e.message : 'تعذر تحديث المصادر');
        } finally { setBusy(false); }
    }, []);
    useEffect(() => {
        const c = readCache(); if (c) setCached(c);
        void refresh();
        const t = window.setInterval(() => { void refresh(); }, 300000);
        return () => window.clearInterval(t);
    }, [refresh]);
    const data = live || cached;
    const news = data?.news || null;
    const gold = data?.gold || null;
    const radar = data?.radar || null;
    const sourcesTotal = radar?.sources.length ?? 0;
    const sourcesOk = radar ? radar.sources.filter((s) => (s.status || 'active') === 'active').length : 0;
    const items = news?.items || [];
    const categories = ['الكل', ...(news?.categories || [])];
    const shown = items.filter((n) => cat === 'الكل' || n.cat === cat).slice(0, 12);
    const stamp = (x?: string) => { const t = x ? Date.parse(x) : NaN; return isFinite(t) ? t : 0; };
    const allTopics = (radar?.topics || []).slice().sort((a, b) => stamp(b.last_activity_at) - stamp(a.last_activity_at));
    const trendLabels = [...new Set(allTopics.map((t) => t.trend_state_label).filter((x): x is string => !!x))];
    const sigChips = ['الكل', 'متعدد المصادر', ...trendLabels];
    const sigKey = sigQuery.trim().toLowerCase();
    const filteredTopics = allTopics.filter((t) => {
        const okFilter = sigFilter === 'الكل' ? true : sigFilter === 'متعدد المصادر' ? (t.source_count || 1) > 1 : t.trend_state_label === sigFilter;
        if (!okFilter) return false;
        if (!sigKey) return true;
        const hay = [t.title, t.summary, t.category, ...(t.items || []).map((i) => (i.title || '') + ' ' + (i.source_name || ''))].join(' ').toLowerCase();
        return hay.includes(sigKey);
    });
    const topics = filteredTopics.slice(0, sigShown);
    const liveLabel = data ? (err ? 'بيانات محفوظة — تعذر تحديث بعض المصادر' : 'المصادر متصلة الآن') : 'جارٍ الاتصال بالمصادر…';
    return <div className="cc-grid cc-newsintel">
        <section className="cc-news-hero">
            <div className="cc-news-hero-copy">
                <div className="cc-eyebrow"><i /> INTELLIGENCE &amp; EARLY WARNING <span>وحدة مركزية</span></div>
                <h1>مركز الرصد<br /><em>والتحليل والتنبؤ</em></h1>
                <p>عين المركز على ما يحدث الآن… وما قد يحدث بعد ذلك.</p>
                <div className="cc-news-hero-meta">
                    <span><b>{String(sourcesOk).padStart(2, '0')}</b> مصدر متصل</span>
                    <span><b>{String(radar?.counts.topics ?? 0).padStart(2, '0')}</b> موضوع مرصود</span>
                    <span><b>{String(items.length).padStart(2, '0')}</b> خبر في مِرصد</span>
                </div>
            </div>
            <div className="cc-radar" aria-hidden="true"><div className="cc-radar-ring r1" /><div className="cc-radar-ring r2" /><div className="cc-radar-ring r3" /><div className="cc-radar-sweep" /><i className="p1" /><i className="p2" /><i className="p3" /><b>رصد<br />مباشر</b></div>
            <div className="cc-news-status"><span className="cc-status-dot" /> {liveLabel} <small>{data ? 'آخر تحديث ' + timeShort(data.fetchedAt) : 'جارٍ التحميل'}</small></div>
        </section>
        <div className="cc-live-bar">
            <span className={'cc-live-dot' + (data && !err ? '' : ' warn')} />
            <div><b>{liveLabel}</b><small>{data ? 'آخر سحب للبيانات ' + timeShort(data.fetchedAt) + ' · تحديث تلقائي كل 5 دقائق' : 'أخبار مِرصد + أسعار الذهب + شبكة الرادار'}</small></div>
            <button type="button" className="cc-btn" onClick={() => void refresh()} disabled={busy}>{busy ? 'جارٍ التحديث…' : 'تحديث الآن'}</button>
        </div>
        {err && <div className="cc-warn"><b>بعض المصادر لم تستجب</b><p>{err}</p></div>}
        <div className="cc-news-metrics">
            <article><span className="cc-metric-icon cyan">⌕</span><small>مصادر متصلة</small><b>{sourcesOk}/{sourcesTotal || '—'}</b><em>من ملف شبكة الرادار</em></article>
            <article><span className="cc-metric-icon violet">◉</span><small>أخبار مِرصد</small><b>{items.length || '—'}</b><em>{items[0] ? 'أحدث خبر ' + timeAgo(items[0].at) : 'لا أخبار بعد'}</em></article>
            <article><span className="cc-metric-icon gold">↗</span><small>موضوعات مرصودة</small><b>{radar?.counts.topics ?? '—'}</b><em>{radar?.window_hours ? 'خلال ' + radar.window_hours + ' ساعة' : 'من الرادار'}</em></article>
            <article><span className="cc-metric-icon green">◎</span><small>موضوعات متعددة المصادر</small><b>{radar?.counts.multi_source_topics ?? '—'}</b><em>أكثر من مصدر للخبر نفسه</em></article>
        </div>
        <section className="cc-news-section">
            <div className="cc-news-heading"><div><span className="cc-section-kicker">GOLD &amp; MARKETS</span><h2>أسعار الذهب الآن</h2><p>من ملف أسعار مِرصد المنشور تلقائيًا، بالجنيه المصري للجرام.</p></div><div className="cc-news-count">{gold?.confirmed ? 'مؤكد' : 'قيد التأكيد'}</div></div>
            <div className="cc-gold">
                {['24', '21', '18'].map((k) => { const row = gold?.karat?.[k]; return <div className="cc-gold-cell" key={k}><small>عيار {k}</small><b>{row ? row.sell.toLocaleString('en-US') : '—'}</b><em>{row ? 'شراء ' + row.buy.toLocaleString('en-US') + ' ج' : 'غير متاح'}</em></div>; })}
                <div className="cc-gold-cell"><small>الجنيه الذهب</small><b>{gold?.pound ? gold.pound.toLocaleString('en-US') : '—'}</b><em>ج.م</em></div>
                <div className="cc-gold-cell"><small>أونصة الذهب</small><b>{gold?.ounceUsd ? gold.ounceUsd.toLocaleString('en-US', { maximumFractionDigits: 0 }) : '—'}</b><em>دولار</em></div>
                <div className="cc-gold-cell"><small>دولار الصاغة</small><b>{gold?.usdEgp ? gold.usdEgp.toLocaleString('en-US', { maximumFractionDigits: 2 }) : '—'}</b><em>جنيه</em></div>
            </div>
            <p className="cc-note">{gold ? 'آخر تحديث للأسعار ' + timeShort(gold.updatedAt) + (gold.silver999 ? ' · الفضة 999: ' + gold.silver999.toLocaleString('en-US') + ' ج' : '') : 'لم تصل أسعار الذهب بعد.'}</p>
        </section>
        <section className="cc-news-section">
            <div className="cc-news-heading"><div><span className="cc-section-kicker">MIRSAD NEWSROOM</span><h2>أخبار مِرصد الآن</h2><p>أحدث ما وصل إلى منصة مِرصد، بترتيب الأحدث أولًا.</p></div><div className="cc-news-count">{shown.length} <small>خبر</small></div></div>
            <div className="cc-news-tools"><div className="cc-news-filters">{categories.map((x) => <button type="button" key={x} className={cat === x ? 'active' : ''} onClick={() => setCat(x)}>{x}</button>)}</div></div>
            <div className="cc-feed">
                {shown.length === 0 && <div className="cc-empty">{data ? 'لا أخبار في هذا التصنيف.' : 'جارٍ تحميل الأخبار…'}</div>}
                {shown.map((n) => <article className="cc-feed-item" key={n.id}>
                    <h4>{n.title}</h4>
                    {n.body && <p>{n.body.slice(0, 180)}{n.body.length > 180 ? '…' : ''}</p>}
                    <div className="cc-feed-meta"><span className="cc-src">{n.src}</span><span>·</span><span>{n.cat}</span><span>·</span><span>{timeAgo(n.at)}</span>{n.url && <a href={n.url} target="_blank" rel="noreferrer noopener">المصدر ↗</a>}</div>
                </article>)}
            </div>
        </section>
        <section className="cc-news-section">
            <div className="cc-news-heading"><div><span className="cc-section-kicker">RADAR SIGNALS</span><h2>إشارات الرادار</h2><p>كل موضوع مرصود بدرجة إشارته ومصادره؛ افتح الموضوع لتشوف كل منشور ومصدره ووقته.</p></div><div className="cc-news-count">{filteredTopics.length} <small>موضوع</small></div></div>
            <div className="cc-news-tools">
                <div className="cc-news-filters">{sigChips.map((x) => <button type="button" key={x} className={sigFilter === x ? 'active' : ''} onClick={() => { setSigFilter(x); setSigShown(50); }}>{x}</button>)}</div>
                <input value={sigQuery} onChange={(e) => { setSigQuery(e.target.value); setSigShown(50); }} placeholder="ابحث في الموضوعات والمصادر..." aria-label="بحث في إشارات الرادار" />
            </div>
            <div className="cc-feed">
                {topics.length === 0 && <div className="cc-empty">{data ? (allTopics.length ? 'لا موضوعات مطابقة للفلتر.' : 'لا موضوعات في النافذة الحالية.') : 'جارٍ تحميل الرادار…'}</div>}
                {topics.map((t) => {
                    const items = t.items || [];
                    const open = openTopic === t.id;
                    const conf = typeof t.confidence === 'number' ? Math.round(t.confidence <= 1 ? t.confidence * 100 : t.confidence) : null;
                    return <article className={'cc-topic' + (open ? ' open' : '')} key={t.id}>
                        <button type="button" className="cc-topic-head" onClick={() => setOpenTopic(open ? null : t.id)} aria-expanded={open}>
                            <h4>{t.title}</h4>
                            <div className="cc-badges">
                                <span className={'cc-badge' + ((t.source_count || 1) > 1 ? ' multi' : '')}>{t.source_count || 1} مصدر</span>
                                <span className="cc-badge">{t.item_count || items.length || 1} منشور</span>
                                {typeof t.trend_score === 'number' && <span className="cc-badge score">إشارة {t.trend_score} · الرادار</span>}
                                {conf !== null && <span className="cc-badge">ثقة {conf}% · الرادار</span>}
                                {t.trend_state_label && <span className="cc-badge state">{t.trend_state_label}</span>}
                                {t.sentiment_label && <span className="cc-badge">{t.sentiment_label}</span>}
                                <span className="cc-badge time">{timeAgo(t.last_activity_at)}</span>
                            </div>
                        </button>
                        {open && <div className="cc-topic-body">
                            {t.summary && <p>{t.summary}</p>}
                            {items.length === 0 && <div className="cc-empty sm">لا منشورات مرفقة بهذا الموضوع.</div>}
                            {items.map((it, i) => <div className="cc-topic-item" key={it.id || i}>
                                <b>{it.title}</b>
                                {it.excerpt && <p>{it.excerpt.slice(0, 220)}{it.excerpt.length > 220 ? '…' : ''}</p>}
                                <div className="cc-feed-meta">
                                    <span className="cc-src">{it.source_name || it.source || 'مصدر'}</span>
                                    {it.platform && <><span>·</span><span>{it.platform}</span></>}
                                    <span>·</span><span>{timeAgo(it.published_at || it.collected_at)}</span>
                                    {it.url && <a href={it.url} target="_blank" rel="noreferrer noopener">المصدر ↗</a>}
                                </div>
                            </div>)}
                            <div className="cc-feed-meta"><span>أول رصد: {timeAgo(t.first_seen_at)}</span><span>·</span><span>آخر نشاط: {timeAgo(t.last_activity_at)}</span><span>·</span><span>{t.geo_scope === 'egypt' ? 'نطاق مصر' : t.geo_scope === 'global' ? 'نطاق عالمي' : (t.geo_scope || 'نطاق غير محدد')}</span></div>
                            <p className="cc-note">درجة الإشارة ترتيب احتمالي مبني على قوة النشاط وعدد المصادر — إشارة للمراجعة، وليست تنبؤًا أو حقيقة مؤكدة.</p>
                        </div>}
                    </article>;
                })}
            </div>
            {topics.length < filteredTopics.length && <button type="button" className="cc-more" onClick={() => setSigShown(sigShown + 50)}>شوف المزيد ({filteredTopics.length - topics.length})</button>}
        </section>
        <section className="cc-news-section">
            <div className="cc-news-heading"><div><span className="cc-section-kicker">MONITORING NETWORK</span><h2>شبكة الرصد</h2><p>المصادر الفعلية المتصلة بشبكة الرادار وحجم ما وصل منها في آخر 24 ساعة.</p></div><div className="cc-news-count">{sourcesTotal || '—'} <small>مصدر</small></div></div>
            <div className="cc-srcs">
                {(radar?.sources || []).map((s) => <div className={'cc-src' + ((s.status || 'active') !== 'active' ? ' off' : '')} key={s.key}>
                    <b>{s.name}</b>
                    <span className="cc-src-meta">{s.platform || 'rss'}{s.error ? ' · خطأ' : ''}</span>
                    <span>{s.items_24h ?? 0}</span>
                    {s.url && <a href={s.url} target="_blank" rel="noreferrer noopener" aria-label={'مصدر ' + s.name}>↗</a>}
                </div>)}
                {!radar && <div className="cc-empty">جارٍ تحميل شبكة المصادر…</div>}
            </div>
            {radar && radar.sources.some((s) => s.error) && <p className="cc-note cc-err">مصادر عليها أخطاء: {radar.sources.filter((s) => s.error).map((s) => s.name).join(' · ')}</p>}
            {radar && <p className="cc-note">الرادار أُنشئ في {timeShort(radar.generated_at)} · {radar.counts.sources_failed} مصدر فاشل من {sourcesTotal}.</p>}
        </section>
        <section className="cc-news-section">
            <div className="cc-news-heading"><div><span className="cc-section-kicker">INTELLIGENCE CYCLE</span><h2>من الإشارة إلى القرار</h2><p>مسار عمل موحد يحول تدفق الأخبار إلى معرفة قابلة للاستخدام.</p></div></div>
            <div className="cc-news-flow">{STAGES_VIEW.map((x, i) => <div className="cc-flow-step" key={x[0]}><span>{x[0]}</span><b>{x[1]}</b><small>{x[2]}</small>{i !== STAGES_VIEW.length - 1 && <i>←</i>}</div>)}</div>
        </section>
        <section className="cc-news-guard"><div className="cc-guard-symbol">⚑</div><div><b>ضوابط الدقة والصلاحيات</b><p>كل رقم هنا مصدره ظاهر مع توقيته: أخبار وأسعار مِرصد المنشورة تلقائيًا، وشبكة الرادار الشخصي. نفرّق بين الخبر المؤكد والإشارة والتحليل والتوقع. التنبؤ احتمالي وليس حقيقة. توصيات الرصد لا تنشر تلقائيًا، وتظل موافقات وصلاحيات كل صفحة مستقلة كما اعتمدها المستخدم.</p></div><span>ثقة قبل السرعة</span></section>
        <p className="cc-news-disclaimer">مصادر الشاشة: {data ? 'مِرصد (أخبار + ذهب) والرادار الشخصي — آخر سحب ' + timeShort(data.fetchedAt) : 'جارٍ الاتصال…'}. عند انقطاع الشبكة تبقى آخر نسخة محفوظة ظاهرة بتوقيتها.</p>
    </div>;
}
const STAGES_VIEW: [string, string, string][] = [
    ['01', 'التقاط الإشارة', 'رصد المصادر والكلمات المفتاحية'],
    ['02', 'التحقق', 'تأكيد المصدر ومقارنة الروايات'],
    ['03', 'التتبع', 'بناء خط زمني للتطورات'],
    ['04', 'التحليل', 'قياس الانتشار والاتجاهات'],
    ['05', 'استشراف', 'سيناريوهات واحتمالات مدعومة'],
    ['06', 'التوجيه', 'توصية تحريرية حسب الصفحة'],
];

// ---------- Overview ----------
function Overview({ d, k, now, open, go, activity }: any) {
    const staleData = !((now.getTime() - Date.parse(d.generatedAt)) / 3600000 <= 24);
    const events = d.events.slice(0, 50);
    const [fp, setFp] = useState(''); const [ft, setFt] = useState(''); const [fs, setFs] = useState(''); const [fd, setFd] = useState('');
    const types = [...new Set(d.events.map((e: Rec) => e.type))] as string[];
    const sts = [...new Set(d.events.map((e: Rec) => e.next).filter(Boolean))] as string[];
    const shown = d.events.filter((e: Rec) => (!fp || e.project === fp) && (!ft || e.type === ft) && (!fs || e.next === fs) && (!fd || cairoDay(e.at) === fd)).slice(0, 50);
    const byStatus = TASK_STATUSES.map((s) => [s, d.tasks.filter((t: Rec) => t.status === s).length] as [string, number]);
    const maxS = Math.max(1, ...byStatus.map((x) => x[1]));
    const days: [string, number][] = []; for (let i = 11; i >= 0; i--) { const dt = new Date(now.getTime() - i * 86400000); const key = cairoDay(dt); days.push([key, d.events.filter((e: Rec) => cairoDay(e.at) === key).length]); }
    const maxD = Math.max(1, ...days.map((x) => x[1]));
    return <div className="cc-grid">
        <NowStrip d={d} activity={activity} />
        <div className="cc-kpis">
            <Kpi label="مشاريع نشطة" value={k.activeProjects} onClick={() => go('projects')} />
            <Kpi label="مهام مفتوحة" value={k.openTasks} hint="تشمل بانتظار قرار ومتعثر" onClick={() => go('tasks')} />
            <Kpi label="مهام متأخرة" value={k.overdue} tone="er" hint={d.tasks.some((t: Rec) => t.due) ? '' : 'لا تواريخ استحقاق مسجلة'} onClick={() => go('tasks')} />
            <Kpi label="مهام مكتملة" value={k.completed} tone="ok" onClick={() => go('tasks')} />
            <Kpi label="فيديوهات قيد المراجعة" value={k.videosReview} tone="vi" onClick={() => go('videos')} />
            <Kpi label="فيديوهات منشورة" value={k.videosPublished} tone="ok" onClick={() => go('videos')} />
            <Kpi label="قرارات معلّقة" value={k.pendingDecisions} tone="wa" onClick={() => go('tasks')} />
            <Kpi label="أنشطة متعثرة" value={k.blocked} tone="er" onClick={() => go('tasks')} />
            <Kpi label="حالتها غير مؤكدة" value={k.unverified} tone="vi" hint="اضغط لتقرر" onClick={() => go('tasks')} />
        </div>
        <Sec title="مهام حسب الحالة"><div className="cc-bars">{byStatus.map(([s, n]) => <div key={s}><span>{s}</span><div className="cc-bar"><i style={{ width: (n / maxS) * 100 + '%' }} /></div><b>{n}</b></div>)}</div></Sec>
        <Sec title={staleData ? `الأحداث في السجل — آخر 12 يوما لحد ${fmtDate(d.generatedAt)}` : 'الأحداث آخر 12 يوما'}><div className="cc-col">{days.map(([key, n]) => <div key={key} title={key + ': ' + n}><i style={{ height: Math.max(2, (n / maxD) * 100) + '%' }} /><small>{key.slice(8)}</small><b>{n}</b></div>)}</div></Sec>
        <Sec title={`الجدول الزمني (آخر ${shown.length} من ${d.events.length} حدث)`}>
            <div className="cc-filters">
                <select value={fp} onChange={(e) => setFp(e.target.value)}><option value="">كل المشاريع</option>{d.projects.map((p: Rec) => <option key={p.id} value={p.id}>{p.name}</option>)}</select>
                <select value={ft} onChange={(e) => setFt(e.target.value)}><option value="">كل الأنواع</option>{types.map((t) => <option key={t}>{t}</option>)}</select>
                <select value={fs} onChange={(e) => setFs(e.target.value)}><option value="">كل الحالات</option>{sts.map((t) => <option key={t}>{t}</option>)}</select>
                <input type="date" value={fd} onChange={(e) => setFd(e.target.value)} aria-label="التاريخ" />
                {(fp || ft || fs || fd) && <button type="button" className="cc-btn ghost" onClick={() => { setFp(''); setFt(''); setFs(''); setFd(''); }}>مسح</button>}
            </div>
            {shown.length === 0 ? <Empty t="لا أحداث مطابقة" /> : <ul className="cc-tl">{shown.map((e: Rec) => <li key={e.id}><span className="cc-ico">{e.type === 'نشر' ? '▲' : e.type === 'قرار' ? '⚑' : e.type === 'طلب جديد' ? '✉' : e.type === 'تغيير حالة' ? '⇄' : '●'}</span><div><b>{e.desc}</b><small>{fmtDate(e.at)} · {e.type} · {pname(d, e.project)}{e.next ? ' · ' : ''}{e.next && <Badge s={e.next} />}{e.local && <em className="cc-loc"> محلي</em>}</small></div>{e.entity && (() => { const kind = e.entity[0] === 'T' ? 'task' : e.entity[0] === 'R' ? 'request' : e.entity[0] === 'V' ? 'video' : e.entity[0] === 'A' ? 'account' : e.entity[0] === 'F' ? 'file' : e.entity[0] === 'I' ? 'instruction' : 'event'; const t = kind === 'task' ? (d.tasks.find((x: Rec) => x.id === e.entity)?.description || '') : kind === 'request' ? (d.requests.find((x: Rec) => x.id === e.entity)?.description || '') : kind === 'instruction' ? (d.instructions.find((x: Rec) => x.id === e.entity)?.title || '') : kind === 'video' ? (d.videos.find((x: Rec) => x.id === e.entity)?.title || '') : ''; return <button type="button" className="cc-link" onClick={() => open(kind, e.entity)}>{(t || 'التفاصيل').slice(0, 34)}</button>; })()}</li>)}</ul>}
        </Sec>
    </div>;
}


// ---------- "الآن": سطور من بيانات حية بس، ومفيش سطر بيتعرض من غير بيانات ----------
function NowStrip({ d, activity }: any) {
    const [live, setLive] = useState<LiveSnapshot | null>(null);
    useEffect(() => { let on = true; fetchLive().then((x) => { if (on) setLive(x); }).catch(() => {}); return () => { on = false; }; }, []);
    const rows: { key: string; text: string; at?: string; url?: string; fetched?: string }[] = [];

    const gold = live?.gold;
    if (gold?.karat?.['21']?.sell) rows.push({ key: 'gold', text: `الذهب عيار ٢١: ${gold.karat['21'].sell.toLocaleString('en-US')} ج.م`, at: gold.updatedAt, fetched: live?.fetchedAt });
    const news = live?.news?.items?.[0];
    if (news) rows.push({ key: 'news', text: `آخر خبر على مِرصد: ${news.title.slice(0, 90)}`, at: new Date(news.at).toISOString(), url: news.url, fetched: live?.fetchedAt });
    const yt = activity?.P17;
    if (yt?.at) rows.push({ key: 'yt', text: `آخر فيديو يوتيوب: ${(yt.title || '').slice(0, 80)}`, at: yt.at, url: yt.url, fetched: yt.fetchedAt });
    const fb = Object.entries(activity || {})
        .filter(([k, v]: any) => k.startsWith('P0') && v?.at && v?.label?.includes('فيسبوك'))
        .sort((a: any, b: any) => Date.parse(b[1].at) - Date.parse(a[1].at))[0] as any;
    if (fb) rows.push({ key: 'fb', text: `${fb[1].label.replace('آخر بوست على فيسبوك — ', 'آخر بوست على ')}: ${(fb[1].title || '').slice(0, 70)}`, at: fb[1].at, url: fb[1].url, fetched: fb[1].fetchedAt });
    const gh = Object.entries(activity || {}).filter(([, v]: any) => v?.label === 'آخر تحديث على GitHub' && v?.at)
        .sort((a: any, b: any) => Date.parse(b[1].at) - Date.parse(a[1].at))[0] as any;
    if (gh) rows.push({ key: 'gh', text: `آخر تحديث على GitHub: ${gh[1].source}`, at: gh[1].at, url: gh[1].url, fetched: gh[1].fetchedAt });

    if (!rows.length) return null;
    return <Sec title="الآن">
        <ul className="cc-now">
            {rows.slice(0, 6).map((r) => <li key={r.key}>
                <span>{r.text}</span>
                <small>{r.at ? timeAgo(r.at) : ''}{r.fetched ? ' · سحب ' + timeShort(r.fetched) : ''}{r.url ? <> · <a href={r.url} target="_blank" rel="noreferrer noopener">افتح ↗</a></> : null}</small>
            </li>)}
        </ul>
    </Sec>;
}

// ---------- Projects ----------
function Projects({ d, now, proj, setProj, open, insights, activity, onReview }: any) {
    const staleData = isStale(d.generatedAt, now);
    const liveLine = (id: string) => { const a = activity?.[id]; if (!a) return null;
        if (a.empty) return <small className="cc-live-act old">{a.label}</small>;
        const st = isStale(a.at, now);
        return <small className={'cc-live-act' + (st ? ' old' : '')}>آخر نشاط: {fmtDate(a.at)} · {a.label}{a.title ? ' — ' + a.title.slice(0, 70) : ''}{a.url && a.title ? <> · <a href={a.url} target="_blank" rel="noreferrer noopener">افتح ↗</a></> : null}{st ? ' (المصدر نفسه مافيهوش نشاط أحدث)' : ''}</small>; };
    const p = d.projects.find((x: Rec) => x.id === proj);
    const card = (x: Rec) => { const s = projectStats(d, x, now); return <button type="button" key={x.id} className="cc-card cc-proj" onClick={() => setProj(x.id)}>
        <div className="cc-row"><b>{x.name}</b><Badge s={x.status} /></div><div className="cc-prog"><i style={{ width: s.pct + '%' }} /></div>
        <div className="cc-mini"><span>الكل {s.total}</span><span>مكتمل {s.done}</span><span>مفتوح {s.open}</span><span>متأخر {s.overdue}</span></div>
        {liveLine(x.id)}
        {PROJECT_REPOS[x.id] ? <span className="cc-review-row"><span role="button" tabIndex={0} className="cc-btn ghost cc-mini-btn" onClick={(e) => { e.stopPropagation(); onReview(x.id); }}>مراجعة</span></span> : null}
        <small>التقدم {s.pct}% (من المهام غير الملغاة{staleData ? ' — محسوب من سجل ' + fmtDate(d.generatedAt) : ''})</small><small>الخطوة التالية: {x.nextAction || 'غير محددة'}</small></button>; };
    if (!p) { const sectors = ['الصفحات', 'الجروبات', 'المنتجات والمنصات', 'دعم ومشاريع مساندة']; const nEnt = d.projects.filter((x: Rec) => x.entity).length;
        return <div className="cc-grid"><p className="cc-note">المنظومة: {nEnt} كيانا رقميا في 3 قطاعات (تعريفك في 4 ديسمبر)، وتحتها مشاريع مساندة. اضغط أي كيان لتفتح مساحته: أداء، محتوى، مهام، تنبيهات، علاقات.</p>
            {sectors.map((sec) => { const ps = d.projects.filter((x: Rec) => (x.sector || 'دعم ومشاريع مساندة') === sec); return ps.length === 0 ? null : <Sec key={sec} title={`${sec} (${ps.length})`}><div className="cc-cards">{ps.map(card)}</div></Sec>; })}</div>; }
    const s = projectStats(d, p, now);
    const tasks = d.tasks.filter((t: Rec) => t.project === p.id); const reqs = d.requests.filter((r: Rec) => r.project === p.id);
    const ins = d.instructions.filter((i: Rec) => (i.projects || []).includes(p.id)); const vids = d.videos.filter((v: Rec) => v.project === p.id);
    const fls = d.files.filter((f: Rec) => f.project === p.id); const evs = d.events.filter((e: Rec) => e.project === p.id);
    const deps = tasks.filter((t: Rec) => (t.deps || []).length); const risks = insights.filter((i: any) => i.group === 'مخاطر' && i.records.some((r: any) => r.id === p.id || tasks.some((t: Rec) => t.id === r.id)));
    const L = ({ kind, id, children }: any) => <button type="button" className="cc-rowbtn" onClick={() => open(kind, id)}>{children}</button>;
    return <div className="cc-grid">
        <div className="cc-row"><button type="button" className="cc-btn ghost" onClick={() => setProj(null)}>→ كل المشاريع</button>{PROJECT_REPOS[p.id] ? <button type="button" className="cc-btn" onClick={() => onReview(p.id)}>مراجعة المشروع على GitHub</button> : null}</div>
        <Sec title={p.name} right={<Badge s={p.status} />}>
            <p>{p.description}</p>
            <div className="cc-facts"><span>الفئة: {p.category}</span><span>الأولوية: {p.priority}</span><span>بدأ: {fmtDay(p.startDate)}</span>{activity?.[p.id] ? <span>آخر نشاط (حي): {fmtDate(activity[p.id].at)} — {activity[p.id].label}</span> : null}<span>التقدم {s.pct}%{staleData ? ' (سجل ' + fmtDate(d.generatedAt) + ')' : ''}</span></div>
            <div className="cc-prog"><i style={{ width: s.pct + '%' }} /></div>
            <p><b>الخطوة التالية:</b> {p.nextAction || 'غير محددة'}</p>{p.notes && <p><b>ملاحظات:</b> {p.notes}</p>}
        </Sec>
        {p.entity && <Sec title="الكيان في المنظومة" right={<span className="cc-badge cc-b-cy">{p.sector}</span>}>
            <div className="cc-facts"><span><b>الأداء:</b> غير متاح هنا، الأرقام الحية في مركز الإعلام</span><span><b>المحتوى:</b> {vids.length} فيديو، {fls.length} ملف مسجل</span><span><b>المهام:</b> {s.open} مفتوحة من {s.total}</span><span><b>التنبيهات:</b> {tasks.filter((t: Rec) => ['متعثر', 'بانتظار قرار', 'غير مؤكد'].includes(t.status)).length} تحتاج قرارا أو تأكيدا</span><span><b>العلاقات:</b> {deps.length} اعتماد، {ins.length} تعليمة</span></div>
            
            <small className="cc-note">هذه المساحة تعرض ما هو مسجل في هذا النظام فقط. أرقام الأداء والوصول والنمو تأتي من مركز الإعلام، ولا أنسخها هنا حتى لا تتكرر أو تتعارض.</small></Sec>}
        <Sec title={`المهام (${tasks.length})`}>{tasks.length === 0 ? <Empty t="لا مهام" /> : tasks.map((t: Rec) => <L key={t.id} kind="task" id={t.id}><b>{t.description}</b><Badge s={t.status} /></L>)}<small className="cc-note">لا توجد مهام فرعية مسجلة: الهيكل جاهز ولم تُسجل أي واحدة.</small></Sec>
        <Sec title={`الطلبات (${reqs.length})`}>{reqs.length === 0 ? <Empty t="لا طلبات" /> : reqs.map((r: Rec) => <L key={r.id} kind="request" id={r.id}><b>{r.description}</b><small>{fmtDate(r.at)}</small></L>)}</Sec>
        <Sec title={`التعليمات المرتبطة (${ins.length})`}>{ins.length === 0 ? <Empty t="لا تعليمات مرتبطة" /> : ins.slice(0, 30).map((i: Rec) => <L key={i.id} kind="instruction" id={i.id}><b>{i.title}</b><Badge s={i.status} /></L>)}</Sec>
        <Sec title={`الفيديوهات (${vids.length})`}>{vids.length === 0 ? <Empty t="لا فيديوهات" /> : vids.map((v: Rec) => <L key={v.id} kind="video" id={v.id}><b>{v.title}</b><small>{STAGE_AR[v.stage]}</small></L>)}</Sec>
        <Sec title={`الملفات (${fls.length})`}>{fls.length === 0 ? <Empty t="لا ملفات" /> : fls.map((f: Rec) => <L key={f.id} kind="file" id={f.id}><span>{f.id}</span><b>{f.name}</b></L>)}</Sec>
        <Sec title="الاعتماديات">{deps.length === 0 ? <Empty t="لا اعتماديات مسجلة" /> : deps.map((t: Rec) => <div key={t.id}>{t.id} تعتمد على {t.deps.join('، ')}</div>)}</Sec>
        <Sec title="المخاطر والعوائق">{risks.length === 0 ? <Empty t="لا مخاطر مسجلة لهذا المشروع" /> : risks.map((r: any) => <div key={r.id}><b>{r.title}</b><p>{r.why}</p></div>)}</Sec>
        <Sec title="الإجراءات القادمة">{(() => { const up = tasks.filter((t: Rec) => !['مكتمل', 'ملغي'].includes(t.status) && t.nextAction); return up.length === 0 ? <Empty t="لا إجراءات قادمة مسجلة" /> : up.map((t: Rec) => <div key={t.id}><b>{t.description}</b><p>{t.nextAction}</p></div>); })()}</Sec>
        <Sec title={`تاريخ النشاط (${evs.length})`}>{evs.length === 0 ? <Empty t="لا أحداث" /> : <ul className="cc-tl">{evs.slice(0, 40).map((e: Rec) => <li key={e.id}><span className="cc-ico">●</span><div><b>{e.desc}</b><small>{fmtDate(e.at)} · {e.type}</small></div></li>)}</ul>}</Sec>
    </div>;
}


// ---------- Decisions ----------
const DEC_SET = ['غير مؤكد', 'قيد التنفيذ', 'بانتظار قرار', 'متعثر'];
const DEC_LABEL: Record<string, string> = { 'قيد التنفيذ': 'كمّل الشغل', 'مكتمل': 'تمت', 'ملغي': 'ألغِ' };
function Decisions({ d, ops, push, open }: any) {
    const [shared, setShared] = useState('');
    const decidedIds = new Set((ops || []).filter((o: Op) => o.t === 'status' && o.kind === 'task').map((o: any) => o.id));
    const pending = d.tasks.filter((t: Rec) => DEC_SET.includes(t.status) && !t.decided && !decidedIds.has(t.id));
    const last: Record<string, string> = {};
    (ops || []).forEach((o: any) => { if (o.t === 'status' && o.kind === 'task') last[o.id] = o.to; });
    const done = Object.entries(last).map(([id, to]) => ({ t: d.tasks.find((x: Rec) => x.id === id), to })).filter((x) => x.t);
    const text = done.length ? 'قراراتي على المهام:\n' + done.map((x) => `${DEC_LABEL[x.to] || x.to}: ${x.t.description.slice(0, 60)}`).join('\n') : '';
    const decide = (t: Rec, to: string) => push({ t: 'status', at: new Date().toISOString(), kind: 'task', id: t.id, to });
    const send = async () => { try { if ((navigator as any).share) { await (navigator as any).share({ text }); setShared('تم فتح المشاركة: اختر المحادثة معي.'); } else setShared('المشاركة غير متاحة هنا: استخدم زر النسخ ثم ألصقها في المحادثة.'); } catch { setShared('أُلغيت المشاركة. تقدر تنسخ النص بدلها.'); } };
    return <Sec title={`تحتاج قرارك (${pending.length})`}>
        <p className="cc-note">اضغط قرارا واحدا لكل مهمة: «كمّل الشغل في النقطة دي» تبقى شغالة وأكمّلها، «تمت» تُقفل كمكتملة، «ألغِ» تُلغى. القرار بيتحفظ على جهازك فورًا ويظهر في الملخص تحت.</p>
        {pending.length === 0 ? <Empty t="لا مهام تنتظر قرارك" /> : <div className="cc-dec">{pending.map((t: Rec) => <div key={t.id} className="cc-card cc-decrow"><div><button type="button" className="cc-link" onClick={() => open('task', t.id)}>{t.description}</button><small>{pname(d, t.project)} · <Badge s={t.status} /></small>
                {(t.missing || []).length > 0 && <small className="cc-miss"><b>ناقص عندي:</b> {t.missing.join(' · ')}</small>}
                <details className="cc-ctx"><summary>ما لدي عن هذه المهمة</summary><ul>
                    <li>الخطوة التالية: {t.nextAction || 'غير مسجلة'}</li>
                    <li>آخر حالة: {t.status} ({t.basis})</li>
                    <li>بدأت: {fmtDate(t.created)}</li>
                    <li>طلبات مرتبطة: {(t.requests || []).length ? (t.requests || []).map((id: string) => id + ' ' + ((d.requests.find((r: Rec) => r.id === id) || {}).description || '').slice(0, 50)).join(' | ') : 'لا طلب مرتبط في السجل'}</li>
                    <li>تعليمات سارية على المشروع: {d.instructions.filter((i: Rec) => i.status === 'سارية' && (i.projects || []).includes(t.project)).length}</li>
                    <li>اعتماديات: {(t.deps || []).join('، ') || 'لا شيء'}</li>
                    <li>ملفات: {(t.files || []).length || 'لا ملفات مسجلة'}</li>
                    <li>سجل المحادثة الكامل عندي بمعرّف الوكيل: <span dir="ltr">{t.agentId ? t.agentId.slice(-8) : 'غير متاح'}</span></li>
                </ul></details></div><div className="cc-mv"><button type="button" className="cc-primary" onClick={() => decide(t, 'قيد التنفيذ')}>كمّل الشغل في النقطة دي</button><button type="button" onClick={() => decide(t, 'مكتمل')}>تمت</button><button type="button" onClick={() => decide(t, 'ملغي')}>ألغِ</button></div></div>)}</div>}
        {done.length > 0 && <div><h4>قراراتك في الجلسة دي ({done.length})</h4><textarea readOnly className="cc-ta" value={text} /><div className="cc-mv"><button type="button" onClick={send}>إرسال لي في المحادثة</button><a className="cc-btn" href={'https://t.me/share/url?url=%20&text=' + encodeURIComponent(text)} target="_blank" rel="noopener noreferrer">إرسال عبر تيليجرام</a><CopyButton text={text} label="نسخ القرارات" compact /></div>{shared && <small className="cc-note">{shared}</small>}<small className="cc-note">القرارات لا تصلني تلقائيا ولا تتحفظ على الجهاز: لازم ترسل الملخص (مشاركة أو لصق) قبل ما تقفل الصفحة. لو قفلتها قبل الإرسال، القرار يضيع وترجع المهمة زي ما كانت.</small></div>}
    </Sec>;
}

// ---------- Tasks ----------
function Tasks({ d, now, open, push, nid, ops, onReview }: any) {
    const [fp, setFp] = useState(''); const [fs, setFs] = useState(''); const [tx, setTx] = useState('');
    const [desc, setDesc] = useState(''); const [pr, setPr] = useState(d.projects[0]?.id || ''); const [nx, setNx] = useState(''); const [due, setDue] = useState(''); const [err, setErr] = useState('');
    const rows = d.tasks.filter((t: Rec) => (!fp || t.project === fp) && (!fs || t.status === fs) && (!tx || norm(t.description + ' ' + t.nextAction).includes(norm(tx))));
    const add = () => { if (!desc.trim()) { setErr('اكتب وصف المهمة'); return; } setErr(''); push({ t: 'task', id: nid('T', d.tasks), at: new Date().toISOString(), description: desc.trim(), project: pr, next: nx.trim(), due: due ? new Date(due + 'T23:59:00+02:00').toISOString() : null }); setDesc(''); setNx(''); setDue(''); };
    return <div className="cc-grid">
        <Decisions d={d} ops={ops} push={push} open={open} />
        <Sec title="إضافة مهمة"><div className="cc-form"><input placeholder="وصف المهمة" value={desc} onChange={(e) => setDesc(e.target.value)} /><select value={pr} onChange={(e) => setPr(e.target.value)}>{d.projects.map((p: Rec) => <option key={p.id} value={p.id}>{p.name}</option>)}</select><input placeholder="الخطوة التالية" value={nx} onChange={(e) => setNx(e.target.value)} /><input type="date" value={due} onChange={(e) => setDue(e.target.value)} aria-label="الاستحقاق" /><button type="button" className="cc-btn" onClick={add}>إضافة</button></div>{err && <p className="cc-err">{err}</p>}<small className="cc-note">المهمة بتتحفظ على جهازك وتفضل بعد قفل التطبيق، وأرقام الرئيسية بتتحسب منها.</small></Sec>
        <Sec title={`المهام (${rows.length} من ${d.tasks.length})`}>
            <div className="cc-filters"><input placeholder="بحث" value={tx} onChange={(e) => setTx(e.target.value)} /><select value={fp} onChange={(e) => setFp(e.target.value)}><option value="">كل المشاريع</option>{d.projects.map((p: Rec) => <option key={p.id} value={p.id}>{p.name}</option>)}</select><select value={fs} onChange={(e) => setFs(e.target.value)}><option value="">كل الحالات</option>{TASK_STATUSES.map((s) => <option key={s}>{s}</option>)}</select></div>
            {rows.length === 0 ? <Empty t="لا مهام مطابقة" /> : <div className="cc-tablewrap"><table className="cc-table"><thead><tr><th>المهمة</th><th>المشروع</th><th>الحالة</th><th>الخطوة التالية</th><th>الاستحقاق</th><th>مراجعة</th></tr></thead><tbody>{rows.map((t: Rec) => <tr key={t.id} className={isOverdue(t, now) ? 'late' : ''}><td><button type="button" className="cc-link" onClick={() => open('task', t.id)}>{t.description}</button></td><td>{pname(d, t.project)}</td><td><select className={'cc-st cc-b-' + (STATUS_CLR[t.status] || 'mu')} value={t.status} onChange={(e) => push({ t: 'status', at: new Date().toISOString(), kind: 'task', id: t.id, to: e.target.value })}>{TASK_STATUSES.map((s) => <option key={s}>{s}</option>)}</select></td><td>{t.nextAction || '—'}</td><td>{t.due ? fmtDay(t.due) : '—'}</td><td>{PROJECT_REPOS[t.project] ? <button type="button" className="cc-link" onClick={() => onReview(t.project)}>مراجعة</button> : null}</td></tr>)}</tbody></table></div>}
        </Sec>
    </div>;
}



// اسم يظهر للمستخدم بدل أي معرّف داخلي
function titleOf(d: any, kind: string, id: string): string {
    const pick = (arr: any[], key: string) => (arr || []).find((x: any) => x.id === id)?.[key] || '';
    if (kind === 'task') return pick(d.tasks, 'description') || 'مهمة';
    if (kind === 'request') return pick(d.requests, 'description') || 'طلب';
    if (kind === 'instruction') return pick(d.instructions, 'category') || 'تعليمة';
    if (kind === 'video') return pick(d.videos, 'title') || 'فيديو';
    if (kind === 'account') return pick(d.accounts, 'handle') || 'حساب';
    if (kind === 'file') return pick(d.files, 'name') || 'ملف';
    if (kind === 'project') return pick(d.projects, 'name') || 'مشروع';
    return 'تفاصيل';
}

// ---------- Project review (GitHub) ----------
function ReviewPanel({ projectId, d, data, onClose, push }: any) {
    const p = d.projects.find((x: Rec) => x.id === projectId);
    const repos = PROJECT_REPOS[projectId] || [];
    const askReview = (full: string) => {
        push({ t: 'task', id: 'TR' + Date.now().toString().slice(-6), at: new Date().toISOString(), description: `مراجعة: ${p?.name || projectId} — ${full}`, project: projectId, next: 'راجع آخر كوميت والـPRs والـissues وحالة آخر بناء', due: null });
    };
    return <div className="cc-grid cc-review">
        <div className="cc-row"><button type="button" className="cc-btn ghost" onClick={onClose}>→ رجوع</button></div>
        <Sec title={`مراجعة: ${p?.name || projectId}`} right={<span className="cc-badge">{repos.length} مستودع</span>}>
            {repos.length === 0 && <p className="cc-note">مفيش مستودع مربوط بالمشروع ده، فمفيش بيانات مراجعة.</p>}
            {repos.length > 0 && !data && <p className="cc-note">ملف بيانات المراجعة لسه مش متاح (بيتحدث كل ٣٠ دقيقة من GitHub).</p>}
            {repos.map((full: string) => {
                const r: RepoReview | undefined = data?.repos?.[full];
                return <div key={full} className="cc-review-repo">
                    <div className="cc-row"><b dir="ltr">{full}</b><a href={`https://github.com/${full}`} target="_blank" rel="noreferrer noopener">فتح ↗</a></div>
                    {!r && <small className="cc-note">لسه مفيش بيانات لهذا المستودع في الملف.</small>}
                    {r && !r.ok && <small className="cc-err">تعذر السحب: {r.error}</small>}
                    {r && r.ok && <>
                        {r.last_commit ? <div className="cc-facts"><span>آخر كوميت: {r.last_commit.message}</span><span>صاحبه: {r.last_commit.author || '—'}</span><span>وقته: {fmtDate(r.last_commit.date)}</span><span dir="ltr">{r.last_commit.sha}</span>{r.last_commit.url && <a href={r.last_commit.url} target="_blank" rel="noreferrer noopener">افتح الكوميت ↗</a>}</div> : <small className="cc-note">مفيش كوميتات مسجلة.</small>}
                        {r.last_run ? <div className="cc-facts"><span>آخر بناء: {r.last_run.name || '—'}</span><span>الحالة: {RUN_AR[r.last_run.status || ''] || r.last_run.status || '—'}{r.last_run.conclusion ? ' · ' + (RUN_AR[r.last_run.conclusion] || r.last_run.conclusion) : ''}</span><span>آخر تحديث: {fmtDate(r.last_run.updated_at)}</span>{r.last_run.url && <a href={r.last_run.url} target="_blank" rel="noreferrer noopener">افتح البناء ↗</a>}</div> : <small className="cc-note">مفيش عمليات Actions مسجلة.</small>}
                        <div className="cc-facts">
                            <span>الفروع: {r.branches ?? '—'}</span><span>PRs مفتوحة: {r.open_prs ?? '—'}</span><span>Issues مفتوحة: {r.open_issues ?? '—'}</span><span>تنبيهات Dependabot: {r.dependabot === null || r.dependabot === undefined ? '—' : r.dependabot}</span>
                        </div>
                        {r.limited && <small className="cc-noact">{r.limited}</small>}
                    </>}
                    <button type="button" className="cc-btn" onClick={() => askReview(full)}>اطلب مراجعة</button>
                </div>;
            })}
            {data && (() => {
                const mapped = new Set(Object.values(PROJECT_REPOS).flat());
                const others = Object.keys(data.repos || {}).filter((f) => !mapped.has(f));
                if (!others.length) return null;
                return <div className="cc-review-repo">
                    <div className="cc-row"><b>مستودعات تانية في الحسابات ({others.length})</b></div>
                    {others.map((full) => { const r = data.repos[full]; return <div key={full} className="cc-facts">
                        <span dir="ltr">{full}</span>
                        <span>{r?.last_commit ? r.last_commit.message.slice(0, 50) : 'مفيش كوميت'}</span>
                        <span>{r?.last_commit ? fmtDate(r.last_commit.date) : ''}</span>
                        <a href={'https://github.com/' + full} target="_blank" rel="noreferrer noopener">فتح ↗</a>
                        <button type="button" className="cc-link" onClick={() => askReview(full)}>اطلب مراجعة</button>
                    </div>; })}
                </div>;
            })()}
            <p className="cc-note">البيانات دي بتتسحب من GitHub كل ٣٠ دقيقة وتتحفظ في المستودع؛ مفيش أي توكن جوه التطبيق. «اطلب مراجعة» بتضيف مهمة في قايمة المهام.</p>
        </Sec>
    </div>;
}

// ---------- Videos ----------
function Videos({ d, open, push }: any) {
    const [drag, setDrag] = useState<string | null>(null);
    const move = (id: string, to: string) => { const v = d.videos.find((x: Rec) => x.id === id); if (v && v.stage !== to) push({ t: 'video', at: new Date().toISOString(), id, to }); };
    return <div className="cc-grid"><p className="cc-note">اسحب البطاقة إلى عمود آخر أو افتحها واختر المرحلة — التغيير بيتحفظ على جهازك.</p>
        <div className="cc-kanban">{STAGES.map((st) => { const cs = d.videos.filter((v: Rec) => v.stage === st); return <div key={st} className="cc-col2" onDragOver={(e) => e.preventDefault()} onDrop={() => { if (drag) move(drag, st); setDrag(null); }}>
            <h4>{STAGE_AR[st]} <i>{cs.length}</i></h4>
            {cs.length === 0 && <div className="cc-empty sm">لا فيديوهات في مرحلة «{STAGE_AR[st]}»</div>}
            {cs.map((v: Rec) => <div key={v.id} draggable onDragStart={() => setDrag(v.id)} className={'cc-card cc-vid r-' + v.rights}><button type="button" className="cc-rowbtn" onClick={() => open('video', v.id)}><b>{v.title}</b></button><small>{pname(d, v.project)} · {v.channel}</small><span className={'cc-rt r-' + v.rights}>{RIGHTS_AR[v.rights]}</span>
                <div className="cc-mv">{STAGES.filter((s) => s !== st).slice(0, 5).map((s) => <button type="button" key={s} onClick={() => move(v.id, s)}>{STAGE_AR[s]}</button>)}</div></div>)}</div>; })}</div>
        <p className="cc-note">«موثّق» فقط حين تُوثق الحقوق فعلا. أي حالة أخرى تُعامل كغير مخلّاة حقوقيا.</p></div>;
}

// ---------- Engagement (التفاعلات) ----------
// كل رقم هنا من data/engagement.json (GitHub Actions كل ٣٠ دقيقة). اللي المصدر مرجّعوش بيتشال.
function Engagement() {
    const [data, setData] = useState<EngagementData | null>(null);
    const [err, setErr] = useState('');
    useEffect(() => { let alive = true; fetchEngagement().then((x) => { if (alive) setData(x); }).catch((e) => { if (alive) setErr(String((e && e.message) || e)); }); return () => { alive = false; }; }, []);
    if (err) return <Sec title="التفاعلات"><p className="cc-err">تعذّر سحب أرقام التفاعلات الآن ({err}). مفيش أرقام قديمة بتتعرض مكانها.</p></Sec>;
    if (!data) return <Sec title="التفاعلات"><div className="cc-skel"><i /><i /><i /></div></Sec>;
    const pages: FbPage[] = Object.values(data.facebook || {});
    const videos: YtVideo[] = (data.youtube && data.youtube.videos) || [];
    const scored = pages.filter((p) => p.week).map((p) => ({ p, e: engagementOf(p.week) as number }));
    const best = scored.length ? scored.reduce((a, b) => (b.e > a.e ? b : a)) : null;
    const worst = scored.length ? scored.reduce((a, b) => (b.e < a.e ? b : a)) : null;
    const withViews = videos.filter((v) => typeof v.views === 'number');
    const vBest = withViews.length ? withViews.reduce((a, b) => ((b.views as number) > (a.views as number) ? b : a)) : null;
    const vWorst = withViews.length ? withViews.reduce((a, b) => ((b.views as number) < (a.views as number) ? b : a)) : null;
    const subs = data.youtube && data.youtube.channel && data.youtube.channel.subscribers_text;
    return <>
        <Sec title={`التفاعلات (${ar(pages.length)} صفحة · ${ar(videos.length)} فيديو)`}>
            <p className="cc-note">كل رقم جنبه وقت سحبه من المصدر، والرقم اللي المصدر مش بيرجّعه مش بيتعرض.</p>
            {(() => { const fbAt = Object.values(data.facebook || {}).find((p) => p.fetched_at)?.fetched_at; return <>
                <div className="cc-note">آخر سحب فيسبوك: {fbAt ? formatFetched(fbAt) : 'مفيش سحب ناجح'}</div>
                <div className="cc-note" style={{ marginBottom: 8 }}>آخر سحب يوتيوب: {data.youtube && data.youtube.fetched_at ? formatFetched(data.youtube.fetched_at) : 'مفيش سحب ناجح'}</div>
            </>; })()}
            {(best || worst) && <div className="cc-card cc-wide">
                <b>آخر ٧ أيام</b>
                {best && <div><small>الأقوى: {best.p.name}</small><div className="cc-stats"><span>إجمالي تفاعل {num(best.e)}</span><span>لايك {num(best.p.week?.likes)}</span><span>كومنت {num(best.p.week?.comments)}</span><span>شير {num(best.p.week?.shares)}</span></div></div>}
                {worst && best && worst.p.page_id !== best.p.page_id && <div><small>الأضعف: {worst.p.name}</small><div className="cc-stats"><span>إجمالي تفاعل {num(worst.e)}</span><span>لايك {num(worst.p.week?.likes)}</span><span>كومنت {num(worst.p.week?.comments)}</span><span>شير {num(worst.p.week?.shares)}</span></div></div>}
            </div>}
            <div className="cc-cards">
                {pages.map((p) => <div key={p.page_id} className="cc-card">
                    <b>{p.name}</b>
                    {typeof p.followers === 'number' && <div><small>متابعين: {num(p.followers)}</small></div>}
                    {p.week && <small>آخر ٧ أيام ({num(p.week.posts)} بوست)</small>}
                    {p.week && <div className="cc-stats"><span>لايك {num(p.week.likes)}</span><span>كومنت {num(p.week.comments)}</span><span>شير {num(p.week.shares)}</span><span>إجمالي تفاعل {num(engagementOf(p.week))}</span></div>}
                    {p.fetched_at && <small>سحب: {formatFetched(p.fetched_at)}</small>}
                    {p.followers_error && <small className="cc-err">المتابعين مش متاحين من المصدر دلوقتي</small>}
                </div>)}
            </div>
        </Sec>
        <Sec title={`يوتيوب (${ar(videos.length)} فيديو)`}>
            {subs ? <p className="cc-note">مشتركين القناة: {ar(subs)}، كما هو مكتوب في صفحة القناة.</p> : <p className="cc-note">عدد المشتركين مش ظاهر من المصدر دلوقتي، فمش بيتعرض.</p>}
            {(vBest || vWorst) && <div className="cc-card cc-wide">
                <b>آخر ٧ أيام (بالفيديوهات المنشورة)</b>
                {vBest && <div><small>الأقوى: {ar(vBest.title || '')} · {num(vBest.views)} مشاهدة</small></div>}
                {vWorst && vBest && vWorst.id !== vBest.id && <div><small>الأضعف: {ar(vWorst.title || '')} · {num(vWorst.views)} مشاهدة</small></div>}
            </div>}
            <div className="cc-cards">
                {videos.map((v) => <div key={v.id} className="cc-card">
                    <a href={v.url} target="_blank" rel="noreferrer"><b>{ar(v.title || v.id)}</b></a>
                    {typeof v.views === 'number' && <div><small>مشاهدات: {num(v.views)}</small></div>}
                    {typeof v.likes === 'number' && <div><small>لايكات: {num(v.likes)}</small></div>}
                    {v.fetched_at && <small>سحب: {formatFetched(v.fetched_at)}</small>}
                </div>)}
            </div>
        </Sec>
        <Sec title="تعريفات الأرقام">
            <ul className="cc-note">
                <li>تفاعل البوست = لايكات + كومنتات + مشاركات.</li>
                <li>«آخر ٧ أيام» = البوستات المنشورة في آخر ٧ أيام من وقت السحب، مش تفاعل حدث في الأسبوع ده.</li>
                <li>متابعين الصفحة من Graph API (followers_count). مشاهدات ولايكات الفيديو من صفحة الفيديو نفسها.</li>
                <li>لايكات يوتيوب بتظهر بس لما الصفحة تكتبها؛ غير كده السطر بيتشال.</li>
            </ul>
        </Sec>
    </>;
}

// ---------- Accounts ----------
function Accounts({ d, open }: any) {
    const [f, setF] = useState('');
    const rows = d.accounts.filter((a: Rec) => !f || a.status === f);
    return <Sec title={`الحسابات (${rows.length})`} right={<select value={f} onChange={(e) => setF(e.target.value)}><option value="">كل الحالات</option>{[...new Set(d.accounts.map((a: Rec) => a.status))].map((s: any) => <option key={s}>{s}</option>)}</select>}>
        <p className="cc-note">معرّفات وأرقام صفحات فقط. لا كلمات سر ولا توكنات ولا إيميلات شخصية. حالة التوكن لكل صفحة غير متاحة من هنا.</p>
        <div className="cc-tablewrap"><table className="cc-table"><thead><tr><th>#</th><th>المنصة</th><th>المعرّف</th><th>المشروع</th><th>الحالة</th><th>الدور</th><th>آخر نشاط</th><th>ملاحظات</th></tr></thead><tbody>{rows.map((a: Rec) => <tr key={a.id}><td><button type="button" className="cc-link" onClick={() => open('account', a.id)}>{a.handle || a.platform}</button></td><td>{a.platform}</td><td dir="ltr">{a.handle}</td><td>{pname(d, a.project)}</td><td><Badge s={a.status} /></td><td>{a.role}</td><td>{a.lastActivity ? fmtDate(a.lastActivity) : 'غير معروف'}</td><td>{a.notes}</td></tr>)}</tbody></table></div></Sec>;
}

// ---------- Rules ----------
function Rules({ d, insights, open }: any) {
    const [q, setQ] = useState(''); const [c, setC] = useState(''); const [p, setP] = useState(''); const [st, setSt] = useState('سارية');
    const cats = [...new Set(d.instructions.map((i: Rec) => i.category))] as string[];
    const rows = d.instructions.filter((i: Rec) => (!q || norm(i.full + i.title).includes(norm(q))) && (!c || i.category === c) && (!p || (i.projects || []).includes(p)) && (!st || i.status === st));
    const flagged = new Set(insights.filter((i: any) => i.group === 'تناقض').flatMap((i: any) => i.records.filter((r: any) => r.kind === 'instruction').map((r: any) => r.id)));
    const conflicts = insights.filter((i: any) => i.group === 'تناقض' && i.records.some((r: any) => r.kind === 'instruction'));
    return <div className="cc-grid">
        {conflicts.length > 0 && <Sec title={`تنبيهات تعارض وتكرار (${conflicts.length})`}>{conflicts.map((i: any) => <div key={i.id} className="cc-warn"><b>{i.title}</b><p>{i.why}</p><div>{i.records.map((r: any) => <button type="button" key={r.id} className="cc-chip" onClick={() => open(r.kind, r.id)}>{titleOf(d, r.kind, r.id)}</button>)}</div></div>)}</Sec>}
        <Sec title={`التعليمات (${rows.length} من ${d.instructions.length})`}>
            <div className="cc-filters"><input placeholder="بحث نصي كامل" value={q} onChange={(e) => setQ(e.target.value)} /><select value={c} onChange={(e) => setC(e.target.value)}><option value="">كل التصنيفات</option>{cats.map((x) => <option key={x}>{x}</option>)}</select><select value={p} onChange={(e) => setP(e.target.value)}><option value="">كل المشاريع</option>{d.projects.map((x: Rec) => <option key={x.id} value={x.id}>{x.name}</option>)}</select><select value={st} onChange={(e) => setSt(e.target.value)}><option value="">كل الحالات</option><option>سارية</option><option>ملغاة</option></select></div>
            {rows.length === 0 ? <Empty t="لا تعليمات مطابقة" /> : rows.map((i: Rec) => <button type="button" key={i.id} className={'cc-card cc-ins' + (flagged.has(i.id) ? ' flag' : '')} onClick={() => open('instruction', i.id)}><div className="cc-row"><b>{i.category}</b><Badge s={i.status} /></div><p>{i.full}</p><small>{i.source}{flagged.has(i.id) ? ' · موسومة للمراجعة' : ''}</small></button>)}
        </Sec></div>;
}

// ---------- Log ----------
function Log({ d, open, push, nid }: any) {
    const [tab, setTab] = useState('req');
    const [q, setQ] = useState(''); const [fp, setFp] = useState(''); const [fs, setFs] = useState(''); const [fr, setFr] = useState(''); const [ft, setFt] = useState(''); const [from, setFrom] = useState(''); const [to, setTo] = useState('');
    const [sort, setSort] = useState<[string, number]>(['at', -1]); const [page, setPage] = useState(0); const [csv, setCsv] = useState('');
    const [desc, setDesc] = useState(''); const [ty, setTy] = useState('ملاحظة'); const [pr, setPr] = useState(d.projects[0]?.id || ''); const [err, setErr] = useState('');
    const types = [...new Set(d.requests.map((r: Rec) => r.type))] as string[];
    const rows = d.requests.filter((r: Rec) => (!q || norm(r.description + r.notes).includes(norm(q))) && (!fp || r.project === fp) && (!fs || r.status === fs) && (!fr || r.priority === fr) && (!ft || r.type === ft) && (!from || cairoDay(r.at) >= from) && (!to || cairoDay(r.at) <= to))
        .sort((a: Rec, b: Rec) => (a[sort[0]] > b[sort[0]] ? 1 : -1) * sort[1]);
    const PS = 15; const pages = Math.max(1, Math.ceil(rows.length / PS)); const cur = Math.min(page, pages - 1);
    const th = (k: string, l: string) => <th><button type="button" className="cc-link" onClick={() => setSort([k, sort[0] === k ? -sort[1] : -1])}>{l}{sort[0] === k ? (sort[1] > 0 ? ' ↑' : ' ↓') : ''}</button></th>;
    const add = () => { if (!desc.trim()) { setErr('اكتب وصف الطلب'); return; } setErr(''); push({ t: 'req', id: nid('R', d.requests), at: new Date().toISOString(), description: desc.trim(), type: ty, project: pr }); setDesc(''); };
    return <div className="cc-grid">
        <div className="cc-tabs"><button type="button" className={tab === 'req' ? 'is-on' : ''} onClick={() => setTab('req')}>سجل الطلبات</button><button type="button" className={tab === 'ev' ? 'is-on' : ''} onClick={() => setTab('ev')}>الأحداث (سجل لا يُحذف)</button></div>
        {tab === 'req' ? <>
            <Sec title="إضافة طلب"><div className="cc-form"><input placeholder="وصف الطلب" value={desc} onChange={(e) => setDesc(e.target.value)} /><input value={ty} onChange={(e) => setTy(e.target.value)} placeholder="النوع" /><select value={pr} onChange={(e) => setPr(e.target.value)}>{d.projects.map((p: Rec) => <option key={p.id} value={p.id}>{p.name}</option>)}</select><button type="button" className="cc-btn" onClick={add}>إضافة</button></div>{err && <p className="cc-err">{err}</p>}</Sec>
            <Sec title={`الطلبات (${rows.length})`}>
                <div className="cc-filters"><input placeholder="بحث نصي" value={q} onChange={(e) => { setQ(e.target.value); setPage(0); }} /><select value={fp} onChange={(e) => { setFp(e.target.value); setPage(0); }}><option value="">كل المشاريع</option>{d.projects.map((p: Rec) => <option key={p.id} value={p.id}>{p.name}</option>)}</select><select value={fs} onChange={(e) => { setFs(e.target.value); setPage(0); }}><option value="">كل الحالات</option>{REQ_STATUSES.map((s) => <option key={s}>{s}</option>)}</select><select value={fr} onChange={(e) => { setFr(e.target.value); setPage(0); }}><option value="">كل الأولويات</option><option>عالية</option><option>متوسطة</option><option>منخفضة</option></select><select value={ft} onChange={(e) => { setFt(e.target.value); setPage(0); }}><option value="">كل الأنواع</option>{types.map((s) => <option key={s}>{s}</option>)}</select><input type="date" value={from} onChange={(e) => { setFrom(e.target.value); setPage(0); }} aria-label="من" /><input type="date" value={to} onChange={(e) => { setTo(e.target.value); setPage(0); }} aria-label="إلى" /></div>
                {rows.length === 0 ? <Empty t="لا طلبات مطابقة" /> : <div className="cc-tablewrap"><table className="cc-table"><thead><tr>{th('id', '#')}{th('at', 'التاريخ')}{th('description', 'الطلب')}{th('type', 'النوع')}<th>المشروع</th>{th('status', 'الحالة')}</tr></thead><tbody>{rows.slice(cur * PS, cur * PS + PS).map((r: Rec) => <tr key={r.id}><td>{r.id}</td><td>{fmtDate(r.at)}</td><td><button type="button" className="cc-link" onClick={() => open('request', r.id)}>{r.description}</button></td><td>{r.type}</td><td>{pname(d, r.project)}</td><td><select className={'cc-st cc-b-' + (STATUS_CLR[r.status] || 'mu')} value={r.status} onChange={(e) => push({ t: 'status', at: new Date().toISOString(), kind: 'request', id: r.id, to: e.target.value })}>{REQ_STATUSES.map((s) => <option key={s}>{s}</option>)}</select></td></tr>)}</tbody></table></div>}
                <div className="cc-pager"><button type="button" className="cc-btn ghost" disabled={cur === 0} onClick={() => setPage(cur - 1)}>السابق</button><span>صفحة {cur + 1} من {pages}</span><button type="button" className="cc-btn ghost" disabled={cur >= pages - 1} onClick={() => setPage(cur + 1)}>التالي</button>
                    <button type="button" className="cc-btn" onClick={() => setCsv(toCSV(rows, [['id', 'المعرف'], ['at', 'التاريخ'], ['description', 'الطلب'], ['type', 'النوع'], ['project', 'المشروع'], ['status', 'الحالة'], ['priority', 'الأولوية']]))}>تصدير CSV للنتائج المفلترة ({rows.length})</button></div>
                {csv && <div><small className="cc-note">المتصفح هنا يمنع تنزيل الملفات، فالـ CSV يظهر كنص تنسخه.</small><textarea readOnly className="cc-ta" value={csv} /><CopyButton text={csv} label="نسخ CSV" compact /></div>}
            </Sec></> :
            <Sec title={`الأحداث (${d.events.length})`}>{d.events.length === 0 ? <Empty t="لا أحداث" /> : <ul className="cc-tl">{d.events.slice(0, 200).map((e: Rec) => <li key={e.id}><span className="cc-ico">●</span><div><b>{e.desc}</b><small>{e.id} · {fmtDate(e.at)} · {e.type} · {pname(d, e.project)}{e.prev ? ` · من ${e.prev}` : ''}{e.next ? ` إلى ${e.next}` : ''} · المصدر: {e.source}{e.link ? '' : ''}</small></div></li>)}</ul>}</Sec>}
    </div>;
}

// ---------- Intelligence ----------
// ---------- Files ----------
function Files({ d, open }: any) {
    return <Sec title={`سجل الملفات (${d.files.length})`}><p className="cc-note">روابط فقط. مسارات الملفات المحلية لا تُعرض.</p><div className="cc-tablewrap"><table className="cc-table"><thead><tr><th>الاسم</th><th>النوع</th><th>المشروع</th><th>وصف</th><th>الرابط</th></tr></thead><tbody>{d.files.map((f: Rec) => <tr key={f.id}><td><button type="button" className="cc-link" onClick={() => open('file', f.id)}>{f.name}</button></td><td>{f.type}</td><td>{pname(d, f.project)}</td><td>{f.description}</td><td><a href={f.link} target="_blank" rel="noopener noreferrer">فتح</a></td></tr>)}</tbody></table></div></Sec>;
}

// ---------- Audit ----------
function Audit({ d, now, open }: any) {
    const staleData = !((now.getTime() - Date.parse(d.generatedAt)) / 3600000 <= 24);
    const a = audit(d, now);
    const R = ({ l, ids, kind }: { l: string; ids: string[]; kind: string }) => <div className="cc-audit-r"><b>{l}</b><span className={ids.length ? 'er' : 'ok'}>{ids.length}</span><div>{ids.slice(0, 10).map((x) => <button type="button" className="cc-chip" key={x} onClick={() => open(kind, x)}>{titleOf(d, kind, x)}</button>)}{ids.length > 10 && <small>+{ids.length - 10}</small>}</div></div>;
    return <div className="cc-grid"><p className="cc-note">هذا التقرير يُحسب لحظة فتح الصفحة من السجلات. لا توجد آلية تدقيق تعمل في الخلفية ولا إشعارات: لم يجرِ أي تدقيق تلقائي ليلي.</p>
        <Sec title={`تقرير ${fmtDay(a.today)}`}><div className="cc-facts"><span>تاريخ التقرير: {fmtDay(a.today)}</span><span>إجمالي الأحداث: {a.totalEvents}</span><span>{staleData ? `أحداث يوم ${fmtDate(d.generatedAt)}` : 'أحداث اليوم'}: {a.eventsToday}</span><span>{staleData ? 'طلبات جديدة في آخر يوم بالسجل' : 'طلبات جديدة اليوم'}: {a.newRequests}</span><span>{staleData ? 'مهام اكتملت في آخر يوم بالسجل' : 'مهام اكتملت اليوم'}: {a.completedToday}</span><span>مهام معلقة: {a.pending}</span><span>أعطال التسجيل: لا آلية تسجيل حي حتى تُسجَّل أعطال</span></div></Sec>
        <Sec title="فحوص التدقيق"><R l="سجلات بلا حدث" ids={a.notLogged} kind="task" /><R l="سجلات ناقصة" ids={a.incomplete} kind="task" /><R l="مهام مفتوحة بلا خطوة تالية" ids={a.noNext} kind="task" /><R l={`مشاريع نشطة بلا تحديث حديث (من بيانات ${fmtDate(d.generatedAt)})`} ids={a.staleP} kind="project" /><R l="عوائق قائمة" ids={a.blockers} kind="task" />
            <div className="cc-audit-r"><b>مهام غير مربوطة بطلب</b><span className="wa">{a.missingRel}</span><small>الربط صريح فقط، فالرقم مرتفع بطبيعته</small></div>
            <div className="cc-audit-r"><b>مزامنة فاشلة</b><span className="ok">0</span><small>لا مزامنة حية، البيانات مضمنة في النسخة</small></div></Sec>
        <Sec title={`سلامة البيانات (${a.integrityTotal - a.integrityFails.length} من ${a.integrityTotal} ناجح)`}>{a.integrityFails.length === 0 ? <div className="cc-okbox">كل فحوص السلامة ناجحة</div> : a.integrityFails.map((c: any) => <div key={c.name} className="cc-warn"><b>{c.name}</b><p>{c.detail}</p></div>)}</Sec></div>;
}

// ---------- Settings ----------
function Settings({ d, ops, setOps, saved, ic, syncedAt, syncReport, runCloudSync, upd, runCheck }: any) {
    const json = useMemo(() => JSON.stringify({ exportedAt: new Date().toISOString(), localEdits: ops, data: BASE }, null, 1), [ops]);
    const small = JSON.stringify({ localEdits: ops });
    const [sure, setSure] = useState(false);
    const [endpoint, setEndpoint] = useState('');
    const [token, setToken] = useState('');
    const [configMessage, setConfigMessage] = useState('');
    const [savingConfig, setSavingConfig] = useState(false);
    const [importText, setImportText] = useState('');
    const [importMessage, setImportMessage] = useState('');
    const native = Capacitor.isNativePlatform();
    useEffect(() => {
        if (native) getSyncEndpoint().then(setEndpoint).catch((e) => setConfigMessage(e instanceof Error ? e.message : 'تعذر تحميل الإعدادات'));
    }, [native]);
    const importLegacyEdits = () => {
        try {
            const parsed = JSON.parse(importText);
            const incoming = Array.isArray(parsed) ? parsed : parsed?.localEdits;
            if (!Array.isArray(incoming) || incoming.some((op: any) => !op || !['req', 'task', 'status', 'video'].includes(op.t) || typeof op.id !== 'string' || typeof op.at !== 'string')) {
                throw new Error('الملف لا يحتوي على قائمة تعديلات صالحة');
            }
            const known = new Set(ops.map((op: any) => [op.t, op.id, op.at].join('|')));
            const additions = incoming.filter((op: any) => { const key = [op.t, op.id, op.at].join('|'); if (known.has(key)) return false; known.add(key); return true; });
            if (!additions.length) {
                setImportMessage('كل التعديلات المستوردة موجودة بالفعل؛ لم يتكرر أي سجل.');
                return;
            }
            setOps([...ops, ...additions]);
            setImportText('');
            setImportMessage(`تم دمج ${additions.length} تعديل دون حذف التعديلات الحالية.`);
        } catch (e) {
            setImportMessage(e instanceof Error ? e.message : 'تعذر استيراد التعديلات');
        }
    };
    const saveConfig = async () => {
        setSavingConfig(true);
        setConfigMessage('');
        try {
            const parsed = new URL(endpoint.trim());
            if (parsed.protocol !== 'https:') throw new Error('عنوان الخادم يجب أن يبدأ بـ https://');
            await setSyncEndpoint(endpoint.trim());
            if (token.trim()) await setSyncToken(token.trim());
            setToken('');
            setConfigMessage('تم حفظ الإعدادات محليًا في قاعدة SQLite، والمفتاح في التخزين الآمن للجهاز.');
            await runCloudSync();
        } catch (e) {
            setConfigMessage(e instanceof Error ? e.message : 'تعذر حفظ الإعدادات');
        } finally {
            setSavingConfig(false);
        }
    };
    return <div className="cc-grid">
        <Sec title="التحديثات">
            <div className="cc-facts"><span>النسخة المثبتة: {APP_VERSION.name} (كود {APP_VERSION.code})</span><span>آخر فحص: {upd?.lastCheckedAt ? fmtDate(upd.lastCheckedAt) : 'لسه مفيش فحص'}</span></div>
            {upd?.info && (upd.info.available
                ? <p><b>فيه تحديث {upd.info.latestName}</b> — <a href={upd.info.apkUrl || upd.info.releaseUrl} target="_blank" rel="noreferrer noopener">نزّل النسخة الجديدة ↗</a></p>
                : <p className="cc-okbox">إنت على آخر نسخة ({APP_VERSION.name}).</p>)}
            <button type="button" className="cc-btn" onClick={() => runCheck && runCheck()}>البحث عن تحديثات</button>
        </Sec>
        <Sec title="حالة قاعدة البيانات"><div className="cc-facts"><span>المصدر: بيانات أساسية مضمنة + تعديلات محلية محفوظة</span><span>تاريخ بناء البيانات: {fmtDate(BASE.generatedAt)}</span><span>آخر إعادة حساب: {syncedAt.toLocaleTimeString('ar-EG')}</span><span>تعديلات محلية: {ops.length}</span><span>التخزين: {native ? 'SQLite Native على الجهاز' : 'IndexedDB في المتصفح'}</span></div>
            <p className="cc-warn">على Android تُحفظ التعديلات في قاعدة SQLite داخل مساحة التطبيق الخاصة. تبقى نسخة التخزين القديمة كما هي بعد نقل البيانات للتحقق وعدم فقدها.</p>
            {ic.map((c: any) => <div key={c.name} className="cc-audit-r"><b>{c.name}</b><span className={c.ok ? 'ok' : 'er'}>{c.ok ? '✓' : '✗'}</span><small>{c.detail}</small></div>)}</Sec>
        <Sec title="المزامنة بين الأجهزة">
            <p>التعديلات تحفظ أولًا داخل SQLite وطابور إرسال دائم. عند توافر الإنترنت والإعدادات، يسحب التطبيق التغييرات ويرفع الطابور تلقائيًا. أي تعارض يُحفظ منفصلًا ولا يستبدل التعديل المحلي بصمت.</p>
            <div className="cc-facts"><span>الحالة: {syncReport?.message || 'لم تبدأ المزامنة بعد'}</span><span>التعارضات المحفوظة: {syncReport?.conflicts ?? '—'}</span></div>
            {!native && <p className="cc-warn">إعداد المفتاح متاح من نسخة Android المثبتة فقط؛ لا يُحفظ أي مفتاح في المتصفح.</p>}
            {native && <><label>عنوان خادم Cloudflare Worker</label><input className="cc-input" type="url" value={endpoint} onChange={(e) => setEndpoint(e.target.value)} placeholder="https://your-worker.workers.dev" dir="ltr" />
                <label>مفتاح المزامنة (يُحفظ في Android Keystore)</label><input className="cc-input" type="password" value={token} onChange={(e) => setToken(e.target.value)} placeholder="اتركه فارغًا للإبقاء على المفتاح المحفوظ" autoComplete="new-password" dir="ltr" />
                <div className="cc-row"><button type="button" className="cc-btn" disabled={savingConfig} onClick={() => void saveConfig()}>{savingConfig ? 'جارٍ الحفظ…' : 'حفظ الإعدادات وتشغيل المزامنة'}</button><button type="button" className="cc-btn ghost" onClick={() => void runCloudSync()}>مزامنة الآن</button></div>
                {configMessage && <p className="cc-toast">{configMessage}</p>}</>}
        </Sec>
        <Sec title="تعديلاتك المحلية">{ops.length === 0 ? <Empty t="لا تعديلات محلية" /> : <><p>{ops.length} تعديل محفوظ محليًا. يمكنك نسخه للاحتفاظ بنسخة مستقلة.</p><textarea readOnly className="cc-ta" value={small} /><CopyButton text={small} label="نسخ التعديلات" compact />
            {!sure ? <button type="button" className="cc-btn ghost" onClick={() => setSure(true)}>مسح التعديلات المحلية</button> : <button type="button" className="cc-btn er" onClick={() => { setOps([]); setSure(false); }}>تأكيد المسح</button>}</>}</Sec>
        <Sec title="نقل تعديلات المتصفح القديم"><p>لو كانت التعديلات محفوظة في متصفح على نطاق مختلف، انسخ «التعديلات» أو النسخة الاحتياطية من التطبيق القديم والصق JSON هنا. سيتم دمج السجلات الجديدة فقط، مع الإبقاء على التعديلات الموجودة.</p><textarea className="cc-ta tall" value={importText} onChange={(e) => setImportText(e.target.value)} placeholder='الصق JSON الذي يحتوي على localEdits هنا' /><div className="cc-row"><button type="button" className="cc-btn" onClick={importLegacyEdits} disabled={!importText.trim()}>استيراد ودمج التعديلات</button></div>{importMessage && <p className="cc-toast">{importMessage}</p>}</Sec>
        <Sec title="نسخة احتياطية كاملة (JSON)"><p>تشمل البيانات الأساسية والتعديلات المحلية الحالية. احتفظ بها خارج الهاتف.</p><textarea readOnly className="cc-ta tall" value={json} /><CopyButton text={json} label="نسخ النسخة الاحتياطية" compact /></Sec>
        <Sec title="الخصوصية"><ul className="cc-list"><li>قاعدة SQLite محفوظة داخل مساحة التطبيق على الجهاز.</li><li>مفتاح المزامنة لا يدخل ملفات JavaScript؛ يُحفظ عبر إضافة التخزين الآمن المعتمدة على Android Keystore.</li><li>خادم المزامنة لا يعمل حتى يتم إدخال عنوان Worker ومفتاحه الصحيحين.</li></ul></Sec>
    </div>;
}

// ---------- Drawer ----------
function Drawer({ d, sel, close, open, push }: any) {
    const col: Rec[] = ({ project: d.projects, request: d.requests, task: d.tasks, instruction: d.instructions, video: d.videos, account: d.accounts, file: d.files, event: d.events } as any)[sel.kind] || [];
    const r = col.find((x) => x.id === sel.id);
    if (!r) return null;
    const rel: [string, string, string[]][] = [];
    if (sel.kind === 'task') { rel.push(['المشروع', 'project', [r.project]]); rel.push(['الطلبات', 'request', r.requests || []]); rel.push(['يعتمد على', 'task', r.deps || []]); rel.push(['ملفات', 'file', r.files || []]); rel.push(['تعتمد عليها', 'task', d.tasks.filter((t: Rec) => (t.deps || []).includes(r.id)).map((t: Rec) => t.id)]); }
    if (sel.kind === 'request') { rel.push(['المشروع', 'project', [r.project]]); rel.push(['المهمة', 'task', r.task ? [r.task] : []]); }
    if (sel.kind === 'instruction') rel.push(['المشاريع', 'project', r.projects || []]);
    if (sel.kind === 'video' || sel.kind === 'account' || sel.kind === 'file') rel.push(['المشروع', 'project', [r.project]]);
    const skip = ['id', 'local', 'confirmed', 'full', 'requests', 'deps', 'files', 'projects', 'links'];
    const dateKeys = ['at', 'created', 'updated', 'completed', 'completedAt', 'startDate', 'published', 'lastActivity', 'due'];
    const hist = d.events.filter((e: Rec) => e.entity === r.id);
    return <div className="cc-drawer-bg" onClick={close}><aside className="cc-drawer" onClick={(e) => e.stopPropagation()} dir="rtl">
        <div className="cc-row"><b>{KIND_AR[sel.kind]}</b><button type="button" className="cc-btn ghost" onClick={close}>إغلاق ✕</button></div>
        {r.full && <p className="cc-full">{r.full}</p>}
        <dl>{Object.entries(r).filter(([k2]) => !skip.includes(k2)).map(([k2, v]) => <div key={k2}><dt>{LABELS[k2] || k2}</dt><dd>{v == null || v === '' ? 'غير معروف' : dateKeys.includes(k2) ? fmtDate(v as string) : k2 === 'rights' ? RIGHTS_AR[v as string] : k2 === 'stage' ? STAGE_AR[v as string] : k2 === 'project' ? pname(d, v as string) : typeof v === 'string' && v.startsWith('http') ? <a href={v} target="_blank" rel="noopener noreferrer">فتح الرابط</a> : String(v)}</dd></div>)}</dl>
        {rel.map(([l, kind, ids]) => ids.length > 0 && <div key={l}><h4>{l}</h4>{ids.map((id) => { const t = kind === 'project' ? pname(d, id) : kind === 'task' ? (d.tasks.find((x: Rec) => x.id === id)?.description || '') : kind === 'instruction' ? (d.instructions.find((x: Rec) => x.id === id)?.title || '') : kind === 'request' ? (d.requests.find((x: Rec) => x.id === id)?.description || '') : ''; return <button type="button" className="cc-chip" key={id} onClick={() => open(kind, id)}>{(t || 'تفاصيل').slice(0, 30)}</button>; })}</div>)}
        {sel.kind === 'task' && <div><h4>تغيير الحالة</h4><div className="cc-mv">{TASK_STATUSES.filter((s) => s !== r.status).map((s) => <button type="button" key={s} onClick={() => push({ t: 'status', at: new Date().toISOString(), kind: 'task', id: r.id, to: s })}>{s}</button>)}</div></div>}
        {sel.kind === 'video' && <div><h4>نقل المرحلة</h4><div className="cc-mv">{STAGES.filter((s) => s !== r.stage).map((s) => <button type="button" key={s} onClick={() => push({ t: 'video', at: new Date().toISOString(), id: r.id, to: s })}>{STAGE_AR[s]}</button>)}</div></div>}
        {hist.length > 0 && <div><h4>تاريخ هذا السجل</h4><ul className="cc-tl">{hist.map((e: Rec) => <li key={e.id}><span className="cc-ico">●</span><div><b>{e.desc}</b><small>{fmtDate(e.at)} · {e.type}{e.prev ? ` · من ${e.prev}` : ''}{e.next ? ` إلى ${e.next}` : ''}</small></div></li>)}</ul></div>}
    </aside></div>;
}
const LABELS: Record<string, string> = { decided: 'قرارك', missing: 'ناقص عندي', agentId: 'معرّف وكيل المهمة', description: 'الوصف', name: 'الاسم', category: 'الفئة', status: 'الحالة', priority: 'الأولوية', startDate: 'تاريخ البدء', nextAction: 'الخطوة التالية', notes: 'ملاحظات', at: 'التاريخ', type: 'النوع', owner: 'المالك', task: 'المهمة', completedAt: 'وقت الإكمال', source: 'المصدر', created: 'أُنشئت', updated: 'حُدّثت', due: 'الاستحقاق', completed: 'اكتملت', basis: 'أساس الحالة', title: 'العنوان', scope: 'النطاق', sourceKind: 'نوع المصدر', channel: 'القناة', stage: 'المرحلة', preview: 'رابط المعاينة', sources: 'المصادر', rights: 'الحقوق', published: 'تاريخ النشر', stageBasis: 'أساس المرحلة', platform: 'المنصة', handle: 'المعرّف', role: 'الدور', lastActivity: 'آخر نشاط', storage: 'مكان التخزين', request: 'الطلب', version: 'الإصدار', link: 'الرابط', project: 'المشروع', desc: 'الوصف', entity: 'السجل', prev: 'الحالة السابقة', next: 'الحالة الجديدة', lastActivityAt: 'آخر نشاط' };
