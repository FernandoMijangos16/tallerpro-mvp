import { Router } from 'express';
import { z } from 'zod';
import { validate, parseId } from '../middleware/validate.js';
import { requireRole, ROLES } from '../middleware/auth.js';
import { withTransaction } from '../db/pool.js';
import { conflict, forbidden, notFound } from '../errors.js';
import { notifySafely } from '../services/notifier.js';

const createSchema = z.object({
  materialId: z.number().int().positive().optional(),
  projectId: z.number().int().positive().optional(),
  description: z.string().trim().min(3, 'Describe qué se necesita'),
  quantity: z.number().positive(),
  reason: z.string().trim().max(300).optional(),
});
const rejectSchema = z.object({
  reason: z.string().trim().min(3, 'Indica el motivo del rechazo'),
});

const SELECT = `
  SELECT r.id, r.description, r.quantity, r.reason, r.status, r.reject_reason AS "rejectReason",
         r.created_at AS "createdAt", r.reviewed_at AS "reviewedAt",
         r.requester_id AS "requesterId", u.name AS "requesterName",
         r.material_id AS "materialId", m.name AS "materialName",
         r.project_id AS "projectId", p.name AS "projectName",
         rv.name AS "reviewerName"
  FROM purchase_requests r
  JOIN users u ON u.id = r.requester_id
  LEFT JOIN materials m ON m.id = r.material_id
  LEFT JOIN projects p ON p.id = r.project_id
  LEFT JOIN users rv ON rv.id = r.reviewer_id`;

export default function requestRoutes({ pool, notifier }) {
  const r = Router();
  const worker = requireRole(ROLES.WORKER);
  const owner = requireRole(ROLES.OWNER);

  const findOne = async (id) => {
    const { rows } = await pool.query(`${SELECT} WHERE r.id = $1`, [id]);
    if (!rows[0]) throw notFound('Solicitud no encontrada');
    return rows[0];
  };

  // Proceso 3 · paso 1-2
  r.post('/', worker, validate(createSchema), async (req, res) => {
    const b = req.body;
    const { rows } = await pool.query(
      `INSERT INTO purchase_requests (requester_id, material_id, project_id, description, quantity, reason)
       VALUES ($1, $2, $3, $4, $5, $6) RETURNING id`,
      [req.user.id, b.materialId ?? null, b.projectId ?? null, b.description, b.quantity, b.reason ?? null]);
    const request = await findOne(rows[0].id);
    notifySafely(notifier.toRole(ROLES.OWNER, {
      title: 'Nueva solicitud de compra',
      body: `${request.requesterName} pide ${request.quantity} × ${request.description}`,
      route: `request/${request.id}`,
    }));
    res.status(201).json(request);
  });

  r.get('/mine', worker, async (req, res) => {
    const { rows } = await pool.query(`${SELECT} WHERE r.requester_id = $1 ORDER BY r.created_at DESC`, [req.user.id]);
    res.json(rows);
  });

  // Dueño: ?status=PENDING (por defecto) | APPROVED | REJECTED | ALL
  r.get('/', owner, async (req, res) => {
    const status = String(req.query.status ?? 'PENDING').toUpperCase();
    const { rows } = status === 'ALL'
      ? await pool.query(`${SELECT} ORDER BY r.created_at DESC LIMIT 200`)
      : await pool.query(`${SELECT} WHERE r.status = $1 ORDER BY r.created_at DESC LIMIT 200`, [status]);
    res.json(rows);
  });

  r.get('/:id', async (req, res) => {
    const request = await findOne(parseId(req.params.id));
    if (req.user.role !== ROLES.OWNER && request.requesterId !== req.user.id) throw forbidden();
    res.json(request);
  });

  // Proceso 3 · pasos 3-5: el dueño resuelve y el trabajador recibe el push
  const resolve = (status) => async (req, res) => {
    const id = parseId(req.params.id);
    await withTransaction(pool, async (db) => {
      const { rows } = await db.query('SELECT status FROM purchase_requests WHERE id = $1 FOR UPDATE', [id]);
      if (!rows[0]) throw notFound('Solicitud no encontrada');
      if (rows[0].status !== 'PENDING') throw conflict('La solicitud ya fue resuelta');
      await db.query(
        `UPDATE purchase_requests SET status = $1, reviewer_id = $2, reject_reason = $3, reviewed_at = now()
         WHERE id = $4`,
        [status, req.user.id, status === 'REJECTED' ? req.body.reason : null, id]);
    });
    const request = await findOne(id);
    notifySafely(notifier.toUser(request.requesterId, {
      title: status === 'APPROVED' ? 'Solicitud aprobada' : 'Solicitud rechazada',
      body: status === 'APPROVED'
        ? `Se comprará: ${request.quantity} × ${request.description}`
        : `${request.description}: ${request.rejectReason}`,
      route: `request/${request.id}`,
    }));
    res.json(request);
  };

  r.post('/:id/approve', owner, resolve('APPROVED'));
  r.post('/:id/reject', owner, validate(rejectSchema), resolve('REJECTED'));

  return r;
}
