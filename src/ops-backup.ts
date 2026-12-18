// نسخ احتياطي واستيراد للتعديلات المحلية في مركز القيادة.
//
// ليه الملف ده منفصل: منطق التصدير والاستيراد لازم يكون قابل للاختبار من غير المتصفح
// ومن غير المستضيف. الملف ده دوال نقية فقط (مفيش React ولا fetch ولا تخزين)، وما بيستورد
// أي شيء وقت التشغيل — الأنواع فقط، فبيتشغّل مباشرة في Node.
//
// القاعدة الأساسية: الاستيراد ما بيمسحش شغل موجود من غير طلب صريح، وبيتحقق من كل تعديل
// قبل ما يقبله، وبيقول بالظبط إيه اللي دخل وإيه اللي اترفض وليه.
//
// حدود البصمة (مهم): البصمة هنا FNV-1a، ودورها **كشف التلف** — نص اتقطع أو اتغيّر بالغلط
// أثناء النسخ واللصق. هي **مش** توقيع رقمي ومش حماية من التلاعب المتعمد: أي حد يقدر يعدّل
// النسخة ويحسب بصمة جديدة ليها. الضمان ضد التلاعب محتاج توقيع بمفتاح (HMAC) بمفتاح سري،
// وده مش موجود في النسخة دي. عشان كده النسخة نفسها بتعلن نوع البصمة في حقل integrity.
import type { Op } from './engine';

export const OPS_EXPORT_FORMAT = 'acc-ops-export/1';
export const OPS_INTEGRITY = 'fnv1a-corruption-check-only';
export const OPS_EXPORT_MAX = 5000;
const TEXT_MAX = 2000;

// بصمة قصيرة (FNV-1a 64-bit) لكشف التلف فقط، مش للتحقق من المصدر.
export function fnv1a(text: string): string {
    let h1 = 0x811c9dc5, h2 = 0xcbf29ce4;
    for (let i = 0; i < text.length; i++) {
        const c = text.charCodeAt(i);
        h1 = (h1 ^ c) >>> 0; h1 = Math.imul(h1, 0x01000193) >>> 0;
        h2 = (h2 ^ c) >>> 0; h2 = Math.imul(h2, 0x85ebca6b) >>> 0;
    }
    return (h1.toString(16).padStart(8, '0') + h2.toString(16).padStart(8, '0')).slice(0, 16);
}

// ما بنقصّش نص بصمت: القصّ بيغيّر كلام المستخدم من غير ما يعرف. اللي أطول من الحد بيترفض
// وبيتقاله السبب.
const str = (v: unknown, max = TEXT_MAX): string => (typeof v === 'string' && v.length <= max ? v : '');
const tooLong = (v: unknown, max = TEXT_MAX): boolean => typeof v === 'string' && v.length > max;
const isoish = (v: unknown): string => {
    const s = str(v, 40);
    return s && !Number.isNaN(Date.parse(s)) ? s : '';
};

const FIELD_LIMITS: [string, number][] = [
    ['id', 60], ['description', TEXT_MAX], ['type', 60], ['project', 60],
    ['next', TEXT_MAX], ['kind', 12], ['to', 40],
];

export type OpCheck = { op: Op | null; error: string | null };

// تحقق نوعي: الناتج لازم يكون متوافق مع Op من engine.ts، فلو الأنواع اختلفت يوم ما
// الـtsc هيقف هنا بدل ما الخطأ يظهر وقت التشغيل.
type Assert<T extends true> = T;
type _CheckIsOp = Assert<OpCheck['op'] extends Op | null ? true : false>;

// ترتيب ثابت للحقول عشان البصمة تبقى واحدة مهما اختلف ترتيب المفاتيح في JSON المستورد.
export function validateOp(o: any): OpCheck {
    if (!o || typeof o !== 'object') return { op: null, error: 'التعديل مش كائن' };
    for (const [field, max] of FIELD_LIMITS) {
        if (tooLong(o[field], max)) {
            return { op: null, error: 'حقل ' + field + ' أطول من ' + max + ' حرف — اترفض بدل ما يتقص' };
        }
    }
    const t = str(o.t, 10);
    const at = isoish(o.at);
    if (!at) return { op: null, error: 'تاريخ التعديل (at) مش صالح أو أطول من 40 حرف' };
    if (t === 'req') {
        const id = str(o.id, 60), description = str(o.description), type = str(o.type, 60), project = str(o.project, 60);
        if (!id || !description) return { op: null, error: 'طلب بدون معرف أو وصف' };
        return { op: { t: 'req', id, at, description, type, project }, error: null };
    }
    if (t === 'task') {
        const id = str(o.id, 60), description = str(o.description), project = str(o.project, 60), next = str(o.next);
        const due = o.due == null || o.due === '' ? null : isoish(o.due);
        if (!id || !description) return { op: null, error: 'مهمة بدون معرف أو وصف' };
        if (o.due != null && o.due !== '' && !due) return { op: null, error: 'تاريخ الاستحقاق (due) مش صالح' };
        return { op: { t: 'task', id, at, description, project, next, due }, error: null };
    }
    if (t === 'status') {
        const kind = str(o.kind, 12), id = str(o.id, 60), to = str(o.to, 40);
        if (!['task', 'request', 'project'].includes(kind) || !id || !to) return { op: null, error: 'تغيير حالة غير مكتمل' };
        return { op: { t: 'status', at, kind: kind as any, id, to }, error: null };
    }
    if (t === 'video') {
        const id = str(o.id, 60), to = str(o.to, 40);
        if (!id || !to) return { op: null, error: 'تغيير مرحلة فيديو غير مكتمل' };
        return { op: { t: 'video', at, id, to }, error: null };
    }
    return { op: null, error: 'نوع تعديل غير معروف: ' + (t || '(فاضي)') };
}

