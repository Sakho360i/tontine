import { readFileSync } from 'node:fs';
import pg from 'pg';

// Les colonnes DATE sont renvoyées telles quelles ("AAAA-MM-JJ"),
// sans conversion en Date JavaScript (évite les décalages de fuseau horaire).
pg.types.setTypeParser(1082, (v) => v);

export function createPool(databaseUrl) {
  const ssl = /sslmode=require|render\.com/.test(databaseUrl) ? { rejectUnauthorized: false } : undefined;
  return new pg.Pool({ connectionString: databaseUrl, ssl, max: 10 });
}

export async function migrate(pool) {
  const sql = readFileSync(new URL('./schema.sql', import.meta.url), 'utf8');
  for (const statement of sql.split(';').map((s) => s.trim()).filter(Boolean)) {
    await pool.query(statement);
  }
}

/** Exécute fn(client) dans une transaction ; annule tout en cas d'erreur. */
export async function withTransaction(pool, fn) {
  const client = await pool.connect();
  try {
    await client.query('BEGIN');
    const result = await fn(client);
    await client.query('COMMIT');
    return result;
  } catch (err) {
    await client.query('ROLLBACK').catch(() => {});
    throw err;
  } finally {
    client.release();
  }
}
