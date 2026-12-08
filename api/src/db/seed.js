import 'dotenv/config';
import bcrypt from 'bcryptjs';
import { createPool } from './pool.js';
import { migrate } from './migrate.js';

// Crea la cuenta del dueño (nadie puede registrarse como dueño desde la app) y datos de ejemplo.
const pool = createPool();
await migrate(pool);

const email = process.env.OWNER_EMAIL ?? 'dueno@tallerpro.mx';
const password = process.env.OWNER_PASSWORD ?? 'Cambiar123';
const hash = await bcrypt.hash(password, 10);
await pool.query(
  `INSERT INTO users (name, email, phone, password_hash, role)
   VALUES ($1, $2, $3, $4, 'OWNER') ON CONFLICT (email) DO NOTHING`,
  [process.env.OWNER_NAME ?? 'Dueño del taller', email, process.env.CONTACT_PHONE ?? null, hash],
);

const { rows } = await pool.query('SELECT count(*)::int AS n FROM tools');
if (rows[0].n === 0) {
  await pool.query(`INSERT INTO projects (name, client, address) VALUES
    ('Cocina Centro', 'Familia López', 'Av. Central 120'),
    ('Closet Norte', 'Sra. Pérez', 'Calle 5 Norte 48')`);
  await pool.query(`INSERT INTO tools (name, code, description) VALUES
    ('Taladro Bosch', 'TP-0001', 'Taladro percutor 1/2"'),
    ('Sierra caladora', 'TP-0002', 'Makita 450 W'),
    ('Lijadora orbital', 'TP-0003', NULL),
    ('Router', 'TP-0004', 'Con juego de brocas')`);
  await pool.query(`INSERT INTO materials (name, unit, stock, min_stock, unit_cost) VALUES
    ('Tornillo 1 pulg.', 'pieza', 500, 100, 0.80),
    ('Hoja MDF 15 mm', 'hoja', 6, 2, 620),
    ('Pegamento blanco', 'litro', 4, 1, 95),
    ('Lija grano 120', 'pliego', 30, 10, 12)`);
}
console.log(`Semilla lista. Dueño: ${email}`);
await pool.end();
