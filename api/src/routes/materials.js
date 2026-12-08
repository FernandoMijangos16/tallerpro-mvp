import { Router } from 'express';
import { z } from 'zod';
import { validate, parseId } from '../middleware/validate.js';
import { requireRole, ROLES } from '../middleware/auth.js';
import { notFound } from '../errors.js';

const schema = z.object({
  name: z.string().trim().min(2),
  unit: z.string().trim().min(1).default('pieza'),
  stock: z.number().min(0).default(0),
  minStock: z.number().min(0).default(0),
  unitCost: z.number().min(0).default(0),
});
// Al editar no se toca el stock: solo cambia con movimientos, para que el historial cuadre
const updateSchema = z.object({
  name: z.string().trim().min(2).optional(),
  unit: z.string().trim().min(1).optional(),
  minStock: z.number().min(0).optional(),
  unitCost: z.number().min(0).optional(),
});

export const MATERIAL_SELECT = `
  SELECT id, name, unit, stock, min_stock AS "minStock", unit_cost AS "unitCost",
         (stock < min_stock) AS "lowStock", updated_at AS "updatedAt" FROM materials`;

export default function materialRoutes({ pool }) {
  const r = Router();
  const owner = requireRole(ROLES.OWNER);

  const findOne = async (id) => {
    const { rows } = await pool.query(`${MATERIAL_SELECT} WHERE id = $1`, [id]);
    if (!rows[0]) throw notFound('Material no encontrado');
    return rows[0];
  };

  r.get('/', async (_req, res) => {
    const { rows } = await pool.query(`${MATERIAL_SELECT} ORDER BY name`);
    res.json(rows);
  });

  r.get('/:id', async (req, res) => res.json(await findOne(parseId(req.params.id))));

  r.post('/', owner, validate(schema), async (req, res) => {
    const b = req.body;
    const { rows } = await pool.query(
      'INSERT INTO materials (name, unit, stock, min_stock, unit_cost) VALUES ($1, $2, $3, $4, $5) RETURNING id',
      [b.name, b.unit, b.stock, b.minStock, b.unitCost]);
    res.status(201).json(await findOne(rows[0].id));
  });

  r.put('/:id', owner, validate(updateSchema), async (req, res) => {
    const id = parseId(req.params.id);
    await findOne(id);
    const b = req.body;
    await pool.query(
      `UPDATE materials SET name = COALESCE($1, name), unit = COALESCE($2, unit),
         min_stock = COALESCE($3, min_stock), unit_cost = COALESCE($4, unit_cost), updated_at = now()
       WHERE id = $5`,
      [b.name ?? null, b.unit ?? null, b.minStock ?? null, b.unitCost ?? null, id]);
    res.json(await findOne(id));
  });

  // Si tiene movimientos, PostgreSQL rechaza el borrado (23503) y el manejador responde 409
  r.delete('/:id', owner, async (req, res) => {
    const id = parseId(req.params.id);
    await findOne(id);
    await pool.query('DELETE FROM materials WHERE id = $1', [id]);
    res.status(204).end();
  });

  return r;
}
