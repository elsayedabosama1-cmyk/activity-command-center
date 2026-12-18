// نسخ احتياطي واستيراد للتعديلات المحلية في مركز القيادة.
//
// ليه الملف ده منفصل: منطق التصدير والاستيراد لازم يكون قابل للاختبار من غير المتصفح
// ومن غير المستضيف. الملف ده دوال نقية فقط (مفيش React ولا fetch ولا تخزين)، وما بيستورد
// أي شيء وقت التشغيل — الأنواع فقط، فبيتشغّل مباشرة في Node.
//
// القاعدة الأساسية: الاستيراد ما بيمسحش شغل موجود من غير طلب صريح، وبيتحقق من كل تعديل
// قبل ما يقبله، وبيقول بالظبط إيه اللي دخل وإيه اللي اترفض وليه.
import type { Op } from './engine';

export const OPS_EXPORT_FORMAT = 'acc-ops-export/1';
export const OPS_EXPORT_MAX = 5000;
const TEXT_MAX = 2000;

// بصمة قصيرة (FNV-1a 64-bit) عشان المستخدم يتأكد إن النسخة اللي بيلصقها هي نفسها اللي صدّرها.
export function fnv1a(text: string): string {
    let h1 = 0x811c9dc5, h2 = 0xcbf29ce4;
    for (let i = 0; i < text.length; i++) {
        const c = text.charCodeAt(i);
        h1 = (h1 ^ c) >>> 0; h1 = Math.imul(h1, 0x01000193) >>> 0;
        h2 = (h2 ^ c) >>> 0; h2 = Math.imul(h2, 0x85ebca6b) >>> 0;
    }
    return (h1.toString(16).padStart(8, '0') + h2.toString(16).padStart(8, '0')).slice(0, 16);
}

const str = (v: unknown, max = TEXT_MAX): string => (typeof v === 'string' ? v.slice(0, max) : '');
const isoish = (v: unknown): string => {
    const s = str(v, 40);
    return s && !Number.isNaN(Date.parse(s)) ? s : '';
};

// ترتيب ثابت للحقول عشان البصمة تبقى واحدة مهما اختلف ترتيب المفاتيح في JSON المستورد.
export function canonicalOp(o: any): Op | null {
    if (!o || typeof o !== 'object') return null;
    const t = str(o.t, 10);
    const at = isoish(o.at);
    if (!at) return null;
    if (t === 'req') {
        const id = str(o.id, 60), description = str(o.description), type = str(o.type, 60), project = str(o.project, 60);
        if (!id || !description) return null;
        return { t: 'req', id, at, description, type, project };
    }
    if (t === 'task') {
        const id = str(o.id, 60), description = str(o.description), project = str(o.project, 60), next = str(o.next);
        const due = o.due == null || o.due === '' ? null : isoish(o.due);
        if (!id || !description) return null;
        if (o.due != null && o.due !== '' && !due) return null;
        return { t: 'task', id, at, description, project, next, due };
    }
    if (t === 'status') {
        const kind = str(o.kind, 12), id = str(o.id, 60), to = str(o.to, 40);
        if (!['task', 'request', 'project'].includes(kind) || !id || !to) return null;
        return { t: 'status', at, kind: kind as any, id, to };
    }
    if (t === 'video') {
        const id = str(o.id, 60), to = str(o.to, 40);
        if (!id || !to) return null;
        return { t: 'video', at, id, to };
    }
    return null;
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
        exportedAt: nowIso,
        note: str(note, 200),
        count: clean.length,
        hash: fnv1a(body),
        ops: clean,
    }, null, 1);
}

export type ImportResult = {
    ok: boolean;
    ops: Op[];
    errors: string[];
    meta: { format: string | null; exportedAt: string | null; declared: number | null; hashOk: boolean | null };
};