export function canonicalOp(o: any): Op | null {
    return validateOp(o).op;
}

// مفتاح التكرار: نفس التعديل بنفس اللحظة = نفس المفتاح، فما يتكررش عند الدمج.
export function opKey(o: Op): string {
    if (o.t === 'status') return ['status', o.at, o.kind, o.id, o.to].join('|');
    if (o.t === 'video') return ['video', o.at, o.id, o.to].join('|');
    return [o.t, o.at, o.id].join('|');
}

export function exportOpsBundle(ops: Op[], nowIso = new Date().toISOString(), note = ''): string {
    const clean = (ops || []).map(canonicalOp).filter(Boolean) as Op[];
    const body = JSON.stringify(clean);
    return JSON.stringify({
        format: OPS_EXPORT_FORMAT,
        integrity: OPS_INTEGRITY,
        exportedAt: nowIso,
        note: str(note, 200),
        count: clean.length,
        hash: fnv1a(body),
        ops: clean,
    }, null, 1);
}

// مستوى الثقة في النسخة المستوردة، بيتقال للمستخدم بالعربي في describeImport.
export type Assurance = 'hash_verified' | 'hash_mismatch' | 'no_hash' | 'legacy_no_hash';

export type ImportResult = {
    ok: boolean;
    ops: Op[];
    errors: string[];
    warnings: string[];
    rejected: { index: number; reason: string }[];
    assurance: Assurance;
    meta: { format: string | null; integrity: string | null; exportedAt: string | null; declared: number | null; hashOk: boolean | null };
};

export function parseOpsBundle(text: string): ImportResult {
    const errors: string[] = [];
    const warnings: string[] = [];
    const rejected: { index: number; reason: string }[] = [];
    const meta = { format: null as string | null, integrity: null as string | null, exportedAt: null as string | null, declared: null as number | null, hashOk: null as boolean | null };
    const fail = (assurance: Assurance, msg: string): ImportResult => ({ ok: false, ops: [], errors: [msg], warnings, rejected, assurance, meta });
    const raw = String(text || '').trim();
    if (!raw) return fail('no_hash', 'مفيش نص. الصق النسخة اللي صدّرتها الأول.');
    let parsed: any;
    try { parsed = JSON.parse(raw); } catch (e: any) { return fail('no_hash', 'النص مش JSON صالح: ' + String(e && e.message || e)); }

    // بنقبل كمان النسخة القديمة البسيطة { localEdits: [...] } اللي كانت في الإعدادات،
    // بس ضماناتها أضعف: مفيهاش بصمة ولا عدد ولا تاريخ، فأي قطع في النص ممكن يعدّي.
    let list: any[] = [];
    let assurance: Assurance = 'no_hash';
    if (Array.isArray(parsed)) {
        list = parsed;
        warnings.push('النسخة دي قائمة تعديلات بس، مفيهاش بصمة — الضمان أضعف.');
    } else if (parsed && Array.isArray(parsed.ops)) {
        list = parsed.ops;
        meta.format = str(parsed.format, 40) || null;
        meta.integrity = str(parsed.integrity, 40) || null;
        meta.exportedAt = isoish(parsed.exportedAt) || null;
        assurance = 'no_hash';
    } else if (parsed && Array.isArray(parsed.localEdits)) {
        list = parsed.localEdits;
        assurance = 'legacy_no_hash';
        warnings.push('دي نسخة قديمة ({localEdits}) من غير بصمة ولا عدد ولا تاريخ إصدار: أضعف من النسخة الحالية، ومفيش طريقة تتأكد إنها كاملة.');
    } else {
        return fail('no_hash', 'النسخة مفيهاش قائمة تعديلات (ops أو localEdits).');
    }

    if (meta.format && meta.format !== OPS_EXPORT_FORMAT) warnings.push('صيغة النسخة مختلفة (' + meta.format + ') — هحاول أقراها على أي حال.');
    if (meta.integrity && meta.integrity !== OPS_INTEGRITY) warnings.push('نوع البصمة في النسخة مختلف (' + meta.integrity + ').');
    if (parsed && typeof parsed.count === 'number') meta.declared = parsed.count;
    if (parsed && typeof parsed.hash === 'string') {
        const cleanForHash = list.map(canonicalOp).filter(Boolean) as Op[];
        meta.hashOk = parsed.hash === fnv1a(JSON.stringify(cleanForHash));
        if (meta.hashOk) assurance = 'hash_verified';
        else {
            assurance = 'hash_mismatch';
            errors.push('البصمة مش مطابقة: النص اتقطع أو اتعدّل بعد التصدير. راجع قبل التطبيق.');
        }
    } else if (assurance !== 'legacy_no_hash') {
        warnings.push('النسخة مفيهاش بصمة، فمش ممكن نتأكد إن النص وصل كامل.');
    }
    if (list.length > OPS_EXPORT_MAX) {
        errors.push('النسخة فيها ' + list.length + ' تعديل، والحد الأقصى ' + OPS_EXPORT_MAX + '.');
        return { ok: false, ops: [], errors, warnings, rejected, assurance, meta };
    }

    const ops: Op[] = [];
    list.forEach((item, i) => {
        const c = validateOp(item);
        if (c.op) ops.push(c.op);
        else rejected.push({ index: i + 1, reason: c.error || 'سبب غير معروف' });
    });
    rejected.slice(0, 5).forEach((r) => errors.push('تعديل رقم ' + r.index + ' اترفض: ' + r.reason));
    if (rejected.length > 5) errors.push('واترفض كمان ' + (rejected.length - 5) + ' تعديل غير صالح.');
    if (meta.declared != null && meta.declared !== ops.length && rejected.length === 0) {
        errors.push('العدد في النسخة (' + meta.declared + ') مش زي اللي اتقرا (' + ops.length + ').');
    }
    return { ok: ops.length > 0 && meta.hashOk !== false, ops, errors, warnings, rejected, assurance, meta };
}

