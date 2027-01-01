// Analytics, integrity, intelligence, search and CSV. Pure functions over the stored records.
import { DB } from './data';

export type Rec = Record<string, any>;
export type Data = {
    generatedAt: string; projects: Rec[]; requests: Rec[]; tasks: Rec[]; instructions: Rec[];
    videos: Rec[]; accounts: Rec[]; files: Rec[]; events: Rec[];
};
export const BASE = DB as unknown as Data;

// ---------- local edits (device only) ----------
export type Op =
    | { t: 'req'; id: string; at: string; description: string; type: string; project: string }
    | { t: 'task'; id: string; at: string; description: string; project: string; next: string; due: string | null }
    | { t: 'status'; at: string; kind: 'task' | 'request' | 'project'; id: string; to: string }
    | { t: 'video'; at: string; id: string; to: string };

export const TASK_STATUSES = ['مفتوح', 'قيد التنفيذ', 'بانتظار قرار', 'متعثر', 'مكتمل', 'ملغي', 'غير مؤكد'];
export const REQ_STATUSES = ['مسجّل', 'قيد التنفيذ', 'منفّذ', 'ملغي'];
export const STAGES = ['Idea', 'Script', 'Building', 'Review', 'Approved', 'Published'];
export const STAGE_AR: Record<string, string> = { Idea: 'فكرة', Script: 'سكريبت', Building: 'قيد البناء', Review: 'مراجعة', Approved: 'معتمد', Published: 'منشور' };
export const RIGHTS_AR: Record<string, string> = { verified: 'موثّق', pending: 'قيد التحقق', restricted: 'مقيّد', unknown: 'غير معروف' };

export function applyOps(ops: Op[]): Data {
    const d: Data = JSON.parse(JSON.stringify(BASE));
    let n = 0;
    const ev = (at: string, type: string, desc: string, project: string | null, entity: string | null, prev: string | null, next: string | null) =>
        d.events.push({ id: 'L' + String(++n).padStart(4, '0'), at, type, desc, project, entity, prev, next, source: 'تعديل محلي على هذا الجهاز', link: null, local: true });
    for (const o of ops) {
        if (o.t === 'req') {
            d.requests.push({ id: o.id, at: o.at, description: o.description, type: o.type, project: o.project, status: 'مسجّل', priority: 'متوسطة', owner: 'المستخدم', notes: '', task: null, files: [], links: [], completedAt: null, source: 'تعديل محلي', local: true });
            ev(o.at, 'طلب جديد', o.description, o.project, o.id, null, 'مسجّل');
        } else if (o.t === 'task') {
            d.tasks.push({ id: o.id, description: o.description, project: o.project, status: 'مفتوح', priority: 'متوسطة', nextAction: o.next, due: o.due, created: o.at, updated: o.at, deps: [], requests: [], files: [], completed: null, basis: 'أنشأتها أنت من هذه الواجهة', confirmed: true, local: true });
            ev(o.at, 'مهمة بدأت', o.description, o.project, o.id, null, 'مفتوح');
        } else if (o.t === 'status') {
            const col = o.kind === 'task' ? d.tasks : o.kind === 'request' ? d.requests : d.projects;
            const r = col.find((x) => x.id === o.id);
            if (!r) continue;
            const prev = r.status; r.status = o.to; if (r.updated) r.updated = o.at;
            if (o.kind === 'task') { r.confirmed = true; if (o.to === 'مكتمل') r.completed = o.at; }
            if (o.kind === 'request' && o.to === 'منفّذ') r.completedAt = o.at;
            ev(o.at, 'تغيير حالة', r.description || r.name, r.project || r.id, o.id, prev, o.to);
        } else if (o.t === 'video') {
            const v = d.videos.find((x) => x.id === o.id);
            if (!v) continue;
            const prev = v.stage; v.stage = o.to; if (o.to === 'Published' && !v.published) v.published = o.at;
            ev(o.at, 'تغيير حالة', v.title, v.project, o.id, STAGE_AR[prev], STAGE_AR[o.to]);
        }
    }
    d.events.sort((a, b) => b.at.localeCompare(a.at));
    return d;
}

