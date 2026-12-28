import { createApp } from './app.js';
import { loadConfig } from './config.js';
import { migrate, openDatabase } from './db.js';
import { openStorage } from './storage.js';

const config = loadConfig();
const db = await openDatabase(config);
await migrate(db);
const server = createApp({ db, storage: openStorage(config), config }).listen(config.port, (e) => {
  if (e) throw e;
  console.log(`FLEXWALL API en http://localhost:${config.port} · panel en /admin/ · base ${config.databaseUrl ? 'PostgreSQL' : 'PGlite (desarrollo)'}`);
  if (!config.adminPassword) console.log('Panel desactivado: define ADMIN_PASSWORD.');
});
for (const signal of ['SIGINT', 'SIGTERM']) process.once(signal, () => server.close(async () => { await db.close(); process.exit(0); }));
