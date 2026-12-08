import React, { useMemo, useRef, useState } from 'react';
import { Data, Rec, TASK_STATUSES, isOverdue, norm, pname } from './engine';

type N = { id: string; label: string; kind: string; rec?: string; status?: string; children: N[]; depth: number; overdue?: boolean };
const CLR: Record<string, string> = { 'مكتمل': '#37d6a0', 'قيد التنفيذ': '#22d3ee', 'مفتوح': '#22d3ee', 'بانتظار قرار': '#fbbf24', 'متعثر': '#fb7185', 'ملغي': '#64748b', 'غير مؤكد': '#a78bfa', 'نشط': '#37d6a0', 'متوقف': '#fbbf24', 'معلّق': '#fbbf24', 'مغلق': '#64748b', 'غير مفعّل': '#64748b' };
const KCLR: Record<string, string> = { root: '#e879f9', goal: '#a78bfa', project: '#22d3ee', task: '#94a3b8', file: '#64748b' };

export function MindMap({ d, now, open }: { d: Data; now: Date; open: (k: string, id: string) => void }) {
    const [mode, setMode] = useState<'global' | 'project'>('global');
    const [pid, setPid] = useState(d.projects[0]?.id || '');
    const [fs, setFs] = useState('');
    const [q, setQ] = useState('');
    const [coll, setColl] = useState<Record<string, boolean>>({});
    const [off, setOff] = useState<Record<string, [number, number]>>({});
    const [view, setView] = useState({ x: 0, y: 0, k: 0.9 });
    const [hl, setHl] = useState(true);
    const drag = useRef<any>(null);

    const tree = useMemo(() => {
        const projs = mode === 'global' ? d.projects : d.projects.filter((p) => p.id === pid);
        const cats = [...new Set(projs.map((p) => p.category))];
        const mk = (p: Rec): N => ({
            id: 'p:' + p.id, label: p.name, kind: 'project', rec: p.id, status: p.status, depth: 2,
            children: [
                ...d.tasks.filter((t) => t.project === p.id && (!fs || t.status === fs)).map((t): N => ({ id: 't:' + t.id, label: t.description, kind: 'task', rec: t.id, status: t.status, depth: 3, children: [], overdue: isOverdue(t, now) })),
                ...d.files.filter((f) => f.project === p.id).map((f): N => ({ id: 'f:' + f.id, label: f.name, kind: 'file', rec: f.id, depth: 3, children: [] })),
            ],
        });
        const goals = cats.map((c): N => ({ id: 'g:' + c, label: c, kind: 'goal', depth: 1, children: projs.filter((p) => p.category === c).map(mk) }));
        return { id: 'root', label: mode === 'global' ? 'كل المشاريع (مجمّعة بالفئة)' : pname(d, pid), kind: 'root', depth: 0, children: goals } as N;
    }, [d, mode, pid, fs, now]);

    const isColl = (n: N) => (n.id in coll ? coll[n.id] : (mode === 'global' && n.kind === 'project'));
    const layout = useMemo(() => {
        const pos: Record<string, [number, number]> = {}; const nodes: N[] = []; let row = 0; const GAP = 34, DX = 250;
        const walk = (n: N): number => {
            nodes.push(n);
            const kids = isColl(n) ? [] : n.children;
            if (!kids.length) { const y = row++ * GAP; pos[n.id] = [-n.depth * DX, y]; return y; }
            const ys = kids.map(walk); const y = (ys[0] + ys[ys.length - 1]) / 2; pos[n.id] = [-n.depth * DX, y]; return y;
        };
        walk(tree);
        return { pos, nodes, h: row * GAP };
        // eslint-disable-next-line
    }, [tree, coll, mode]);

    const P = (id: string): [number, number] => { const b = layout.pos[id]; const o = off[id] || [0, 0]; return [b[0] + o[0], b[1] + o[1]]; };
    const match = (n: N) => q.trim() && norm(n.label).includes(norm(q.trim()));
    const edges: [N, N][] = []; layout.nodes.forEach((n) => { if (!isColl(n)) n.children.forEach((c) => layout.pos[c.id] && edges.push([n, c])); });
    const depEdges: [string, string][] = [];
    d.tasks.forEach((t) => (t.deps || []).forEach((x: string) => { if (layout.pos['t:' + t.id] && layout.pos['t:' + x]) depEdges.push(['t:' + t.id, 't:' + x]); }));
    const clr = (n: N) => (n.status && CLR[n.status]) || KCLR[n.kind];

    const onDown = (e: React.PointerEvent, id: string | null) => {
        (e.currentTarget as Element).setPointerCapture?.(e.pointerId);
        drag.current = { id, sx: e.clientX, sy: e.clientY, vx: view.x, vy: view.y, o: id ? (off[id] || [0, 0]) : [0, 0], moved: false };
        e.stopPropagation();
    };
    const onMove = (e: React.PointerEvent) => {
        const g = drag.current; if (!g) return; const dx = e.clientX - g.sx, dy = e.clientY - g.sy;
        if (Math.abs(dx) + Math.abs(dy) > 3) g.moved = true;
        if (g.id) setOff({ ...off, [g.id]: [g.o[0] + dx / view.k, g.o[1] + dy / view.k] });
        else setView({ ...view, x: g.vx + dx, y: g.vy + dy });
    };
    const onUp = () => { drag.current = null; };
    const zoom = (f: number) => setView({ ...view, k: Math.min(2.5, Math.max(0.25, view.k * f)) });
    const W = 1000, H = Math.max(420, Math.min(720, layout.h + 80));

    return <div className="cc-grid">
        <div className="cc-card cc-mm-tools">
            <div className="cc-tabs"><button type="button" className={mode === 'global' ? 'is-on' : ''} onClick={() => { setMode('global'); setOff({}); }}>عرض عام</button><button type="button" className={mode === 'project' ? 'is-on' : ''} onClick={() => { setMode('project'); setOff({}); setColl({}); }}>عرض مشروع</button></div>
            {mode === 'project' && <select value={pid} onChange={(e) => { setPid(e.target.value); setOff({}); }}>{d.projects.map((p) => <option key={p.id} value={p.id}>{p.name}</option>)}</select>}
            <select value={fs} onChange={(e) => setFs(e.target.value)}><option value="">كل حالات المهام</option>{TASK_STATUSES.map((s) => <option key={s}>{s}</option>)}</select>
            <input placeholder="بحث في العقد" value={q} onChange={(e) => setQ(e.target.value)} />
            <label className="cc-chk"><input type="checkbox" checked={hl} onChange={(e) => setHl(e.target.checked)} /> إبراز الاعتماديات</label>
            <button type="button" className="cc-btn ghost" onClick={() => zoom(1.2)}>＋</button><button type="button" className="cc-btn ghost" onClick={() => zoom(1 / 1.2)}>－</button><button type="button" className="cc-btn ghost" onClick={() => { setView({ x: 0, y: 0, k: 0.9 }); setOff({}); }}>إعادة ضبط</button>
        </div>
        <div className="cc-card cc-mm">
            <svg viewBox={`0 0 ${W} ${H}`} width="100%" height={H} onPointerDown={(e) => onDown(e, null)} onPointerMove={onMove} onPointerUp={onUp} onPointerCancel={onUp} onWheel={(e) => { zoom(e.deltaY < 0 ? 1.1 : 1 / 1.1); }} style={{ touchAction: 'none', cursor: 'grab' }} role="img" aria-label="خريطة ذهنية تفاعلية">
                <g transform={`translate(${W - 160 + view.x},${40 + view.y}) scale(${view.k})`}>
                    {edges.map(([a, b]) => { const [x1, y1] = P(a.id), [x2, y2] = P(b.id); const mx = (x1 + x2) / 2; return <path key={a.id + b.id} d={`M${x1 - 70},${y1} C${mx},${y1} ${mx},${y2} ${x2 + 70},${y2}`} fill="none" stroke="#334155" strokeWidth={1.2} />; })}
                    {hl && depEdges.map(([a, b]) => { const [x1, y1] = P(a), [x2, y2] = P(b); return <path key={a + b} d={`M${x1},${y1} Q${(x1 + x2) / 2 - 60},${(y1 + y2) / 2} ${x2},${y2}`} fill="none" stroke="#e879f9" strokeWidth={2} strokeDasharray="5 4" />; })}
                    {layout.nodes.map((n) => { const [x, y] = P(n.id); const c = clr(n); const m = match(n); const has = n.children.length > 0; const w = n.kind === 'task' || n.kind === 'file' ? 150 : 140;
                        return <g key={n.id} transform={`translate(${x},${y})`}>
                            <g onPointerDown={(e) => onDown(e, n.id)} onClick={() => { if (!drag.current?.moved && n.rec) open(n.kind === 'project' ? 'project' : n.kind, n.rec); }} style={{ cursor: 'pointer' }}>
                                <rect x={-w / 2} y={-14} width={w} height={28} rx={9} fill="#0D1422" stroke={n.overdue ? '#ff3b5c' : m ? '#fff' : c} strokeWidth={n.overdue || m ? 3 : 1.6} />
                                <text textAnchor="middle" y={4} fontSize={11} fill="#e2e8f0" direction="rtl">{n.label.length > 22 ? n.label.slice(0, 21) + '…' : n.label}</text>
                                <circle cx={w / 2 - 2} cy={-14} r={4} fill={c} />
                            </g>
                            {has && <g onClick={(e) => { e.stopPropagation(); setColl({ ...coll, [n.id]: !isColl(n) }); }} style={{ cursor: 'pointer' }}><circle cx={-w / 2 - 12} cy={0} r={9} fill="#0D1422" stroke="#475569" /><text x={-w / 2 - 12} y={4} textAnchor="middle" fontSize={12} fill="#e2e8f0">{isColl(n) ? '+' : '−'}</text></g>}
                        </g>; })}
                </g>
            </svg>
            <div className="cc-legend">{Object.entries(CLR).slice(0, 7).map(([s, c]) => <span key={s}><i style={{ background: c }} />{s}</span>)}<span><i style={{ background: 'transparent', border: '2px solid #ff3b5c' }} />متأخر</span><span><i style={{ background: '#e879f9' }} />اعتمادية</span></div>
            <p className="cc-note">الأهداف هنا تجميع بالفئة، وهو استنتاج مني وليس هدفا قلته. لا مهام فرعية مسجلة فلا فروع لها. الخريطة تُبنى من السجلات: {layout.nodes.length} عقدة ظاهرة. اسحب الخلفية للتحريك، واسحب عقدة لتغيير موضعها، والعجلة أو الأزرار للتكبير.</p>
        </div>
    </div>;
}
