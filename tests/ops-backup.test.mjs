// اختبارات تصدير/استيراد تعديلات مركز القيادة.
// التشغيل: node --experimental-strip-types --test tests/ops-backup.test.mjs
import test from 'node:test';
import assert from 'node:assert/strict';
import {
    exportOpsBundle, parseOpsBundle, mergeOps, opKey, fnv1a, describeImport, OPS_EXPORT_FORMAT,
    OPS_INTEGRITY, validateOp,
} from '../src/ops-backup.ts';

const AT = '2026-12-18T10:00:00.000Z';
const OPS = [
    { t: 'req', id: 'R1', at: AT, description: 'طلب نشر خبر', type: 'نشر', project: 'P02' },
    { t: 'task', id: 'T1', at: AT, description: 'مراجعة السكريبت', project: 'P02', next: 'اعتماد', due: '2026-12-20T00:00:00.000Z' },
    { t: 'status', at: AT, kind: 'task', id: 'T1', to: 'قيد التنفيذ' },
    { t: 'video', at: AT, id: 'V1', to: 'Review' },
];

test('التصدير بيتقرأ تاني بنفس التعديلات', () => {
    const bundle = exportOpsBundle(OPS, AT);
    const parsed = JSON.parse(bundle);
    assert.equal(parsed.format, OPS_EXPORT_FORMAT);
    assert.equal(parsed.count, 4);
    const r = parseOpsBundle(bundle);
    assert.equal(r.ok, true, JSON.stringify(r.errors));
    assert.equal(r.ops.length, 4);
    assert.equal(r.meta.hashOk, true);
    assert.deepEqual(r.ops.map(opKey), OPS.map((o) => opKey(o)));
});

test('الاستيراد بيرفض نص مش JSON', () => {
    const r = parseOpsBundle('ده مش JSON');
    assert.equal(r.ok, false);
    assert.match(r.errors[0], /JSON/);
});

test('الاستيراد بيرفض نسخة اتغيرت بعد التصدير (البصمة)', () => {
    const bundle = JSON.parse(exportOpsBundle(OPS, AT));
    bundle.ops[0].description = 'وصف مختلف تمامًا';
    const r = parseOpsBundle(JSON.stringify(bundle));
    assert.equal(r.ok, false);
    assert.equal(r.meta.hashOk, false);
    assert.ok(r.errors.some((e) => /البصمة/.test(e)), JSON.stringify(r.errors));
});

test('التعديلات غير الصالحة بتترفض من غير ما تفشل النسخة كلها', () => {
    const bundle = JSON.parse(exportOpsBundle(OPS, AT));
    bundle.ops.push({ t: 'req', id: '', at: AT, description: 'بدون معرف', type: 'x', project: 'P02' });
    bundle.ops.push({ t: 'status', at: AT, kind: 'بريد', id: 'X', to: 'y' });
    delete bundle.hash;
    delete bundle.count;
    const r = parseOpsBundle(JSON.stringify(bundle));
    assert.equal(r.ops.length, 4);
    assert.ok(r.errors.length >= 2, JSON.stringify(r.errors));
});

test('الدمج بيضيف الجديد وبيتخطى المكرر', () => {
    const m = mergeOps(OPS, [OPS[0], { t: 'video', at: AT, id: 'V2', to: 'Idea' }], 'merge');
    assert.equal(m.added, 1);
    assert.equal(m.duplicates, 1);
    assert.equal(m.ops.length, 5);
});

test('الاستبدال بيحل محل التعديلات القديمة', () => {
    const m = mergeOps(OPS, [OPS[1]], 'replace');
    assert.equal(m.ops.length, 1);
    assert.equal(m.removed, 4);
});

test('النسخة القديمة {localEdits} لسه مقروءة', () => {
    const r = parseOpsBundle(JSON.stringify({ localEdits: OPS }));
    assert.equal(r.ok, true);
    assert.equal(r.ops.length, 4);
});

test('حد أقصى للتعديلات', () => {
    const many = Array.from({ length: 5001 }, (_, i) => ({ t: 'req', id: 'R' + i, at: AT, description: 'd', type: 't', project: 'p' }));
    const r = parseOpsBundle(JSON.stringify({ ops: many }));
    assert.equal(r.ok, false);
    assert.match(r.errors[0], /الحد الأقصى/);
});

test('البصمة مستقلة عن ترتيب مفاتيح JSON', () => {
    // نفس التعديل بمفاتيح بترتيب مختلف: التطبيع بيدّي نفس المفتاح ونفس البصمة.
    const a = { t: 'req', id: 'R1', at: AT, description: 'd', type: 'x', project: 'P' };
    const b = { project: 'P', type: 'x', description: 'd', at: AT, id: 'R1', t: 'req' };
    const pa = parseOpsBundle(JSON.stringify({ ops: [a] }));
    const pb = parseOpsBundle(JSON.stringify({ ops: [b] }));
    assert.equal(opKey(pa.ops[0]), opKey(pb.ops[0]));
    const ba = JSON.parse(exportOpsBundle([a], AT));
    const bb = JSON.parse(exportOpsBundle([b], AT));
    assert.equal(ba.hash, bb.hash);
});