// ---------- helpers ----------
export const norm = (s: string) => (s || '').toString()
    .replace(/[\u064B-\u065F\u0670\u0640]/g, '')
    .replace(/[أإآٱ]/g, 'ا').replace(/ى/g, 'ي').replace(/ة/g, 'ه').replace(/ؤ/g, 'و').replace(/ئ/g, 'ي')
    .replace(/[٠-٩]/g, (c) => String('٠١٢٣٤٥٦٧٨٩'.indexOf(c)))
    .toLowerCase();
export const pname = (d: Data, id: string | null) => (id && d.projects.find((p) => p.id === id)?.name) || 'بدون مشروع';
export const fmtDate = (iso: string | null | undefined) => {
    if (!iso) return 'غير معروف';
    return new Date(iso).toLocaleString('ar-EG', { timeZone: 'Africa/Cairo', day: 'numeric', month: 'short', hour: 'numeric', minute: '2-digit' });
};
export const fmtDay = (iso: string | null | undefined) => iso ? new Date(iso).toLocaleDateString('ar-EG', { timeZone: 'Africa/Cairo', day: 'numeric', month: 'long', year: 'numeric' }) : 'غير معروف';
export const cairoDay = (iso: string | Date) => new Date(iso).toLocaleDateString('en-CA', { timeZone: 'Africa/Cairo' });
export const OPEN = ['مفتوح', 'قيد التنفيذ'];
export const isDone = (t: Rec) => t.status === 'مكتمل';
export const isOverdue = (t: Rec, now: Date) => !!t.due && !['مكتمل', 'ملغي'].includes(t.status) && new Date(t.due).getTime() < now.getTime();

// ---------- KPIs ----------
export function kpis(d: Data, now: Date) {
    const today = cairoDay(now);
    return {
        activeProjects: d.projects.filter((p) => p.status === 'نشط').length,
        openTasks: d.tasks.filter((t) => OPEN.includes(t.status) || ['بانتظار قرار', 'متعثر'].includes(t.status)).length,
        overdue: d.tasks.filter((t) => isOverdue(t, now)).length,
        completed: d.tasks.filter(isDone).length,
        requestsToday: d.requests.filter((r) => cairoDay(r.at) === today).length,
        videosReview: d.videos.filter((v) => v.stage === 'Review').length,
        videosPublished: d.videos.filter((v) => v.stage === 'Published').length,
        pendingDecisions: d.tasks.filter((t) => t.status === 'بانتظار قرار').length,
        blocked: d.tasks.filter((t) => t.status === 'متعثر').length + d.projects.filter((p) => p.status === 'متعثر').length,
        unverified: d.tasks.filter((t) => t.status === 'غير مؤكد').length,
    };
}

export function projectStats(d: Data, p: Rec, now: Date) {
    const ts = d.tasks.filter((t) => t.project === p.id);
    const live = ts.filter((t) => t.status !== 'ملغي');
    const done = ts.filter(isDone).length;
    const pct = live.length ? Math.round((done / live.length) * 100) : 0;
    const last = d.events.filter((e) => e.project === p.id).map((e) => e.at).sort().pop() || null;
    return { total: ts.length, done, open: ts.filter((t) => !['مكتمل', 'ملغي'].includes(t.status)).length, overdue: ts.filter((t) => isOverdue(t, now)).length, pct, last };
}