export function parseOpsBundle(text: string): ImportResult {
    const errors: string[] = [];
    const meta = { format: null as string | null, exportedAt: null as string | null, declared: null as number | null, hashOk: null as boolean | null };
    const raw = String(text || '').trim();
    if (!raw) return { ok: false, ops: [], errors: ['مفيش نص. الصق النسخة اللي صدّرتها الأول.'], meta };
    let parsed: any;
    try { parsed = JSON.parse(raw); } catch (e: any) { return { ok: false, ops: [], errors: ['النص مش JSON صالح: ' + String(e && e.message || e)], meta }; }

    // بنقبل كمان النسخة القديمة البسيطة { localEdits: [...] } اللي كانت في الإعدادات.
    let list: any[] = [];
    if (Array.isArray(parsed)) list = parsed;
    else if (parsed && Array.isArray(parsed.ops)) { list = parsed.ops; meta.format = str(parsed.format, 40) || null; meta.exportedAt = isoish(parsed.exportedAt) || null; }
    else if (parsed && Array.isArray(parsed.localEdits)) list = parsed.localEdits;
    else return { ok: false, ops: [], errors: ['النسخة مفيهاش قائمة تعديلات (ops أو localEdits).'], meta };

    if (meta.format && meta.format !== OPS_EXPORT_FORMAT) errors.push('صيغة النسخة مختلفة (' + meta.format + ') — هحاول أقراها على أي حال.');
    if (parsed && typeof parsed.count === 'number') meta.declared = parsed.count;
    if (parsed && typeof parsed.hash === 'string') {
        const cleanForHash = list.map(canonicalOp).filter(Boolean) as Op[];
        meta.hashOk = parsed.hash === fnv1a(JSON.stringify(cleanForHash));
        if (!meta.hashOk) errors.push('البصمة مش مطابقة: النص اتغير بعد التصدير أو ناقص. راجع قبل التطبيق.');
    }
    if (list.length > OPS_EXPORT_MAX) {
        errors.push('النسخة فيها ' + list.length + ' تعديل، والحد الأقصى ' + OPS_EXPORT_MAX + '.');
        return { ok: false, ops: [], errors, meta };
    }

    const ops: Op[] = [];
    let rejected = 0;
    list.forEach((item, i) => {
        const c = canonicalOp(item);
        if (c) ops.push(c);
        else { rejected++; if (rejected <= 5) errors.push('تعديل رقم ' + (i + 1) + ' غير صالح واترفض.'); }
    });
    if (rejected > 5) errors.push('واترفض كمان ' + (rejected - 5) + ' تعديل غير صالح.');
    if (meta.declared != null && meta.declared !== ops.length && rejected === 0) {
        errors.push('العدد في النسخة (' + meta.declared + ') مش زي اللي اتقرا (' + ops.length + ').');
    }
    return { ok: ops.length > 0 && meta.hashOk !== false, ops, errors, meta };
}

export type MergeResult = { ops: Op[]; added: number; duplicates: number; removed: number };

export function mergeOps(current: Op[], incoming: Op[], mode: 'merge' | 'replace' = 'merge'): MergeResult {
    const before = (current || []).map(canonicalOp).filter(Boolean) as Op[];
    const seen = new Set(before.map(opKey));
    if (mode === 'replace') {
        const next = (incoming || []).map(canonicalOp).filter(Boolean) as Op[];
        const uniq = new Set(next.map(opKey));
        return { ops: next, added: next.length, duplicates: 0, removed: Math.max(0, before.length - 0) };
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

// ملخص قصير بيتعرض للمستخدم بعد الاستيراد.
export function describeImport(r: ImportResult, m: MergeResult, mode: 'merge' | 'replace'): string {
    const parts: string[] = [];
    parts.push(mode === 'replace' ? 'تم استبدال التعديلات بالنسخة المستوردة.' : 'تم دمج النسخة المستوردة مع التعديلات الحالية.');
    parts.push('اتضاف ' + m.added + ' تعديل.');
    if (m.duplicates) parts.push('اتخطى ' + m.duplicates + ' تعديل مكرر.');
    if (r.meta.exportedAt) parts.push('تاريخ النسخة: ' + r.meta.exportedAt.slice(0, 16).replace('T', ' '));
    if (r.errors.length) parts.push('ملاحظات: ' + r.errors.length);
    return parts.join(' ');
}