test('ملخص الاستيراد مفهوم', () => {
    const bundle = exportOpsBundle(OPS, AT);
    const r = parseOpsBundle(bundle);
    const m = mergeOps([], r.ops, 'merge');
    const text = describeImport(r, m, 'merge');
    assert.match(text, /اتضاف 4/);
});

test('النسخة بتعلن إن البصمة لكشف التلف فقط', () => {
    const parsed = JSON.parse(exportOpsBundle(OPS, AT));
    assert.equal(parsed.integrity, OPS_INTEGRITY);
    assert.match(OPS_INTEGRITY, /corruption-check-only/);
});

test('البصمة المطابقة معناها hash_verified مش توقيع', () => {
    const r = parseOpsBundle(exportOpsBundle(OPS, AT));
    assert.equal(r.assurance, 'hash_verified');
    assert.match(describeImport(r, mergeOps([], r.ops), 'merge'), /مش تمنع التلاعب/);
});

test('البصمة الغلط معناها hash_mismatch ورفض', () => {
    const b = JSON.parse(exportOpsBundle(OPS, AT));
    b.hash = 'deadbeefdeadbeef';
    const r = parseOpsBundle(JSON.stringify(b));
    assert.equal(r.assurance, 'hash_mismatch');
    assert.equal(r.ok, false);
});

test('النسخة القديمة {localEdits} بتتحذر إن ضماناتها أضعف', () => {
    const r = parseOpsBundle(JSON.stringify({ localEdits: OPS }));
    assert.equal(r.ok, true);
    assert.equal(r.assurance, 'legacy_no_hash');
    assert.ok(r.warnings.some((w) => /أضعف/.test(w)), JSON.stringify(r.warnings));
    assert.match(describeImport(r, mergeOps([], r.ops), 'merge'), /أضعف/);
});

test('نسخة فيها ops من غير بصمة بتتحذر كمان', () => {
    const r = parseOpsBundle(JSON.stringify({ ops: OPS }));
    assert.equal(r.ok, true);
    assert.equal(r.assurance, 'no_hash');
    assert.ok(r.warnings.some((w) => /بصمة/.test(w)), JSON.stringify(r.warnings));
});

test('الحقل الطويل بيترفض وبيتقال السبب — مفيش قصّ صامت', () => {
    const long = { t: 'task', id: 'T9', at: AT, description: 'ط'.repeat(2001), project: 'P', next: '', due: null };
    const r = parseOpsBundle(JSON.stringify({ ops: [long] }));
    assert.equal(r.ops.length, 0);
    assert.equal(r.rejected.length, 1);
    assert.match(r.rejected[0].reason, /أطول من 2000/);
    assert.equal(validateOp(long).op, null);
});

test('الوصف عند الحد بالظبط بيعدّي زي ما هو', () => {
    const ok = { t: 'task', id: 'T9', at: AT, description: 'ط'.repeat(2000), project: 'P', next: '', due: null };
    const c = validateOp(ok);
    assert.ok(c.op);
    assert.equal(c.op.description.length, 2000);
});

test('نوع تعديل غير معروف بيترفض بسببه', () => {
    const c = validateOp({ t: 'wat', at: AT, id: 'X' });
    assert.equal(c.op, null);
    assert.match(c.error, /غير معروف/);
});

test('استيراد نفس النسخة مرتين ما بيكررش أي تعديل', () => {
    const bundle = exportOpsBundle(OPS, AT);
    const first = parseOpsBundle(bundle);
    const m1 = mergeOps([], first.ops, 'merge');
    assert.equal(m1.added, 4);
    assert.equal(m1.duplicates, 0);
    // نفس النص بالظبط، استيراد تاني على الناتج
    const second = parseOpsBundle(bundle);
    const m2 = mergeOps(m1.ops, second.ops, 'merge');
    assert.equal(m2.added, 0, 'مايتضافش أي تعديل تاني');
    assert.equal(m2.duplicates, 4, 'الأربعة كلهم مكررين');
    assert.equal(m2.ops.length, 4, 'العدد ما اتضاعفش');
    assert.equal(new Set(m2.ops.map(opKey)).size, 4);
});

test('الاستيراد مرتين بعد ترتيب مختلف للتعديلات برضه ما بيكررش', () => {
    const bundle = exportOpsBundle(OPS, AT);
    const shuffled = exportOpsBundle([OPS[3], OPS[1], OPS[0], OPS[2]], AT);
    const m = mergeOps(parseOpsBundle(bundle).ops, parseOpsBundle(shuffled).ops, 'merge');
    assert.equal(m.added, 0);
    assert.equal(m.duplicates, 4);
});
