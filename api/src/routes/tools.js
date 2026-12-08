import { Router } from 'express';
import { randomBytes } from 'node:crypto';
import { z } from 'zod';
import { validate, parseId } from '../middleware/validate.js';
import { requireRole, ROLES } from '../middleware/auth.js';
import { conflict, notFound } from '../errors.js';

const createSchema = z.object({
  name: z.string().trim().min(2),
  code: z.string().trim().min(3).max(40).optional(),
  description: z.string().trim().max(300).optional(),
});
const updateSchema = z.object({
  name: z.string().trim().min(2).optional(),
  description: z.string().trim().max(300).nullable().optional(),
  status: z.enum(['AVAILABLE', 'MAINTENANCE']).optional(), // LOANED solo lo pone un préstamo
});

// Cada herramienta con quién la tiene ahora (si está prestada)
export const TOOL_SELECT = `
  SELECT t.id, t.name, t.code, t.description, t.status, t.updated_at AS "updatedAt",
         l.id AS "loanId", u.name AS "holderName", l.due_at AS "dueAt"
  FROM tools t
  LEFT JOIN loans l ON l.tool_id = t.id AND l.returned_at IS NULL
  LEFT JOIN users u ON u.id = l.worker_id`;

export default function toolRoutes({ pool }) {
  const r = Router();
  const owner = requireRole(ROLES.OWNER);

  const findOne = async (where, value) => {
    const { rows } = await pool.query(`${TOOL_SELECT} WHERE ${where} = $1`, [value]);
    if (!rows[0]) throw notFound('Herramienta no encontrada');
    return rows[0];
  };

  r.get('/', async (_req, res) => {
    const { rows } = await pool.query(`${TOOL_SELECT} ORDER BY t.name`);
    res.json(rows);
  });

  // Lo que la app consulta después de escanear el QR
  r.get('/code/:code', async (req, res) => res.json(await findOne('t.code', req.params.code)));
  r.get('/:id', async (req, res) => res.json(await findOne('t.id', parseId(req.params.id))));

  r.post('/', owner, validate(createSchema), async (req, res) => {
    const code = req.body.code ?? `TP-${randomBytes(3).toString('hex').toUpperCase()}`;
    const { rows } = await pool.query(
      'INSERT INTO tools (name, code, description) VALUES ($1, $2, $3) RETURNING id',
      [req.body.name, code, req.body.description ?? null],
    );
    res.status(201).json(await findOne('t.id', rows[0].id));
  });

  r.put('/:id', owner, validate(updateSchema), async (req, res) => {
    const id = parseId(req.params.id);
    const current = await findOne('t.id', id);
    if (req.body.status && current.status === 'LOANED') throw conflict('La herramienta está prestada; primero debe devolverse');
    await pool.query(
      `UPDATE tools SET name = COALESCE($1, name),
         description = CASE WHEN $2::boolean THEN $3 ELSE description END,
         status = COALESCE($4, status), updated_at = now() WHERE id = $5`,
      [req.body.name ?? null, 'description' in req.body, req.body.description ?? null, req.body.status ?? null, id],
    );
    res.json(await findOne('t.id', id));
  });

  r.delete('/:id', owner, async (req, res) => {
    const id = parseId(req.params.id);
    const tool = await findOne('t.id', id);
    if (tool.status === 'LOANED') throw conflict('No se puede borrar una herramienta prestada');
    const used = await pool.query('SELECT 1 FROM loans WHERE tool_id = $1 LIMIT 1', [id]);
    if (used.rowCount) {
      // Con historial: no se borra, se marca en mantenimiento para conservar los préstamos pasados
      await pool.query("UPDATE tools SET status = 'MAINTENANCE', updated_at = now() WHERE id = $1", [id]);
      return res.status(204).end();
    }
    await pool.query('DELETE FROM tools WHERE id = $1', [id]);
    res.status(204).end();
  });

  return r;
}