// ---------- integrity ----------
export type Check = { name: string; ok: boolean; detail: string; records: string[] };
export function integrity(d: Data): Check[] {
    const out: Check[] = [];
    const cols: [string, Rec[]][] = [['المشاريع', d.projects], ['الطلبات', d.requests], ['المهام', d.tasks], ['التعليمات', d.instructions], ['الفيديوهات', d.videos], ['الحسابات', d.accounts], ['الملفات', d.files], ['الأحداث', d.events]];
    for (const [n, c] of cols) {
        const seen = new Set<string>(); const dup: string[] = [];
        c.forEach((r) => { if (seen.has(r.id)) dup.push(r.id); seen.add(r.id); });
        out.push({ name: `معرّفات فريدة: ${n}`, ok: dup.length === 0, detail: dup.length ? `مكرر: ${dup.join('، ')}` : `${c.length} سجل بلا تكرار`, records: dup });
    }
    const pids = new Set(d.projects.map((p) => p.id));
    const tids = new Set(d.tasks.map((t) => t.id)); const rids = new Set(d.requests.map((r) => r.id));
    const bad = (label: string, ids: string[]) => out.push({ name: label, ok: ids.length === 0, detail: ids.length ? `${ids.length} مشكلة: ${ids.slice(0, 6).join('، ')}` : 'سليمة', records: ids });
    bad('مهام مرتبطة بمشروع غير موجود', d.tasks.filter((t) => !pids.has(t.project)).map((t) => t.id));
    bad('طلبات مرتبطة بمشروع غير موجود', d.requests.filter((r) => !pids.has(r.project)).map((r) => r.id));
    bad('طلبات تشير لمهمة غير موجودة', d.requests.filter((r) => r.task && !tids.has(r.task)).map((r) => r.id));
    bad('مهام تشير لطلب غير موجود', d.tasks.filter((t) => (t.requests || []).some((x: string) => !rids.has(x))).map((t) => t.id));
    bad('اعتماديات تشير لمهمة غير موجودة', d.tasks.filter((t) => (t.deps || []).some((x: string) => !tids.has(x))).map((t) => t.id));
    bad('أحداث مرتبطة بمشروع غير موجود', d.events.filter((e) => e.project && !pids.has(e.project)).map((e) => e.id));
    bad('حسابات/فيديوهات/ملفات بمشروع غير موجود', [...d.accounts, ...d.videos, ...d.files].filter((x) => !pids.has(x.project)).map((x) => x.id));
    bad('تواريخ غير صالحة', [...d.requests.map((r) => [r.id, r.at]), ...d.tasks.map((t) => [t.id, t.created]), ...d.events.map((e) => [e.id, e.at])].filter((x) => isNaN(new Date(x[1] as string).getTime())).map((x) => x[0] as string));
    return out;
}

// ---------- intelligence ----------
export type Insight = { id: string; group: string; sev: 'عالية' | 'متوسطة' | 'منخفضة' | 'معلومة'; kind: 'حقيقة' | 'تحليل'; title: string; why: string; records: { kind: string; id: string }[]; dataAt: string; stale: boolean };
// بيانات السجل ثابتة بتاريخ بناء الملف؛ أي حكم على «نشاط» بعد 24 ساعة يبقى وصفًا للسجل مش للواقع.
export const DATA_MAX_AGE_H = 24;

const tokens = (s: string) => new Set(norm(s).replace(/[^\p{L}\p{N}\s]/gu, ' ').split(/\s+/).filter((w) => w.length > 2));
const jacc = (a: Set<string>, b: Set<string>) => { let i = 0; a.forEach((x) => { if (b.has(x)) i++; }); const u = a.size + b.size - i; return u ? i / u : 0; };

const TOPICS: [string, RegExp][] = [
    ['المصدر على البوست', /مصدر|نقلا/], ['الروابط في البوست', /رابط/], ['النشر التلقائي', /تلقائي|تفويض|انشر/], ['الريلز', /ريل/], ['التعليق الصوتي', /تعليق صوتي/], ['الهاشتاج', /هاشتاج/], ['المدفوع', /مدفوع|مجاني/],
];
const NEG = /ممنوع|مفيش|من غير|بلا |بدون|اتلغ|لا /; const POS = /لازم|يذكر|يتكتب|بينزل|مسموح/;

