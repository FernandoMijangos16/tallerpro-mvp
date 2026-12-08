import { Router } from 'express';
import { z } from 'zod';
import { validate, parseId } from '../middleware/validate.js';
import { requireRole, ROLES } from '../middleware/auth.js';
import { notFound } from '../errors.js';

const schema = z.object({
  name: z.string().trim().min(2),
  client: z.string().trim().optional(),
  address: z.string().trim().optional(),
  active: z.boolean().optional(),
});

const SELECT = 'SELECT id, name, client, address, active, created_at AS "createdAt" FROM projects';

export default function projectRoutes({ pool }) {
  const r = Router();
  const owner = requireRole(ROLES.OWNER);

  const findOne = async (id) => {
    const { rows } = await pool.query(`${SELECT} WHERE id = $1`, [id]);
    if (!rows[0]) throw notFound('Obra no encontrada');
    return rows[0];
  };

  // Por defecto solo obras activas; el dueño puede pedir ?all=true
  r.get('/', async (req, res) => {
    const all = req.query.all === 'true' && req.user.role === ROLES.OWNER;
    const { rows } = await pool.query(`${SELECT} ${all ? '' : 'WHERE active'} ORDER BY name`);
    res.json(rows);
  });

  r.get('/:id', async (req, res) => res.json(await findOne(parseId(req.params.id))));

  r.post('/', owner, validate(schema), async (req, res) => {
    const { rows } = await pool.query(
      'INSERT INTO projects (name, client, address) VALUES ($1, $2, $3) RETURNING id',
      [req.body.name, req.body.client ?? null, req.body.address ?? null]);
    res.status(201).json(await findOne(rows[0].id));
  });

  r.put('/:id', owner, validate(schema.partial()), async (req, res) => {
    const id = parseId(req.params.id);
    await findOne(id);
    const b = req.body;
    await pool.query(
      `UPDATE projects SET name = COALESCE($1, name), client = COALESCE($2, client),
         address = COALESCE($3, address), active = COALESCE($4, active) WHERE id = $5`,
      [b.name ?? null, b.client ?? null, b.address ?? null, b.active ?? null, id]);
    res.json(await findOne(id));
  });

  // Cerrar la obra (no se borra para no perder su historial de material)
  r.delete('/:id', owner, async (req, res) => {
    const id = parseId(req.params.id);
    await findOne(id);
    await pool.query('UPDATE projects SET active = false WHERE id = $1', [id]);
    res.status(204).end();
  });

  // HU-16: costo de material cargado a la obra, total y por material
  r.get('/:id/cost', owner, async (req, res) => {
    const id = parseId(req.params.id);
    const project = await findOne(id);
    const { rows } = await pool.query(
      `SELECT m.id AS "materialId", m.name, m.unit,
              SUM(mv.quantity) AS quantity, SUM(mv.quantity * mv.unit_cost) AS cost
       FROM movements mv JOIN materials m ON m.id = mv.material_id
       WHERE mv.project_id = $1 AND mv.type = 'OUT'
       GROUP BY m.id ORDER BY cost DESC`, [id]);
    const total = rows.reduce((s, r) => s + r.cost, 0);
    res.json({ project, total: Math.round(total * 100) / 100, items: rows });
  });

  return r;
}
