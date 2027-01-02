// ============================================================================
// HelpSupportScreen — شاشة «المساعدة والدعم» الموحّدة لكل تطبيقات المستخدم.
// ----------------------------------------------------------------------------
// إزاي تنقلها لتطبيق تاني:
//   1. انسخ الملف زي ما هو لـ src/platform/help-support.tsx.
//   2. عدّل APP_ID و POLICY_PAGE (اسم صفحة التطبيق في مستودع policies).
//   3. نادي <HelpSupportScreen /> من شاشة الإعدادات أو من قائمة التطبيق.
//   4. التحديثات بتستخدم وحدة update-checker (نفس الملف) — مش محتاجة أي إعداد.
// كل بند هنا بيفتح حاجة حقيقية: بريد فعلي، أسئلة مكتوبة، صفحة سياسة منشورة.
// ============================================================================
import React, { useState } from 'react';
import { APP_VERSION, checkForUpdate, type CheckState } from './update-checker';

export const SUPPORT_EMAIL = 'elsayed.app.support@gmail.com';
export const POLICIES_BASE = 'https://elsayed-app-support.github.io/policies/';
export const APP_ID = 'activity-command-center';
export const POLICY_PAGE = POLICIES_BASE + APP_ID + '.html';

type Item = { id: string; title: string; icon: string };

const ITEMS: Item[] = [
    { id: 'contact', title: 'اتصل بنا', icon: '☎' },
    { id: 'faq', title: 'مركز خدمة العملاء', icon: '?' },
    { id: 'child', title: 'حماية الطفل', icon: '⛨' },
    { id: 'terms', title: 'الشروط والأحكام', icon: '§' },
    { id: 'privacy', title: 'سياسة الخصوصية', icon: '✓' },
    { id: 'update', title: 'البحث عن تحديثات', icon: '⟳' },
];

const FAQ: [string, string][] = [
    ['إزاي أعرف إن فيه تحديث؟', 'التطبيق بيفحص آخر إصدار على GitHub أول ما يتفتح، وبيظهر شريط «فيه تحديث جديد» مرة في اليوم بحد أقصى. تقدر تفحص في أي وقت من «البحث عن تحديثات» جوه الشاشة دي.'],
    ['بياناتي بتترفع فين؟', 'السجل المحلي (مشاريع/مهام/تعليمات) متخزن على جهازك، والتعديلات اللي بتعملها من الواجهة مش بتترفع لأي سيرفر إلا لو فعّلت المزامنة بنفسك.'],
    ['ليه التطبيق بيطلب الإنترنت؟', 'عشان يجيب الأخبار وأسعار الذهب وشبكة الرصد وبيانات المستودعات. مفيش أي صلاحية تانية مطلوبة.'],
    ['الأرقام اللي في الشاشات مصدرها إيه؟', 'كل شاشة بتكتب مصدر الرقم وتاريخه. الأرقام اللي جاية من سجل قديم موسومة بتاريخها، والأرقام الحية موسومة باسم مصدرها.'],
    ['إزاي أبلّغ عن مشكلة؟', 'من «اتصل بنا» فوق — بيبعت بريد فعلي على ' + SUPPORT_EMAIL + ' وفيه نسخة من بيانات النسخة عندك.'],
];