export function intelligence(d: Data, now: Date): Insight[] {
    const out: Insight[] = []; let n = 0;
    const dataAt = d.generatedAt || '';
    const dataMs = dataAt ? Date.parse(dataAt) : NaN;
    const ageH = isFinite(dataMs) ? (now.getTime() - dataMs) / 3600000 : Infinity;
    const stale = !(ageH <= DATA_MAX_AGE_H);
    const add = (group: string, sev: Insight['sev'], kind: Insight['kind'], title: string, why: string, records: Insight['records']) => out.push({ id: 'N' + String(++n).padStart(3, '0'), group, sev, kind, title, why, records, dataAt, stale });
    const T = (t: Rec) => ({ kind: 'task', id: t.id });
    const day = 86400000;

    // A. activity
    const running = d.tasks.filter((t) => t.status === 'قيد التنفيذ');
    add('نشاط', 'معلومة', 'حقيقة', `${running.length} مهمة قيد التنفيذ الآن`, 'مأخوذة من حقل الحالة المسجل في المهام. الحالة نفسها مستنتجة من آخر تقرير للوكيل، وليست تأكيدا منك.', running.map(T));
    const waiting = d.tasks.filter((t) => t.status === 'بانتظار قرار');
    if (waiting.length) add('نشاط', 'عالية', 'حقيقة', `${waiting.length} مهام بانتظار قرارك`, 'مسجلة بحالة «بانتظار قرار»، وفي كل منها سبب الانتظار في حقل الخطوة التالية.', waiting.map(T));
    const unv = d.tasks.filter((t) => t.status === 'غير مؤكد');
    if (unv.length) add('نشاط', 'متوسطة', 'حقيقة', `${unv.length} مهام حالتها غير مؤكدة`, 'المحادثة لا تدل على إنجاز ولا على توقف. قل لي أيها انتهى وسأحدثها.', unv.map(T));
    d.projects.filter((p) => p.status === 'نشط').forEach((p) => {
        const last = d.events.filter((e) => e.project === p.id).map((e) => e.at).sort().pop();
        if (!last) add('نشاط', 'معلومة', 'حقيقة', stale ? `«${p.name}» — مفيش أي حدث في السجل لحد ${fmtDate(dataAt)}` : `«${p.name}» بلا أي حدث مسجل`, stale ? 'السجل مبني على بيانات ثابتة؛ مفيش حدث مسجل فيه، وده مش دليل على عدم النشاط.' : 'مشروع نشط ولا يوجد له أي حدث في السجل.', [{ kind: 'project', id: p.id }]);
        else if ((now.getTime() - new Date(last).getTime()) > 3 * day) {
            if (stale) add('نشاط', 'معلومة', 'حقيقة', `«${p.name}» — آخر حدث في السجل ${fmtDate(last)}`, 'الحكم على النشاط الحالي محتاج بيانات أحدث من 24 ساعة؛ الرقم هنا وصف للسجل فقط.', [{ kind: 'project', id: p.id }]);
            else add('نشاط', 'متوسطة', 'تحليل', `«${p.name}» بلا نشاط منذ أكثر من 3 أيام`, `آخر حدث مسجل: ${fmtDate(last)}. الحد 3 أيام قاعدة اخترتها أنا.`, [{ kind: 'project', id: p.id }]);
        }
    });
    const activity: Record<string, number> = {}; d.events.forEach((e) => { if (e.project) activity[e.project] = (activity[e.project] || 0) + 1; });
    const top = Object.entries(activity).sort((a, b) => b[1] - a[1]).slice(0, 3);
    if (top.length) add('نشاط', 'معلومة', 'حقيقة', 'أكثر المشاريع نشاطا', top.map(([id, c]) => `${pname(d, id)}: ${c} حدث`).join('، '), top.map(([id]) => ({ kind: 'project', id })));

    // B. relationships
    const linked = d.tasks.filter((t) => (t.requests || []).length > 0).length;
    add('علاقات', 'معلومة', 'حقيقة', `${linked} من ${d.tasks.length} مهمة مربوطة بطلب`, 'الربط مسجل فقط حيث الصلة صريحة (نفس الموضوع واليوم). الباقي غير مربوط، وليس مجهولا بالضرورة.', d.tasks.filter((t) => (t.requests || []).length).map(T));
    d.projects.forEach((p) => {
        const ins = d.instructions.filter((i) => (i.projects || []).includes(p.id) && i.status === 'سارية');
        if (ins.length) add('علاقات', 'معلومة', 'حقيقة', `${ins.length} تعليمة سارية تخص «${p.name}»`, 'من ربط التعليمات بالمشاريع في لوحة التعليمات.', ins.slice(0, 8).map((i) => ({ kind: 'instruction', id: i.id })));
    });
    d.tasks.filter((t) => (t.deps || []).length).forEach((t) => add('علاقات', 'معلومة', 'حقيقة', `«${t.description}» تعتمد على مهمة أخرى`, `الاعتمادية: ${t.deps.join('، ')}.`, [T(t), ...t.deps.map((x: string) => ({ kind: 'task', id: x }))]));

    // C. contradictions
    const act = d.instructions.filter((i) => i.status === 'سارية');
    for (const [topic, re] of TOPICS) {
        const rel = act.filter((i) => re.test(i.full));
        const neg = rel.filter((i) => NEG.test(i.full.slice(0, 90)) && !POS.test(i.full.slice(0, 40)));
        const pos = rel.filter((i) => POS.test(i.full.slice(0, 60)) && !NEG.test(i.full.slice(0, 40)));
        if (neg.length && pos.length) add('تناقض', 'عالية', 'تحليل', `احتمال تعارض في موضوع «${topic}»`, 'تعليمة سارية تمنع وأخرى سارية تفرض، وفق كلمات مفتاحية. قد يكون أحدهما ملغى بالفعل: راجعهما قبل الاعتماد.', [...neg.slice(0, 3), ...pos.slice(0, 3)].map((i) => ({ kind: 'instruction', id: i.id })));
    }
    const ti = act.map((i) => ({ i, t: tokens(i.full) }));
    const dupPairs: string[][] = [];
    for (let a = 0; a < ti.length; a++) for (let b = a + 1; b < ti.length; b++) if (jacc(ti[a].t, ti[b].t) > 0.6) dupPairs.push([ti[a].i.id, ti[b].i.id]);
    dupPairs.slice(0, 10).forEach((p) => add('تناقض', 'متوسطة', 'تحليل', `تعليمتان متشابهتان جدا: ${p.join(' و ')}`, 'تشابه كلمات أعلى من 60%. قد تكون مكررة.', p.map((id) => ({ kind: 'instruction', id }))));
    const tt = d.tasks.map((t) => ({ t, k: tokens(t.description) }));
    for (let a = 0; a < tt.length; a++) for (let b = a + 1; b < tt.length; b++) if (tt[a].t.project === tt[b].t.project && jacc(tt[a].k, tt[b].k) > 0.6) add('تناقض', 'منخفضة', 'تحليل', `مهمتان متشابهتان: ${tt[a].t.id} و ${tt[b].t.id}`, 'تشابه كلمات أعلى من 60% في نفس المشروع.', [T(tt[a].t), T(tt[b].t)]);
    d.tasks.filter((t) => { const p = d.projects.find((x) => x.id === t.project); return p && ['مغلق', 'متوقف'].includes(p.status) && ['مفتوح', 'قيد التنفيذ'].includes(t.status); }).forEach((t) => add('تناقض', 'متوسطة', 'حقيقة', `مهمة مفتوحة داخل مشروع «${pname(d, t.project)}» وهو ${d.projects.find((p) => p.id === t.project)?.status}`, 'حالة المهمة لا تتفق مع حالة المشروع.', [T(t), { kind: 'project', id: t.project }]));
    d.tasks.filter((t) => t.status === 'مكتمل' && t.nextAction).forEach((t) => add('تناقض', 'منخفضة', 'حقيقة', `مهمة مكتملة ما زال لها خطوة تالية: ${t.id}`, `الخطوة المسجلة: ${t.nextAction}`, [T(t)]));
    d.requests.filter((r) => r.status === 'منفّذ' && !r.completedAt).forEach((r) => add('تناقض', 'منخفضة', 'حقيقة', `طلب منفّذ بلا تاريخ إكمال: ${r.id}`, 'الحالة منفّذ لكن لا يوجد وقت إكمال مسجل.', [{ kind: 'request', id: r.id }]));
    d.videos.filter((v) => v.stage === 'Published' && !v.preview).forEach((v) => add('تناقض', 'منخفضة', 'حقيقة', `فيديو منشور بلا رابط معاينة: ${v.id}`, 'يستحسن تسجيل رابط المنشور.', [{ kind: 'video', id: v.id }]));
    const noProj = d.instructions.filter((i) => !(i.projects || []).length && i.scope !== 'عام');
    if (noProj.length) add('تناقض', 'منخفضة', 'حقيقة', `${noProj.length} تعليمات بلا مشروع`, 'ليست عامة وليس لها مشروع.', noProj.map((i) => ({ kind: 'instruction', id: i.id })));

    // D. opportunities
    const byProj: Record<string, Rec[]> = {};
    unv.forEach((t) => { (byProj[t.project] = byProj[t.project] || []).push(t); });
    Object.entries(byProj).filter(([, v]) => v.length >= 2).forEach(([pid, v]) => add('فرص', 'منخفضة', 'تحليل', `يمكن حسم ${v.length} مهام غير مؤكدة في «${pname(d, pid)}» بسؤال واحد`, 'كلها في نفس المشروع وحالتها غير معروفة. جواب واحد منك يغلقها.', v.map(T)));
    d.tasks.filter((t) => ['مفتوح', 'قيد التنفيذ'].includes(t.status) && !t.nextAction).forEach((t) => add('فرص', 'منخفضة', 'حقيقة', `مهمة مفتوحة بلا خطوة تالية: ${t.id}`, `«${t.description}» بلا حقل خطوة تالية.`, [T(t)]));
    d.projects.filter((p) => p.status === 'نشط' && !p.nextAction).forEach((p) => add('فرص', 'منخفضة', 'حقيقة', `مشروع نشط بلا خطوة تالية: ${p.name}`, 'حقل الخطوة التالية فارغ.', [{ kind: 'project', id: p.id }]));
    const fileUse: Record<string, string[]> = {}; d.files.forEach((f) => { (fileUse[f.id] = fileUse[f.id] || []).push(f.project); });
    const shared = d.accounts.filter((a) => d.accounts.filter((b) => b.platform === a.platform && b.project === a.project).length > 1);
    if (shared.length) add('فرص', 'منخفضة', 'تحليل', 'حسابات من نفس المنصة في نفس المشروع', 'قد تشارك المحتوى أو الجدولة.', shared.map((a) => ({ kind: 'account', id: a.id })));

    // E. risks
    d.tasks.filter((t) => isOverdue(t, now)).forEach((t) => add('مخاطر', 'عالية', 'حقيقة', `مهمة متأخرة: ${t.description}`, `تاريخ الاستحقاق ${fmtDay(t.due)}.`, [T(t)]));
    if (!d.tasks.some((t) => t.due)) add('مخاطر', 'معلومة', 'حقيقة', 'لا توجد تواريخ استحقاق مسجلة', 'لذلك مؤشر المتأخرات صفر. هذا لا يعني عدم وجود تأخير.', []);
    const blockedP = d.projects.filter((p) => p.status === 'متعثر' || d.tasks.some((t) => t.project === p.id && t.status === 'متعثر'));
    blockedP.forEach((p) => add('مخاطر', 'عالية', 'حقيقة', `مشروع فيه مهام متعثرة: ${p.name}`, d.tasks.filter((t) => t.project === p.id && t.status === 'متعثر').map((t) => `${t.description} (${t.nextAction})`).join('؛ '), [{ kind: 'project', id: p.id }, ...d.tasks.filter((t) => t.project === p.id && t.status === 'متعثر').map(T)]));
    d.videos.filter((v) => v.rights !== 'verified' && ['Approved', 'Published'].includes(v.stage)).forEach((v) => add('مخاطر', 'عالية', 'حقيقة', `حقوق غير موثقة لفيديو ${STAGE_AR[v.stage]}: ${v.title}`, `حالة الحقوق: ${RIGHTS_AR[v.rights]}. لا يُعامل كمُخلّى حقوقيا.`, [{ kind: 'video', id: v.id }]));
    d.videos.filter((v) => !v.sources && v.stage !== 'Idea').forEach((v) => add('مخاطر', 'متوسطة', 'حقيقة', `مصادر فيديو غير مسجلة: ${v.title}`, 'حقل المصادر فارغ.', [{ kind: 'video', id: v.id }]));
    d.tasks.filter((t) => (t.deps || []).some((x: string) => { const y = d.tasks.find((z) => z.id === x); return y && y.status !== 'مكتمل'; }) && t.status === 'مكتمل').forEach((t) => add('مخاطر', 'متوسطة', 'حقيقة', `مهمة مكتملة تعتمد على مهمة غير مكتملة: ${t.id}`, 'اعتمادية غير محسومة.', [T(t)]));
    d.tasks.filter((t) => (t.deps || []).some((x: string) => { const y = d.tasks.find((z) => z.id === x); return y && y.status !== 'مكتمل'; }) && t.status !== 'مكتمل').forEach((t) => add('مخاطر', 'منخفضة', 'حقيقة', `اعتمادية لم تُحسم: ${t.description}`, `تنتظر ${t.deps.join('، ')}.`, [T(t), ...t.deps.map((x: string) => ({ kind: 'task', id: x }))]));
    integrity(d).filter((c) => !c.ok).forEach((c) => add('مخاطر', 'عالية', 'حقيقة', `فحص سلامة فشل: ${c.name}`, c.detail, []));
    const anyPub = d.projects.filter((p) => ['مغلق'].includes(p.status));
    anyPub.forEach((p) => add('مخاطر', 'معلومة', 'حقيقة', `«${p.name}» مغلق: ممنوع أي شغل عليه`, p.notes, [{ kind: 'project', id: p.id }]));
    return out;
}

