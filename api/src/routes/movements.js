import { Router } from 'express';
import { z } from 'zod';
import { validate } from '../middleware/validate.js';
import { ROLES } from '../middleware/auth.js';
import { withTransaction } from '../db/pool.js';
import { badRequest, conflict, forbidden, notFound } from '../errors.js';
import { notifySafely } from '../services/notifier.js';

const schema = z.object({
  materialId: z.number().int().positive(),
  type: z.enum(['IN', 'OUT']),
  quantity: z.number().positive('La cantidad debe ser mayor que 0'),
  projectId: z.number().int().positive().optional(),
  note: z.string().trim().max(300).optional(), // p. ej. el texto dictado por voz
});

const SELECT = `
  SELECT mv.id, mv.type, mv.quantity, mv.unit_cost AS "unitCost", mv.note, mv.created_at AS "createdAt",
         mv.material_id AS "materialId", m.name AS "materialName", m.unit,
         mv.project_id AS "projectId", p.name AS "projectName",
         mv.user_id AS "userId", u.name AS "userName"
  FROM movements mv
  JOIN materials m ON m.id = mv.material_id
  JOIN users u ON u.id = mv.user_id
  LEFT JOIN projects p ON p.id = mv.project_id`;

export default function movementRoutes({ pool, notifier }) {
  const r = Router();

  // Proceso 2: salida (trabajador o dueño, a una obra) o entrada (solo dueño, compra recibida)
  r.post('/', validate(schema), async (req, res) => {
    const { materialId, type, quantity, projectId, note } = req.body;
    if (type === 'IN' && req.user.role !== ROLES.OWNER) throw forbidden('Solo el dueño registra entradas');
    if (type === 'OUT' && !projectId) throw badRequest('Una salida debe indicar la obra');

    const result = await withTransaction(pool, async (db) => {
      const { rows } = await db.query(
        'SELECT id, name, unit, stock, min_stock, unit_cost FROM materials WHERE id = $1 FOR UPDATE', [materialId]);
      const m = rows[0];
      if (!m) throw notFound('Material no encontrado');
      if (projectId) {
        const p = await db.query('SELECT 1 FROM projects WHERE id = $1 AND active', [projectId]);
        if (!p.rowCount) throw badRequest('La obra no existe o está cerrada');
      }
      if (type === 'OUT' && quantity > m.stock) {
        throw conflict(`Solo hay ${m.stock} ${m.unit} de ${m.name}`);
      }
      const newStock = type === 'IN' ? m.stock + quantity : m.stock - quantity;
      await db.query('UPDATE materials SET stock = $1, updated_at = now() WHERE id = $2', [newStock, materialId]);
      const ins = await db.query(
        `INSERT INTO movements (material_id, project_id, user_id, type, quantity, unit_cost, note)
         VALUES ($1, $2, $3, $4, $5, $6, $7) RETURNING id`,
        [materialId, projectId ?? null, req.user.id, type, quantity, m.unit_cost, note ?? null]);
      // Solo avisa cuando cruza el mínimo, no en cada salida posterior
      const crossedMin = type === 'OUT' && m.stock >= m.min_stock && newStock < m.min_stock;
      return { id: ins.rows[0].id, material: m, newStock, crossedMin };
    });

    if (result.crossedMin) {
      const m = result.material;
      notifySafely(notifier.toRole(ROLES.OWNER, {
        title: 'Stock bajo',
        body: `Quedan ${result.newStock} ${m.unit} de ${m.name} (mínimo ${m.min_stock})`,
        route: `material/${m.id}`,
      }));
    }
    const { rows } = await pool.query(`${SELECT} WHERE mv.id = $1`, [result.id]);
    res.status(201).json({ ...rows[0], stockAfter: result.newStock });
  });

  // El trabajador ve sus movimientos; el dueño ve todos. Filtros opcionales ?projectId= &materialId=
  r.get('/', async (req, res) => {
    const where = [];
    const params = [];
    if (req.user.role !== ROLES.OWNER) { params.push(req.user.id); where.push(`mv.user_id = $${params.length}`); }
    if (req.query.projectId) { params.push(Number(req.query.projectId)); where.push(`mv.project_id = $${params.length}`); }
    if (req.query.materialId) { params.push(Number(req.query.materialId)); where.push(`mv.material_id = $${params.length}`); }
    const { rows } = await pool.query(
      `${SELECT} ${where.length ? `WHERE ${where.join(' AND ')}` : ''} ORDER BY mv.created_at DESC LIMIT 200`, params);
    res.json(rows);
  });

  return r;
}
