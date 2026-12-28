import { randomUUID } from 'node:crypto';
import { open, stat, mkdtemp, rm } from 'node:fs/promises';
import { tmpdir } from 'node:os';
import path from 'node:path';
import { fileTypeFromBuffer } from 'file-type';
import sharp from 'sharp';
import { z } from 'zod';

export class HttpError extends Error {
  constructor(status, code, message) { super(message); this.status = status; this.code = code; }
}

// La caché de libvips mantiene abiertos los archivos y en Windows impide borrarlos.
sharp.cache(false);

const FORMATS = {
  'video/mp4': ['VIDEO', 'mp4'], 'video/webm': ['VIDEO', 'webm'], 'image/gif': ['GIF', 'gif'],
  'image/jpeg': ['IMAGE', 'jpg'], 'image/png': ['IMAGE', 'png'], 'image/webp': ['IMAGE', 'webp'],
};
const PAGE_SIZE = 24;
const optionalText = (max) => z.string().trim().max(max).transform((v) => v || null).nullish();
const flag = z.union([z.boolean(), z.enum(['true', 'false']).transform((v) => v === 'true')]);

export const listSchema = z.object({
  page: z.coerce.number().int().min(1).max(10_000).default(1),
  limit: z.coerce.number().int().min(1).max(60).default(PAGE_SIZE),
  q: z.string().trim().max(80).optional(),
  category: z.string().max(60).optional(),
  type: z.enum(['VIDEO', 'GIF', 'IMAGE']).optional(),
  orientation: z.enum(['portrait', 'landscape', 'square']).optional(),
  sort: z.enum(['recent', 'popular']).default('recent'),
});

