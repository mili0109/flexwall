import { tmpdir } from 'node:os';
import { rm } from 'node:fs/promises';
import path from 'node:path';
import express from 'express';
import { rateLimit } from 'express-rate-limit';
import helmet from 'helmet';
import multer from 'multer';
import { z, ZodError } from 'zod';
import { createCatalog, createSchema, HttpError, listSchema, updateSchema } from './catalog.js';
import { passwordMatches, sign, verify } from './signing.js';

const SESSION_MS = 8 * 60 * 60 * 1000;
const COOKIE = 'flexwall_admin';

export function createApp({ db, storage, config }) {
  const catalog = createCatalog({ db, storage });
  const app = express();
  app.set('trust proxy', config.trustProxy);
  app.use(helmet({
    contentSecurityPolicy: {
      directives: {
        'img-src': ["'self'", 'blob:', 'https:'], 'media-src': ["'self'", 'blob:'],
        // Sin HTTPS en local, esta directiva impediría cargar el panel.
        'upgrade-insecure-requests': config.production ? [] : null,
      },
    },
  }));
  const limit = (windowMs, max) => rateLimit({
    windowMs, limit: max, standardHeaders: 'draft-8', legacyHeaders: false,
    handler: (_req, res) => res.status(429).json({ error: { code: 'rate_limited', message: 'Demasiadas peticiones.' } }),
  });

  app.get('/health', async (_req, res) => { await db.query('SELECT 1'); res.json({ status: 'ok' }); });

  // --- API pública de lectura ---
  const api = express.Router();
  api.use(limit(60_000, 300));
  api.get('/wallpapers', async (req, res) => res.json(await catalog.list(listSchema.parse(req.query))));
  api.get('/search', async (req, res) => res.json(await catalog.list(listSchema.extend({ q: z.string().trim().min(1).max(80) }).parse(req.query))));
  api.get('/featured', async (_req, res) => res.json(await catalog.list(listSchema.parse({}), { featured: true })));
  api.get('/trending', async (_req, res) => res.json(await catalog.list(listSchema.parse({ sort: 'popular' }))));
  api.get('/categories', async (_req, res) => res.json({ items: await catalog.categories() }));
  api.get('/wallpapers/:id', async (req, res) => res.json(await catalog.get(req.params.id)));
  api.get('/wallpapers/:id/thumbnail', async (req, res) =>
    res.set('Cache-Control', 'public, max-age=600').redirect(302, await catalog.thumbnailUrl(req.params.id)));
  api.get('/wallpapers/:id/download', limit(60_000, 60), async (req, res) =>
    res.set('Cache-Control', 'no-store').json(await catalog.download(req.params.id)));

  // --- Archivos locales con enlace temporal (con S3 los sirve el propio almacenamiento) ---
  if (storage.localRoot) {
    app.get('/media/:key', (req, res, next) => {
      const { expires, signature } = req.query;
      if (!verify(config.signingSecret, `media:${req.params.key}`, expires, signature)) {
        throw new HttpError(403, 'invalid_link', 'El enlace caducó o no es válido.');
      }
      res.set('Cache-Control', 'private, max-age=900');
      res.sendFile(path.basename(req.params.key), { root: storage.localRoot }, (e) => e && next(e.status === 404 ? new HttpError(404, 'not_found', 'Archivo no encontrado.') : e));
    });
  }

  // --- API administrativa ---
  const admin = express.Router();
  admin.use((_req, res, next) => { res.set('Cache-Control', 'no-store'); next(); });
  const cookie = { httpOnly: true, sameSite: 'strict', secure: config.production, path: '/api' };
  admin.post('/login', limit(15 * 60_000, 10), express.json({ limit: '2kb' }), (req, res) => {
    if (!config.adminPassword) throw new HttpError(503, 'admin_disabled', 'Define ADMIN_PASSWORD para activar el panel.');
    if (!passwordMatches(config.adminPassword, req.body?.password)) throw new HttpError(401, 'invalid_password', 'Contraseña incorrecta.');
    const expires = Date.now() + SESSION_MS;
    res.cookie(COOKIE, `${expires}.${sign(config.signingSecret, 'admin', expires)}`, { ...cookie, maxAge: SESSION_MS }).status(204).end();
  });
  admin.use((req, _res, next) => {
    const raw = req.headers.cookie?.split(/;\s*/).find((c) => c.startsWith(`${COOKIE}=`))?.slice(COOKIE.length + 1) ?? '';
    const [expires, signature] = raw.split('.');
    if (!verify(config.signingSecret, 'admin', expires, signature)) throw new HttpError(401, 'unauthorized', 'Inicia sesión.');
    next();
  });
  admin.post('/logout', (_req, res) => res.clearCookie(COOKIE, cookie).status(204).end());

  const upload = multer({ dest: tmpdir(), limits: { fileSize: config.maxUploadBytes, files: 2, fields: 20 } })
    .fields([{ name: 'media', maxCount: 1 }, { name: 'thumbnail', maxCount: 1 }]);
  const json = express.json({ limit: '32kb' });
  admin.get('/wallpapers', async (req, res) => res.json(await catalog.list(listSchema.parse(req.query), { admin: true })));
  admin.get('/wallpapers/:id/thumbnail', async (req, res) => res.redirect(302, await catalog.thumbnailUrl(req.params.id, { admin: true })));
  admin.post('/wallpapers', upload, async (req, res) => {
    const files = Object.values(req.files ?? {}).flat();
    try {
      const media = req.files?.media?.[0];
      if (!media) throw new HttpError(400, 'missing_media', 'Falta el archivo del fondo.');
      res.status(201).json(await catalog.create(createSchema.parse(req.body), media.path, req.files.thumbnail?.[0].path));
    } finally { await Promise.all(files.map((f) => rm(f.path, { force: true, maxRetries: 3 }).catch((e) => console.error("Temporal sin borrar:", e.message)))); }
  });
  admin.patch('/wallpapers/:id', json, async (req, res) => res.json(await catalog.update(req.params.id, updateSchema.parse(req.body))));
  admin.delete('/wallpapers/:id', async (req, res) => { await catalog.remove(req.params.id); res.status(204).end(); });
  admin.post('/categories', json, async (req, res) =>
    res.status(201).json(await catalog.addCategory(z.object({ name: z.string().trim().min(1).max(60) }).parse(req.body).name)));
  admin.delete('/categories/:slug', async (req, res) => { await catalog.removeCategory(req.params.slug); res.status(204).end(); });

  app.use('/api/admin', admin);
  app.use(['/api/v1', '/api'], api);
  app.use('/admin', express.static(path.resolve(import.meta.dirname, '../public/admin')));
  app.get('/', (_req, res) => res.redirect('/admin/'));

  app.use((_req, _res, next) => next(new HttpError(404, 'not_found', 'Ruta no encontrada.')));
  app.use((e, _req, res, next) => {
    if (res.headersSent) return next(e);
    const reply = (status, code, message) => res.status(status).json({ error: { code, message } });
    if (e instanceof HttpError) return reply(e.status, e.code, e.message);
    if (e instanceof ZodError) return reply(400, 'invalid_request', e.issues.map((i) => `${i.path.join('.')}: ${i.message}`).join('; '));
    if (e instanceof multer.MulterError) return reply(e.code === 'LIMIT_FILE_SIZE' ? 413 : 400, 'invalid_upload', 'El archivo es demasiado grande o la subida no es válida.');
    if (e.status >= 400 && e.status < 500) return reply(e.status, 'invalid_request', 'Petición no válida.');
    console.error(e);
    reply(500, 'internal', 'Error interno.');
  });
  return app;
}
