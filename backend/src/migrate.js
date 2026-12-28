import { loadConfig } from './config.js';
import { migrate, openDatabase } from './db.js';

const db = await openDatabase(loadConfig());
await migrate(db);
await db.close();
