import assert from 'node:assert/strict';
import { mkdtemp, readFile, readdir, rm } from 'node:fs/promises';
import { tmpdir } from 'node:os';
import path from 'node:path';
import { after, before, test } from 'node:test';
import { createApp } from '../src/app.js';
import { loadConfig } from '../src/config.js';
import { migrate, openDatabase } from '../src/db.js';
import { seed } from '../src/seed.js';
import { openStorage } from '../src/storage.js';

const demo = path.resolve(import.meta.dirname, '../../demo-content/demo');
let base, server, db, dataDir, cookie;
const get = async (url) => { const r = await fetch(base + url); return { status: r.status, body: await r.json() }; };
const adminFetch = (url, options = {}) => fetch(`${base}/api/admin${url}`, { ...options, headers: { cookie, ...options.headers } });
const patch = (id, body) => adminFetch(`/wallpapers/${id}`, { method: 'PATCH', headers: { 'content-type': 'application/json' }, body: JSON.stringify(body) });
async function form(file, fields = {}) {
  const f = new FormData();
  f.set('media', new Blob([file]), 'x.bin');
  for (const [k, v] of Object.entries({ title: 'Prueba', author: 'Yo', license: 'Obra propia', ...fields })) f.set(k, v);
  return adminFetch('/wallpapers', { method: 'POST', body: f });
}

before(async () => {
  dataDir = await mkdtemp(path.join(tmpdir(), 'flexwall-test-'));
  const config = { ...loadConfig({ ADMIN_PASSWORD: 'solo-para-pruebas' }), dataDir };
  // Con TEST_DATABASE_URL (CI) se prueba contra PostgreSQL real; si no, contra PGlite.
  db = await openDatabase({ databaseUrl: process.env.TEST_DATABASE_URL, memory: true });
  const storage = openStorage(config);
  await migrate(db);
  await migrate(db);
  assert.equal(await seed({ db, storage }), 5);
  assert.equal(await seed({ db, storage }), 0);
  server = createApp({ db, storage, config }).listen(0);
  await new Promise((r) => server.once('listening', r));
  base = `http://127.0.0.1:${server.address().port}`;
  const login = await fetch(`${base}/api/admin/login`, { method: 'POST', headers: { 'content-type': 'application/json' }, body: '{"password":"solo-para-pruebas"}' });
  assert.equal(login.status, 204);
  cookie = login.headers.get('set-cookie').split(';')[0];
});
after(async () => { server?.close(); await db?.close(); await rm(dataDir, { recursive: true, force: true }); });

test('lista con paginación, filtros y búsqueda', async () => {
  const first = await get('/api/v1/wallpapers?limit=2');
  assert.equal(first.body.items.length, 2);
  assert.equal(first.body.hasMore, true);
  assert.equal((await get('/api/v1/wallpapers?limit=2&page=3')).body.hasMore, false);
  assert.deepEqual((await get('/api/wallpapers?type=GIF')).body.items.map((i) => i.title), ['Órbitas']);
  assert.deepEqual((await get('/api/wallpapers?orientation=square')).body.items.map((i) => i.title), ['Órbitas']);
  assert.equal((await get('/api/search?q=cyberpunk')).body.items[0].title, 'Retícula neón');
  assert.equal((await get('/api/search?q=%25')).body.items.length, 0);
  assert.equal((await get('/api/featured')).body.items.length, 3);
  assert.equal((await get('/api/categories')).body.items.length, 7);
});

test('errores consistentes', async () => {
  for (const [url, status] of [['/api/wallpapers?limit=999', 400], ['/api/wallpapers/no-es-uuid', 404], ['/api/nada', 404], ['/api/search', 400]]) {
    const r = await get(url);
    assert.equal(r.status, status, url);
    assert.ok(r.body.error.code && r.body.error.message);
  }
});

test('la descarga usa un enlace firmado, cuenta y no admite manipulación', async () => {
  const { id } = (await get('/api/wallpapers?type=GIF')).body.items[0];
  const { url } = (await get(`/api/wallpapers/${id}/download`)).body;
  const file = await fetch(base + url);
  assert.equal(file.status, 200);
  assert.deepEqual(Buffer.from(await file.arrayBuffer()), await readFile(path.join(demo, 'orbitas.gif')));
  assert.equal((await fetch(base + url.replace(id, '00000000-0000-0000-0000-000000000000'))).status, 403);
  assert.equal((await fetch(base + url.replace(/expires=\d+/, 'expires=9999999999999'))).status, 403);
  assert.equal((await get('/api/trending')).body.items[0].id, id);
  assert.equal((await fetch(`${base}/api/wallpapers/${id}/thumbnail`)).headers.get('content-type'), 'image/jpeg');
});

test('la administración exige sesión', async () => {
  assert.equal((await fetch(`${base}/api/admin/wallpapers`)).status, 401);
  assert.equal((await fetch(`${base}/api/admin/wallpapers`, { headers: { cookie: 'flexwall_admin=9999999999999.falsa' } })).status, 401);
  assert.equal((await fetch(`${base}/api/admin/login`, { method: 'POST', headers: { 'content-type': 'application/json' }, body: '{"password":"otra"}' })).status, 401);
  assert.equal((await adminFetch('/wallpapers')).status, 200);
});

test('ciclo completo: subir, editar, publicar y eliminar', async () => {
  const created = await form(await readFile(path.join(demo, 'dunas.webp')), { tags: 'Uno, dos,uno', category: 'espacio' });
  assert.equal(created.status, 201);
  const item = await created.json();
  assert.deepEqual([item.width, item.height, item.mediaType, item.published], [1440, 1800, 'IMAGE', false]);
  assert.deepEqual(item.tags, ['dos', 'uno']);
  assert.equal((await get(`/api/wallpapers/${item.id}`)).status, 404, 'un borrador no es público');
  assert.equal((await patch(item.id, { published: true, title: 'Nuevo' })).status, 200);
  const published = (await get(`/api/wallpapers/${item.id}`)).body;
  assert.equal(published.title, 'Nuevo');
  assert.equal(published.category.slug, 'espacio', 'editar un campo no altera los demás');
  assert.equal((await adminFetch(`/wallpapers/${item.id}`, { method: 'DELETE' })).status, 204);
  assert.equal((await get(`/api/wallpapers/${item.id}`)).status, 404);
  assert.ok(!(await readdir(path.join(dataDir, 'media'))).some((f) => f.startsWith(item.id)));
});

test('rechaza archivos falsos y datos incompletos', async () => {
  assert.equal((await form('<script>alert(1)</script>')).status, 415);
  assert.equal((await form(await readFile(path.join(demo, 'ondas.mp4')))).status, 400);
  assert.equal((await form(await readFile(path.join(demo, 'dunas.webp')), { license: '' })).status, 400);
  assert.equal((await form(await readFile(path.join(demo, 'dunas.webp')), { category: 'inventada' })).status, 400);
});

test('producción no arranca sin secretos', () => {
  assert.throws(() => loadConfig({ NODE_ENV: 'production' }), /DATABASE_URL.*ADMIN_PASSWORD.*SIGNING_SECRET/);
});
