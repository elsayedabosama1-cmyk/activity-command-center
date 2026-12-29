/**
 * التحقق من Google ID token على السيرفر — نسخة مستقلة بلا أي اعتماد على مشروع معيّن.
 * مأخوذة من worker/google/idtoken.ts في digital-memory (كود مُشغَّل على الإنتاج).
 *
 * القاعدة: التوكن هو الدليل الوحيد. التوقيع بمفاتيح جوجل المنشورة، ثم iss، ثم aud
 * (لازم يساوي الـ Web client ID)، ثم exp، ثم بريد موثّق. لا يُصدَّق أي شيء من العميل غيره.
 */

export interface GoogleIdentity {
  sub: string;
  email: string;
  name: string | null;
  /** الـnonce الذي وضعته الواجهة في التوكن — للمقارنة مع قيمة المحاولة */
  nonce: string | null;
}

export interface VerifyOptions {
  /** الـ Web client ID — هو الـ aud الذي يُقبل */
  clientId: string;
  jwksUrl?: string;
  clockSkewSeconds?: number;
}

export class GoogleAuthError extends Error {
  constructor(public code: string, message: string, public status = 401) {
    super(message);
  }
}

const VALID_ISSUERS = new Set(['accounts.google.com', 'https://accounts.google.com']);
const DEFAULT_JWKS = 'https://www.googleapis.com/oauth2/v3/certs';
const JWKS_TTL_MS = 60 * 60 * 1000;

let cache: { url: string; keys: Map<string, CryptoKey>; at: number } | null = null;

function b64urlToBytes(value: string): Uint8Array {
  const normalized = value.replace(/-/g, '+').replace(/_/g, '/');
  const padded = normalized.padEnd(normalized.length + ((4 - (normalized.length % 4)) % 4), '=');
  const raw = atob(padded);
  const bytes = new Uint8Array(raw.length);
  for (let i = 0; i < raw.length; i += 1) bytes[i] = raw.charCodeAt(i);
  return bytes;
}

function decodeJson<T>(value: string): T {
  try {
    return JSON.parse(new TextDecoder().decode(b64urlToBytes(value))) as T;
  } catch {
    throw new GoogleAuthError('google_token_invalid', 'رمز الدخول من Google غير صالح');
  }
}

async function loadKeys(url: string, force = false): Promise<Map<string, CryptoKey>> {
  if (!force && cache && cache.url === url && Date.now() - cache.at < JWKS_TTL_MS) return cache.keys;
  const response = await fetch(url);
  if (!response.ok) throw new GoogleAuthError('google_jwks_failed', 'تعذر جلب مفاتيح Google', 502);
  const body = (await response.json()) as { keys?: Array<Record<string, unknown>> };
  const keys = new Map<string, CryptoKey>();
  for (const jwk of body.keys ?? []) {
    if (jwk.kty !== 'RSA' || typeof jwk.kid !== 'string') continue;
    try {
      const key = await crypto.subtle.importKey(
        'jwk',
        jwk as unknown as JsonWebKey,
        { name: 'RSASSA-PKCS1-v1_5', hash: 'SHA-256' },
        false,
        ['verify'],
      );
      keys.set(jwk.kid, key);
    } catch {
      // مفتاح غير قابل للاستيراد — نتخطاه، غيره قد يتحقق
    }
  }
  if (keys.size === 0) throw new GoogleAuthError('google_jwks_empty', 'مفاتيح Google غير قابلة للاستخدام', 502);
  cache = { url, keys, at: Date.now() };
  return keys;
}

export async function verifyGoogleIdToken(idToken: string, opts: VerifyOptions): Promise<GoogleIdentity> {
  const skew = opts.clockSkewSeconds ?? 120;
  const parts = (idToken || '').split('.');
  if (parts.length !== 3) throw new GoogleAuthError('google_token_invalid', 'رمز الدخول من Google غير صالح');

  const [headerPart, payloadPart, signaturePart] = parts;
  const header = decodeJson<{ alg?: string; kid?: string }>(headerPart);
  if (header.alg !== 'RS256' || !header.kid) {
    throw new GoogleAuthError('google_token_invalid', 'خوارزمية توقيع Google غير مدعومة');
  }

  const url = opts.jwksUrl || DEFAULT_JWKS;
  let keys = await loadKeys(url);
  let key = keys.get(header.kid);
  if (!key) {
    keys = await loadKeys(url, true); // جوجل بتغيّر مفاتيحها
    key = keys.get(header.kid);
  }
  if (!key) throw new GoogleAuthError('google_token_invalid', 'مفتاح توقيع Google غير معروف');

  const signed = new TextEncoder().encode(`${headerPart}.${payloadPart}`);
  const valid = await crypto.subtle.verify(
    'RSASSA-PKCS1-v1_5',
    key,
    b64urlToBytes(signaturePart) as unknown as BufferSource,
    signed as unknown as BufferSource,
  );
  if (!valid) throw new GoogleAuthError('google_token_invalid', 'توقيع رمز الدخول غير صحيح');

  const claims = decodeJson<{
    iss?: string; aud?: string; exp?: number; iat?: number;
    sub?: string; email?: string; email_verified?: boolean | string; name?: string; nonce?: string;
  }>(payloadPart);

  if (!claims.iss || !VALID_ISSUERS.has(claims.iss)) {
    throw new GoogleAuthError('google_token_invalid', 'مصدر رمز الدخول غير معروف');
  }
  if (!opts.clientId || claims.aud !== opts.clientId) {
    throw new GoogleAuthError('google_token_audience', 'رمز الدخول ليس لهذا التطبيق');
  }
  const now = Math.floor(Date.now() / 1000);
  if (typeof claims.exp !== 'number' || claims.exp + skew < now) {
    throw new GoogleAuthError('google_token_expired', 'انتهت صلاحية رمز الدخول');
  }
  if (typeof claims.iat === 'number' && claims.iat - skew > now) {
    throw new GoogleAuthError('google_token_invalid', 'وقت إصدار رمز الدخول غير منطقي');
  }
  if (!claims.sub || !claims.email) throw new GoogleAuthError('google_token_invalid', 'رمز الدخول لا يحمل بريدًا');
  const verified = claims.email_verified === true || claims.email_verified === 'true';
  if (!verified) throw new GoogleAuthError('email_unverified', 'بريد حساب Google غير موثّق', 403);

  return { sub: claims.sub, email: claims.email, name: claims.name ?? null, nonce: claims.nonce ?? null };
}

/** قائمة الإيميلات المسموحة من متغير نصي مفصول بفواصل */
export function allowedEmails(csv: string | undefined): string[] {
  return (csv || '')
    .split(',')
    .map((s) => s.trim().toLowerCase())
    .filter(Boolean);
}

/** بوابة المالك الواحد: إيميل موثّق ولازم يكون في القائمة */
export function assertAllowedOwner(identity: GoogleIdentity, csv: string | undefined): void {
  const allowed = allowedEmails(csv);
  if (allowed.length === 0) throw new GoogleAuthError('owner_email_missing', 'لم يُضبط بريد المالك على الخادم', 503);
  if (!allowed.includes(identity.email.trim().toLowerCase())) {
    throw new GoogleAuthError('email_not_allowed', 'هذا الحساب غير مسموح له بالدخول', 403);
  }
}
