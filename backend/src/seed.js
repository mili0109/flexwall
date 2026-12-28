// Carga los fondos de demostración (CC0) en el catálogo. Se puede repetir: no duplica títulos existentes.
import { readFile } from 'node:fs/promises';
import path from 'node:path';
import { createCatalog, createSchema } from './catalog.js';
import { loadConfig } from './config.js';
import { migrate, openDatabase } from './db.js';
import { openStorage } from './storage.js';

const demo = path.resolve(import.meta.dirname, '../../demo-content/demo');

export async function seed({ db, storage }) {
  const catalog = createCatalog({ db, storage });
  const slugs = new Map((await catalog.categories()).map((c) => [c.name, c.slug]));
  let added = 0;
  for (const item of JSON.parse(await readFile(path.join(demo, 'index.json'), 'utf8'))) {
    if ((await db.query('SELECT 1 FROM wallpapers WHERE title = $1', [item.title])).length) continue;
    const data = createSchema.parse({
      ...item, durationMs: item.durationMs ?? undefined, category: slugs.get(item.category),
      tags: [item.category, 'demo'], published: true, featured: added < 3,
    });
    await catalog.create(data, path.join(demo, item.file), path.join(demo, item.thumbnail));
    added++;
  }
  return added;
}

if (process.argv[1] === import.meta.filename) {
  const config = loadConfig();
  const db = await openDatabase(config);
  await migrate(db);
  console.log(`Fondos añadidos: ${await seed({ db, storage: openStorage(config) })}`);
  await db.close();
}