const editable = {
  title: z.string().trim().min(1).max(120),
  description: optionalText(1000),
  category: optionalText(60),
  author: z.string().trim().min(1).max(120),
  license: z.string().trim().min(1).max(120),
  licenseUrl: optionalText(500).refine((v) => !v || /^https?:\/\//.test(v), 'debe ser una URL http(s)'),
  attribution: optionalText(500),
  tags: z.union([z.array(z.string()), z.string().transform((v) => v.split(','))])
    .transform((v) => [...new Set(v.map((t) => t.trim().toLowerCase()).filter(Boolean))])
    .pipe(z.array(z.string().max(40)).max(20)),
  published: flag,
  featured: flag,
};
export const createSchema = z.object({
  ...editable,
  tags: editable.tags.default([]), published: flag.default(false), featured: flag.default(false),
  // Solo se usan para video: el panel los mide en el navegador.
  width: z.coerce.number().int().min(1).max(16_384).optional(),
  height: z.coerce.number().int().min(1).max(16_384).optional(),
  durationMs: z.coerce.number().int().min(1).max(3_600_000).optional(),
});
export const updateSchema = z.object(editable).partial();

const SELECT = `
  SELECT w.*, c.slug AS category_slug, c.name AS category_name, a.name AS author, l.name AS license, l.url AS license_url,
    COALESCE((SELECT json_agg(t.name ORDER BY t.name) FROM wallpaper_tags wt JOIN tags t ON t.id = wt.tag_id WHERE wt.wallpaper_id = w.id), '[]') AS tags
  FROM wallpapers w
  LEFT JOIN categories c ON c.id = w.category_id
  JOIN authors a ON a.id = w.author_id
  JOIN licenses l ON l.id = w.license_id`;

const toPublic = (r) => ({
  id: r.id, title: r.title, description: r.description,
  category: r.category_slug ? { slug: r.category_slug, name: r.category_name } : null,
  tags: r.tags, mediaType: r.media_type, mimeType: r.mime_type, width: r.width, height: r.height,
  durationMs: r.duration_ms, sizeBytes: Number(r.size_bytes), author: r.author, license: r.license, licenseUrl: r.license_url,
  attribution: r.attribution, thumbnailUrl: `/api/v1/wallpapers/${r.id}/thumbnail`, downloads: r.download_count,
  featured: r.featured, createdAt: new Date(r.created_at).toISOString(),
});
const toAdmin = (r) => ({ ...toPublic(r), published: r.published });

export function createCatalog({ db, storage }) {
  async function list(filters, { admin = false, featured = false } = {}) {
    const params = [];
    const where = [];
    const bind = (v) => `$${params.push(v)}`;
    if (!admin) where.push('w.published');
    if (featured) where.push('w.featured');
    if (filters.q) {
      const like = bind(`%${filters.q.replace(/[\\%_]/g, '\\$&')}%`);
      where.push(`(w.title ILIKE ${like} OR EXISTS (SELECT 1 FROM wallpaper_tags wt JOIN tags t ON t.id = wt.tag_id WHERE wt.wallpaper_id = w.id AND t.name ILIKE ${like}))`);
    }
    if (filters.category) where.push(`c.slug = ${bind(filters.category)}`);
    if (filters.type) where.push(`w.media_type = ${bind(filters.type)}`);
    if (filters.orientation) where.push(`w.height ${{ portrait: '>', landscape: '<', square: '=' }[filters.orientation]} w.width`);
    const order = filters.sort === 'popular' ? 'w.download_count DESC, w.id' : 'w.created_at DESC, w.id';
    // Se pide una fila de más para saber si hay otra página sin contar toda la tabla.
    const rows = await db.query(
      `${SELECT} ${where.length ? `WHERE ${where.join(' AND ')}` : ''} ORDER BY ${order} LIMIT ${bind(filters.limit + 1)} OFFSET ${bind((filters.page - 1) * filters.limit)}`,
      params,
    );
    return { items: rows.slice(0, filters.limit).map(admin ? toAdmin : toPublic), page: filters.page, hasMore: rows.length > filters.limit };
  }

  async function find(id, { admin = false } = {}) {
    const valid = z.uuid().safeParse(id).success;
    const [row] = valid ? await db.query(`${SELECT} WHERE w.id = $1 ${admin ? '' : 'AND w.published'}`, [id]) : [];
    if (!row) throw new HttpError(404, 'not_found', 'Fondo no encontrado.');
    return row;
  }

  async function categoryId(t, slug) {
    if (!slug) return null;
    const [row] = await t.query('SELECT id FROM categories WHERE slug = $1', [slug]);
    if (!row) throw new HttpError(400, 'invalid_category', 'La categoría no existe.');
    return row.id;
  }
  const authorId = async (t, name) =>
    (await t.query('INSERT INTO authors (name) VALUES ($1) ON CONFLICT (name) DO UPDATE SET name = excluded.name RETURNING id', [name]))[0].id;
  const licenseId = async (t, name, url) =>
    (await t.query('INSERT INTO licenses (name, url) VALUES ($1, $2) ON CONFLICT (name) DO UPDATE SET url = COALESCE(excluded.url, licenses.url) RETURNING id', [name, url ?? null]))[0].id;
  async function setTags(t, id, tags) {
    await t.query('DELETE FROM wallpaper_tags WHERE wallpaper_id = $1', [id]);
    for (const tag of tags) {
      const [{ id: tagId }] = await t.query('INSERT INTO tags (name) VALUES ($1) ON CONFLICT (name) DO UPDATE SET name = excluded.name RETURNING id', [tag]);
      await t.query('INSERT INTO wallpaper_tags VALUES ($1, $2)', [id, tagId]);
    }
  }

  /** Comprueba el tipo real por contenido (no por nombre ni cabecera HTTP) y mide el medio. */
  async function inspect(file, data) {
    const handle = await open(file);
    const head = Buffer.alloc(4100);
    try { await handle.read(head, 0, head.length, 0); } finally { await handle.close(); }
    const format = FORMATS[(await fileTypeFromBuffer(head))?.mime];
    const mime = Object.keys(FORMATS).find((k) => FORMATS[k] === format);
    if (!format) throw new HttpError(415, 'unsupported_media', 'Formato no admitido. Usa MP4, WebM, GIF, JPG, PNG o WebP.');
    const [mediaType, extension] = format;
    const base = { mediaType, extension, mime, size: (await stat(file)).size };
    if (mediaType === 'VIDEO') {
      if (!data.width || !data.height) throw new HttpError(400, 'missing_dimensions', 'Faltan las dimensiones del video.');
      return { ...base, width: data.width, height: data.height, durationMs: data.durationMs ?? null };
    }
    try {
      const meta = await sharp(file).metadata();
      const turned = (meta.orientation ?? 1) >= 5;
      return {
        ...base, width: turned ? meta.height : meta.width, height: turned ? meta.width : meta.height,
        durationMs: meta.delay ? meta.delay.reduce((a, b) => a + b, 0) || null : null,
      };
    } catch { throw new HttpError(400, 'corrupt_media', 'La imagen está dañada.'); }
  }

  async function create(data, mediaFile, thumbnailFile) {
    const info = await inspect(mediaFile, data);
    if (!thumbnailFile && info.mediaType === 'VIDEO') throw new HttpError(400, 'missing_thumbnail', 'El video necesita una miniatura.');
    const id = randomUUID();
    const mediaKey = `${id}.${info.extension}`;
    const thumbnailKey = `${id}.thumb.jpg`;
    const work = await mkdtemp(path.join(tmpdir(), 'flexwall-'));
    try {
      const thumb = path.join(work, 'thumb.jpg');
      let size;
      try {
        ({ size } = await sharp(thumbnailFile ?? mediaFile).rotate().resize({ width: 540, height: 960, fit: 'inside', withoutEnlargement: true })
          .flatten({ background: '#000' }).jpeg({ quality: 82 }).toFile(thumb));
      } catch { throw new HttpError(400, 'corrupt_thumbnail', 'La miniatura está dañada.'); }
      await storage.put(mediaKey, mediaFile, info.mime, info.size);
      await storage.put(thumbnailKey, thumb, 'image/jpeg', size);
      await db.tx(async (t) => {
        await t.query(
          `INSERT INTO wallpapers (id, title, description, category_id, author_id, license_id, attribution, media_type, mime_type,
             media_key, thumbnail_key, width, height, duration_ms, size_bytes, published, featured)
           VALUES ($1,$2,$3,$4,$5,$6,$7,$8,$9,$10,$11,$12,$13,$14,$15,$16,$17)`,
          [id, data.title, data.description ?? null, await categoryId(t, data.category), await authorId(t, data.author),
            await licenseId(t, data.license, data.licenseUrl), data.attribution ?? null, info.mediaType, info.mime, mediaKey, thumbnailKey,
            info.width, info.height, info.durationMs, info.size, data.published, data.featured],
        );
        await setTags(t, id, data.tags);
      });
    } catch (e) {
      // Sin fila en la base, los archivos subidos quedarían huérfanos.
      await Promise.allSettled([storage.remove(mediaKey), storage.remove(thumbnailKey)]);
      throw e;
    } finally { await rm(work, { recursive: true, force: true }); }
    return toAdmin(await find(id, { admin: true }));
  }

  async function update(id, data) {
    const row = await find(id, { admin: true });
    await db.tx(async (t) => {
      const set = {};
      for (const [key, column] of Object.entries({ title: 'title', description: 'description', attribution: 'attribution', published: 'published', featured: 'featured' })) {
        if (data[key] !== undefined) set[column] = data[key];
      }
      if (data.category !== undefined) set.category_id = await categoryId(t, data.category);
      if (data.author !== undefined) set.author_id = await authorId(t, data.author);
      if (data.license !== undefined || data.licenseUrl) set.license_id = await licenseId(t, data.license ?? row.license, data.licenseUrl);
      const columns = Object.keys(set);
      if (columns.length) {
        await t.query(`UPDATE wallpapers SET ${columns.map((c, i) => `${c} = $${i + 2}`).join(', ')} WHERE id = $1`, [id, ...Object.values(set)]);
      }
      if (data.tags !== undefined) await setTags(t, id, data.tags);
    });
    return toAdmin(await find(id, { admin: true }));
  }

  async function remove(id) {
    const row = await find(id, { admin: true });
    await db.query('DELETE FROM wallpapers WHERE id = $1', [id]);
    const results = await Promise.allSettled([storage.remove(row.media_key), storage.remove(row.thumbnail_key)]);
    results.filter((r) => r.status === 'rejected').forEach((r) => console.error(`Archivo sin borrar de ${id}:`, r.reason?.message));
  }

  return {
    list, create, update, remove,
    get: async (id) => toPublic(await find(id)),
    categories: () => db.query('SELECT slug, name FROM categories ORDER BY position, name'),
    async addCategory(name) {
      const slug = name.normalize('NFD').replace(/\p{M}/gu, '').toLowerCase().replace(/[^a-z0-9]+/g, '-').replace(/^-|-$/g, '');
      if (!slug) throw new HttpError(400, 'invalid_name', 'El nombre necesita letras o números.');
      const [row] = await db.query(
        'INSERT INTO categories (slug, name, position) VALUES ($1, $2, (SELECT COALESCE(MAX(position), 0) + 1 FROM categories)) ON CONFLICT DO NOTHING RETURNING slug, name', [slug, name]);
      if (!row) throw new HttpError(409, 'duplicate', 'Esa categoría ya existe.');
      return row;
    },
    async removeCategory(slug) { await db.query('DELETE FROM categories WHERE slug = $1', [slug]); },
    thumbnailUrl: async (id, options) => storage.temporaryUrl((await find(id, options)).thumbnail_key),
    async download(id) {
      const row = await find(id);
      await db.query('UPDATE wallpapers SET download_count = download_count + 1 WHERE id = $1', [id]);
      return { url: await storage.temporaryUrl(row.media_key), mimeType: row.mime_type, sizeBytes: Number(row.size_bytes) };
    },
  };
}
