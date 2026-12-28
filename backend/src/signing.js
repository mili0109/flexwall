import { createHmac, scryptSync, timingSafeEqual } from 'node:crypto';

const mac = (secret, text) => createHmac('sha256', secret).update(text).digest('base64url');

function same(a, b) {
  const [x, y] = [Buffer.from(String(a)), Buffer.from(String(b))];
  return x.length === y.length && timingSafeEqual(x, y);
}

/** Firma con caducidad; `scope` evita reutilizar una firma para otro fin. */
export const sign = (secret, scope, expires) => mac(secret, `${scope}|${expires}`);
export const verify = (secret, scope, expires, signature) =>
  Number(expires) > Date.now() && typeof signature === 'string' && same(signature, sign(secret, scope, expires));

export function passwordMatches(expected, given) {
  if (!expected || typeof given !== 'string') return false;
  const hash = (v) => scryptSync(v, 'flexwall-admin', 32);
  return timingSafeEqual(hash(expected), hash(given));
}
