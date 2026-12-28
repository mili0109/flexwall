import { readdir, readFile, mkdir } from 'node:fs/promises';
import path from 'node:path';
import pg from 'pg';

const migrationsDir = path.resolve(import.meta.dirname, '../migrations');

/** Interfaz mínima común: query(sql, params) → filas, y tx(fn) para transacciones. */
export async function openDatabase({ databaseUrl, dataDir, memory = false }) {
  if (databaseUrl) {
    const pool = new pg.Pool({ connectionString: databaseUrl });
    pool.on('error', (e) => console.error('PostgreSQL:', e.message));
    return {
      query: async (sql, params) => (await pool.query(sql, params)).rows,
      async tx(fn) {
        const client = await pool.connect();
        try {
          await client.query('BEGIN');
          const result = await fn({
            query: async (sql, params) => (await client.query(sql, params)).rows,
            exec: (sql) => client.query(sql),
          });
          await client.query('COMMIT');
          return result;
        } catch (e) {
          await client.query('ROLLBACK');
          throw e;
        } finally { client.release(); }
      },
      close: () => pool.end(),
    };
  }
  const { PGlite } = await import('@electric-sql/pglite');
  if (!memory) await mkdir(dataDir, { recursive: true });
  const lite = await PGlite.create(memory ? 'memory://' : path.join(dataDir, 'pglite'));
  return {
    query: async (sql, params) => (await lite.query(sql, params)).rows,
    tx: (fn) => lite.transaction((t) => fn({ query: async (sql, params) => (await t.query(sql, params)).rows, exec: (sql) => t.exec(sql) })),
    close: () => lite.close(),
  };
}

/** Aplica en orden las migraciones pendientes, cada una en su transacción. */
export async function migrate(db) {
  await db.query('CREATE TABLE IF NOT EXISTS schema_migrations (name TEXT PRIMARY KEY, applied_at TIMESTAMPTZ NOT NULL DEFAULT now())');
  const done = new Set((await db.query('SELECT name FROM schema_migrations')).map((r) => r.name));
  for (const name of (await readdir(migrationsDir)).filter((f) => f.endsWith('.sql')).sort()) {
    if (done.has(name)) continue;
    const sql = await readFile(path.join(migrationsDir, name), 'utf8');
    await db.tx(async (t) => {
      await t.exec(sql);
      await t.query('INSERT INTO schema_migrations (name) VALUES ($1)', [name]);
    });
    console.log(`Migración aplicada: ${name}`);
  }
}