export function HelpSupportScreen({ upd, runCheck }: { upd?: CheckState; runCheck?: () => void }) {
    const [open, setOpen] = useState<string | null>(null);
    const [state, setState] = useState<CheckState | null>(upd || null);
    const [busy, setBusy] = useState(false);

    const doCheck = async () => {
        setBusy(true);
        try { setState(await checkForUpdate()); if (runCheck) runCheck(); } finally { setBusy(false); }
    };
    const current = state || upd || { info: null, lastCheckedAt: null, error: false };

    const body = (id: string) => {
        if (id === 'contact') return <div className="cc-help-body">
            <p>ابعت لنا على البريد ده، وهو بيوصل مباشرة لفريق الدعم:</p>
            <a className="cc-btn" href={`mailto:${SUPPORT_EMAIL}?subject=${encodeURIComponent('دعم — مركز القيادة الإعلامي ' + APP_VERSION.name)}`}>افتح البريد: {SUPPORT_EMAIL}</a>
            <p className="cc-note">لو البريد مش متاح على الجهاز، انسخ العنوان واستخدمه من أي بريد تاني.</p>
        </div>;
        if (id === 'faq') return <div className="cc-help-body">
            {FAQ.map(([q, a]) => <div key={q} className="cc-help-faq"><b>{q}</b><p>{a}</p></div>)}
        </div>;
        if (id === 'child') return <div className="cc-help-body">
            <p>التطبيق مش موجّه للأطفال، ومفيهوش محتوى مخصص لهم ولا إعلانات ولا مشتريات داخلية.</p>
            <p>مفيش أي جمع لبيانات شخصية من الأطفال: مفيش تسجيل حساب، مفيش رفع صور، ومفيش مشاركة موقع. كل ما بيتخزن هو سجل الشغل المحلي على جهاز المستخدم.</p>
            <p>لو وصلك محتوى غير مناسب من مصدر خارجي (أخبار/روابط)، أو عندك سؤال عن حماية الطفل، ابعت لنا فورًا على {SUPPORT_EMAIL} وهنراجع المصدر ونشيله.</p>
            <a className="cc-btn ghost" href={POLICY_PAGE + '#children'} target="_blank" rel="noreferrer noopener">بند الأطفال في سياسة الخصوصية ↗</a>
        </div>;
        if (id === 'terms') return <div className="cc-help-body">
            <p><b>الاستخدام:</b> التطبيق أداة عمل شخصية لإدارة المشروعات الإعلامية. مسموح استخدامه في حدود القانون، وممنوع استخدامه في نشر محتوى مخالف أو الإضرار بأي طرف.</p>
            <p><b>المحتوى والمصادر:</b> الأخبار والأسعار والإشارات جاية من مصادر خارجية وموسومة بمصدرها وتاريخها. التطبيق مش بيكفل دقة أي مصدر خارجي، وأي رقم بيتعرض للنقاش والمراجعة مش كضمانة.</p>
            <p><b>الملكية:</b> المحتوى والعلامات الخاصة بمشروعات المستخدم ملكه. الكود والتحديثات بتيجي من مستودعه الخاص على GitHub.</p>
            <p><b>التحديثات:</b> النسخ بتتنشر على GitHub، والتطبيق بيبلّغك بوجود نسخة أحدث ويسيبك تختار تنزّلها.</p>
            <p><b>المسؤولية:</b> التطبيق بيتقدّم «كما هو». القرارات المبنية على أرقامه مسؤولية المستخدم، وكل رقم معروض مع مصدره وتاريخه عشان تقدر تتحقق منه.</p>
            <p>لأي استفسار قانوني: {SUPPORT_EMAIL}</p>
        </div>;
        if (id === 'privacy') return <div className="cc-help-body">
            <p>سياسة الخصوصية الكاملة لهذا التطبيق منشورة هنا، وبتتحدث مع كل نسخة:</p>
            <a className="cc-btn" href={POLICY_PAGE} target="_blank" rel="noreferrer noopener">سياسة الخصوصية — مركز القيادة ↗</a>
            <p className="cc-note">السياسة بتغطي: الصلاحيات (الإنترنت فقط)، البيانات المحفوظة على الجهاز، وعدم وجود حسابات أو إعلانات أو تتبع.</p>
        </div>;
        if (id === 'update') return <div className="cc-help-body">
            <div className="cc-facts"><span>نسختك: {APP_VERSION.name} (كود {APP_VERSION.code})</span><span>آخر فحص: {current.lastCheckedAt ? new Date(current.lastCheckedAt).toLocaleString('ar-EG') : 'لسه مفيش فحص'}</span></div>
            {current.info
                ? (current.info.available
                    ? <p><b>فيه تحديث {current.info.latestName}</b> — <a href={current.info.apkUrl || current.info.releaseUrl} target="_blank" rel="noreferrer noopener">نزّل النسخة الجديدة ↗</a></p>
                    : <p className="cc-okbox">إنت على آخر نسخة ({APP_VERSION.name}).</p>)
                : <p className="cc-note">لسه محصلش فحص ناجح. اضغط الزر وهنحاول تاني من غير أي رسالة خطأ.</p>}
            <button type="button" className="cc-btn" onClick={doCheck} disabled={busy}>{busy ? 'بيبحث…' : 'البحث عن تحديثات'}</button>
        </div>;
        return null;
    };

    return <div className="cc-grid cc-help">
        <section className="cc-news-section">
            <div className="cc-news-heading"><div><span className="cc-section-kicker">HELP &amp; SUPPORT</span><h2>المساعدة والدعم</h2><p>كل بند هنا بيفتح حاجة حقيقية: بريد فعلي، أسئلة مكتوبة، صفحة سياسة منشورة، وفحص تحديث.</p></div></div>
            <div className="cc-help-list">
                {ITEMS.map((it) => <div key={it.id} className={'cc-help-item' + (open === it.id ? ' open' : '')}>
                    <button type="button" className="cc-help-row" onClick={() => setOpen(open === it.id ? null : it.id)} aria-expanded={open === it.id}>
                        <span className="cc-help-ico">{it.icon}</span><b>{it.title}</b><span className="cc-help-chev">{open === it.id ? '▴' : '‹'}</span>
                    </button>
                    {open === it.id && body(it.id)}
                </div>)}
            </div>
        </section>
    </div>;
}
