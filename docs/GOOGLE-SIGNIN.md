# الدخول بحساب Google — مركز القيادة

## الحالة

- **السيرفر (هذا الباتش):** `POST /auth/google` يتحقق من Google ID token بنفسه (توقيع + iss + aud + exp + بريد موثّق)، يطابق `nonce`، يقبل فقط بريد `OWNER_EMAIL`، ثم يصدر **جلسة خاصة بالوركر** (٩٠ يومًا، مخزّنة مُهشَّرة في D1). `SYNC_TOKEN` القديم يبقى مقبولًا أثناء الهجرة ثم يُشال.
- **الواجهة في المتصفح:** GIS عادي (`google.accounts.id`) ثم `POST /auth/google` بالتوكن و`nonce`، وتخزين الرمز وإرساله `Authorization: Bearer`.
- **الواجهة داخل تطبيق أندرويد (Capacitor):** **جوجل بترفض OAuth جوه WebView**. مطلوب بلجن أصلي يلفّ Credential Manager وياخد التوكن من النظام، وبعدها نفس الـPOST. البلجن يتكتب بعد `npx cap add android` (مجلد `android/` مش موجود في المستودع لحد دلوقتي).

## المتغيرات

| الاسم | النوع | القيمة |
|---|---|---|
| `GOOGLE_CLIENT_ID` | سر/متغير | `327407124260-39dv0k6esadl93966l962dhpj5472v6q` |
| `OWNER_EMAIL` | متغير | بريد المالك |
| `SYNC_TOKEN` | سر | يبقى لحد ما كل النسخ المثبتة تتحدّث |

## الخطوات

1. `wrangler d1 migrations apply activity-command-center --remote` (فيه `0003_google_auth.sql`).
2. `wrangler secret put GOOGLE_CLIENT_ID` و`wrangler secret put OWNER_EMAIL`.
3. الواجهة: زرار GIS + `POST /auth/google` + تخزين الرمز.
4. أندرويد: بلجن `GoogleAuthPlugin.kt` بـ`GetGoogleIdOption(serverClientId = WEB_CLIENT_ID, nonce)`.

## ملاحظة أمانة

التطبيق لسه مش منشور (`D1` في `wrangler.toml` قيمته `REPLACE-WITH-D1-DATABASE-ID`)، والباتش ده سيرفر-سايد مش متجرّب على حيّ.
