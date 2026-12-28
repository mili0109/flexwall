import { randomBytes } from 'node:crypto';
import path from 'node:path';

const root = path.resolve(import.meta.dirname, '..');

/** Lee y valida el entorno. En producción falla al arrancar si falta algo, en vez de usar valores inseguros. */
export function loadConfig(env = process.env) {
  const production = env.NODE_ENV === 'production';
  const missing = [];
  const required = (name) => { if (!env[name] && production) missing.push(name); return env[name]; };
  const config = {
    production,
    port: Number(env.PORT ?? 3000),
    // Sin DATABASE_URL (solo desarrollo) se usa PGlite: PostgreSQL embebido, sin instalar nada.
    databaseUrl: required('DATABASE_URL'),
    adminPassword: required('ADMIN_PASSWORD'),
    signingSecret: required('SIGNING_SECRET') ?? randomBytes(32).toString('hex'),
    trustProxy: Number(env.TRUST_PROXY ?? 0),
    maxUploadBytes: Number(env.MAX_UPLOAD_MB ?? 200) * 1024 * 1024,
    dataDir: path.resolve(root, env.DATA_DIR ?? 'data'),
    s3: env.S3_BUCKET ? {
      bucket: env.S3_BUCKET, region: env.S3_REGION ?? 'auto', endpoint: env.S3_ENDPOINT || undefined,
      accessKeyId: required('S3_ACCESS_KEY_ID'), secretAccessKey: required('S3_SECRET_ACCESS_KEY'),
    } : null,
  };
  if (production && (env.ADMIN_PASSWORD?.length ?? 0) < 12) missing.push('ADMIN_PASSWORD (mínimo 12 caracteres)');
  if (missing.length) throw new Error(`Configuración incompleta: ${missing.join(', ')}`);
  return config;
}
