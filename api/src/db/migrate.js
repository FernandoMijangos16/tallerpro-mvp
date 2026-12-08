import 'dotenv/config';
import { readFile } from 'node:fs/promises';
import { createPool } from './pool.js';

export async function migrate(pool) {
  const sql = await readFile(new URL('./schema.sql', import.meta.url), 'utf8');
  await pool.query(sql);
}

// Ejecutado directamente: npm run migrate
if (import.meta.url === `file://${process.argv[1]}`) {
  const pool = createPool();
  await migrate(pool);
  console.log('Esquema aplicado');
  await pool.end();
}
