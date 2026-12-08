import pg from 'pg';

// NUMERIC llega como string por defecto; lo convertimos a número para que el JSON sea consistente.
pg.types.setTypeParser(1700, (v) => (v === null ? null : Number(v)));

export function createPool(connectionString = process.env.DATABASE_URL) {
  if (!connectionString) throw new Error('Falta DATABASE_URL');
  const ssl = process.env.PGSSL === 'true' ? { rejectUnauthorized: false } : undefined;
  return new pg.Pool({ connectionString, ssl });
}

// Ejecuta fn dentro de una transacción y libera la conexión siempre.
export async function withTransaction(pool, fn) {
  const client = await pool.connect();
  try {
    await client.query('BEGIN');
    const result = await fn(client);
    await client.query('COMMIT');
    return result;
  } catch (err) {
    await client.query('ROLLBACK');
    throw err;
  } finally {
    client.release();
  }
}