// ---------- audit ----------
export function audit(d: Data, now: Date) {
    const today = cairoDay(now);
    const ev = new Set(d.events.map((e) => e.entity).filter(Boolean));
    const notLogged = [...d.tasks.filter((t) => !d.events.some((e) => e.entity === t.id)), ...d.requests.filter((r) => !ev.has(r.id))].map((x) => x.id);
    const incomplete = d.tasks.filter((t) => !t.description || !t.project).map((t) => t.id);
    const noNext = d.tasks.filter((t) => ['مفتوح', 'قيد التنفيذ'].includes(t.status) && !t.nextAction).map((t) => t.id);
    const staleP = d.projects.filter((p) => p.status === 'نشط' && (!projectStats(d, p, now).last || now.getTime() - new Date(projectStats(d, p, now).last!).getTime() > 3 * 86400000)).map((p) => p.id);
    const blockers = d.tasks.filter((t) => t.status === 'متعثر').map((t) => t.id);
    const missingRel = d.tasks.filter((t) => !(t.requests || []).length).length;
    const ic = integrity(d);
    return {
        today, totalEvents: d.events.length, eventsToday: d.events.filter((e) => cairoDay(e.at) === today).length,
        newRequests: d.requests.filter((r) => cairoDay(r.at) === today).length, completedToday: d.tasks.filter((t) => t.completed && cairoDay(t.completed) === today).length,
        pending: d.tasks.filter((t) => !['مكتمل', 'ملغي'].includes(t.status)).length,
        notLogged, incomplete, noNext, staleP, blockers, missingRel, integrityFails: ic.filter((c) => !c.ok), integrityTotal: ic.length,
    };
}

