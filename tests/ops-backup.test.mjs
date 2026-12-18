// اختبارات تصدير/استيراد تعديلات مركز القيادة.
// التشغيل: node --experimental-strip-types --test tests/ops-backup.test.mjs
import test from 'node:test';
import assert from 'node:assert/strict';
import {
    exportOpsBundle, parseOpsBundle, mergeOps, opKey, fnv1a, describeImport, OPS_EXPORT_FORMAT,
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