export type MergeResult = { ops: Op[]; added: number; duplicates: number; removed: number };

export function mergeOps(current: Op[], incoming: Op[], mode: 'merge' | 'replace' = 'merge'): MergeResult {
    const before = (current || []).map(canonicalOp).filter(Boolean) as Op[];
    const seen = new Set(before.map(opKey));
    if (mode === 'replace') {
        const next = (incoming || []).map(canonicalOp).filter(Boolean) as Op[];
        const uniq = new Set(next.map(opKey));
        return { ops: next, added: next.length, duplicates: next.length - uniq.size, removed: Math.max(0, before.length - 0) };
    }
    const out = before.slice();
    let added = 0, duplicates = 0;
    for (const raw of incoming || []) {
        const o = canonicalOp(raw);
        if (!o) continue;
        const k = opKey(o);
        if (seen.has(k)) { duplicates++; continue; }
        seen.add(k);
        out.push(o);
        added++;
    }
    return { ops: out, added, duplicates, removed: 0 };
}

const ASSURANCE_AR: Record<Assurance, string> = {
    hash_verified: 'البصمة مطابقة: النص وصل كامل، ومفيش دليل على تلف. (البصمة بتكشف التلف، مش تمنع التلاعب المتعمد.)',
    hash_mismatch: 'البصمة مش مطابقة: النص اتقطع أو اتعدّل بعد التصدير.',
    no_hash: 'النسخة مفيهاش بصمة، فمفيش تأكيد إن النص وصل كامل.',
    legacy_no_hash: 'نسخة قديمة من غير بصمة: ضماناتها أضعف من النسخة الحالية.',
};

// ملخص قصير بيتعرض للمستخدم بعد الاستيراد.
export function describeImport(r: ImportResult, m: MergeResult, mode: 'merge' | 'replace'): string {
    const parts: string[] = [];
    parts.push(mode === 'replace' ? 'تم استبدال التعديلات بالنسخة المستوردة.' : 'تم دمج النسخة المستوردة مع التعديلات الحالية.');
    parts.push('اتضاف ' + m.added + ' تعديل.');
    if (m.duplicates) parts.push('اتخطى ' + m.duplicates + ' تعديل مكرر (نفس التعديل بنفس اللحظة).');
    if (r.rejected.length) parts.push('اترفض ' + r.rejected.length + ' تعديل غير صالح.');
    if (r.meta.exportedAt) parts.push('تاريخ النسخة: ' + r.meta.exportedAt.slice(0, 16).replace('T', ' '));
    parts.push(ASSURANCE_AR[r.assurance]);
    return parts.join(' ');
}

export function assuranceText(a: Assurance): string {
    return ASSURANCE_AR[a];
}