// ---------- search ----------
export type Hit = { kind: string; id: string; title: string; sub: string };
export function search(d: Data, q: string): Record<string, Hit[]> {
    const nq = norm(q.trim()); if (!nq) return {};
    const ws = nq.split(/\s+/);
    const m = (s: string) => { const n = norm(s); return ws.every((w) => n.includes(w)); };
    const out: Record<string, Hit[]> = {};
    const put = (k: string, h: Hit) => { (out[k] = out[k] || []).push(h); };
    d.projects.forEach((p) => m(p.name + ' ' + p.description + ' ' + p.notes + ' ' + p.nextAction) && put('المشاريع', { kind: 'project', id: p.id, title: p.name, sub: p.status }));
    d.requests.forEach((r) => m(r.description + ' ' + r.type + ' ' + r.notes) && put('الطلبات', { kind: 'request', id: r.id, title: r.description, sub: `${r.id} · ${fmtDate(r.at)}` }));
    d.tasks.forEach((t) => m(t.description + ' ' + t.nextAction) && put('المهام', { kind: 'task', id: t.id, title: t.description, sub: `${t.id} · ${t.status}` }));
    d.instructions.forEach((i) => m(i.full + ' ' + i.category) && put('التعليمات', { kind: 'instruction', id: i.id, title: i.title, sub: `${i.id} · ${i.category}` }));
    d.videos.forEach((v) => m(v.title + ' ' + v.notes + ' ' + v.sources) && put('الفيديوهات', { kind: 'video', id: v.id, title: v.title, sub: STAGE_AR[v.stage] }));
    d.accounts.forEach((a) => m(a.platform + ' ' + a.handle + ' ' + a.notes + ' ' + a.role) && put('الحسابات', { kind: 'account', id: a.id, title: `${a.platform} · ${a.handle}`, sub: a.status }));
    d.files.forEach((f) => m(f.name + ' ' + f.description) && put('الملفات', { kind: 'file', id: f.id, title: f.name, sub: f.type }));
    d.events.forEach((e) => m(e.desc + ' ' + e.type) && put('سجل النشاط', { kind: 'event', id: e.id, title: e.desc, sub: `${e.type} · ${fmtDate(e.at)}` }));
    return out;
}

// ---------- CSV (copyable text; browser downloads are blocked in the viewer) ----------
export function toCSV(rows: Rec[], cols: [string, string][]) {
    const esc = (v: any) => { const s = v == null ? '' : String(v); return /[",\n]/.test(s) ? '"' + s.replace(/"/g, '""') + '"' : s; };
    return '\ufeff' + cols.map((c) => esc(c[1])).join(',') + '\n' + rows.map((r) => cols.map((c) => esc(r[c[0]])).join(',')).join('\n');
}
