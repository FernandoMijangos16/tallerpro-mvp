import { Router } from 'express';
import { z } from 'zod';
import { validate, parseId } from '../middleware/validate.js';
import { requireRole, ROLES } from '../middleware/auth.js';
import { withTransaction } from '../db/pool.js';
import { badRequest, conflict, forbidden, notFound } from '../errors.js';
import { notifySafely } from '../services/notifier.js';

const createSchema = z.object({
  toolCode: z.string().trim().min(1, 'Escanea o escribe el código de la herramienta'),
  projectId: z.number().int().positive().optional(),
  dueAt: z.iso.datetime({ offset: true, message: 'Fecha límite inválida (ISO 8601)' }),
  latitude: z.number().min(-90).max(90).optional(),
  longitude: z.number().min(-180).max(180).optional(),
});
const returnSchema = z.object({
  photoBase64: z.string().max(2_800_000, 'La foto es demasiado grande').optional(), // ~2 MB
  note: z.string().trim().max(300).optional(),
});

const LOAN_SELECT = `
  SELECT l.id, l.tool_id AS "toolId", t.name AS "toolName", t.code AS "toolCode",
         l.worker_id AS "workerId", u.name AS "workerName",
         l.project_id AS "projectId", p.name AS "projectName",
         l.taken_at AS "takenAt", l.due_at AS "dueAt", l.returned_at AS "returnedAt",
         l.latitude, l.longitude, l.return_note AS "returnNote",
         (l.return_photo IS NOT NULL) AS "hasPhoto",
         (l.returned_at IS NULL AND l.due_at < now()) AS overdue
  FROM loans l
  JOIN tools t ON t.id = l.tool_id
  JOIN users u ON u.id = l.worker_id
  LEFT JOIN projects p ON p.id = l.project_id`;

export default function loanRoutes({ pool, notifier }) {
  const r = Router();
  const worker = requireRole(ROLES.WORKER);
  const owner = requireRole(ROLES.OWNER);

  const findLoan = async (id) => {
    const { rows } = await pool.query(`${LOAN_SELECT} WHERE l.id = $1`, [id]);
    if (!rows[0]) throw notFound('Préstamo no encontrado');
    return rows[0];
  };

  // Proceso 1 · paso 1-3: el trabajador toma la herramienta
  r.post('/', worker, validate(createSchema), async (req, res) => {
    const { toolCode, projectId, dueAt, latitude, longitude } = req.body;
    if (new Date(dueAt) <= new Date()) throw badRequest('La fecha límite debe ser futura');

    const loanId = await withTransaction(pool, async (db) => {
      // FOR UPDATE bloquea la fila: si dos trabajadores escanean a la vez, el segundo espera y ve LOANED
      const { rows } = await db.query('SELECT id, name, status FROM tools WHERE code = $1 FOR UPDATE', [toolCode]);
      const tool = rows[0];
      if (!tool) throw notFound('No existe una herramienta con ese código');
      if (tool.status !== 'AVAILABLE') {
        throw conflict(tool.status === 'LOANED' ? 'La herramienta ya está prestada' : 'La herramienta está en mantenimiento');
      }
      if (projectId) {
        const p = await db.query('SELECT 1 FROM projects WHERE id = $1 AND active', [projectId]);
        if (!p.rowCount) throw badRequest('La obra no existe o está cerrada');
      }
      const ins = await db.query(
        `INSERT INTO loans (tool_id, worker_id, project_id, due_at, latitude, longitude)
         VALUES ($1, $2, $3, $4, $5, $6) RETURNING id`,
        [tool.id, req.user.id, projectId ?? null, dueAt, latitude ?? null, longitude ?? null],
      );
      await db.query("UPDATE tools SET status = 'LOANED', updated_at = now() WHERE id = $1", [tool.id]);
      return ins.rows[0].id;
    });

    const loan = await findLoan(loanId);
    notifySafely(notifier.toRole(ROLES.OWNER, {
      title: 'Herramienta prestada',
      body: `${loan.workerName} tomó ${loan.toolName}${loan.projectName ? ` para ${loan.projectName}` : ''}`,
      route: `loan/${loan.id}`,
    }));
    res.status(201).json(loan);
  });

  // Proceso 1 · paso 5: devolución con foto de evidencia
  r.post('/:id/return', worker, validate(returnSchema), async (req, res) => {
    const id = parseId(req.params.id);
    await withTransaction(pool, async (db) => {
      const { rows } = await db.query('SELECT worker_id, tool_id, returned_at FROM loans WHERE id = $1 FOR UPDATE', [id]);
      const loan = rows[0];
      if (!loan) throw notFound('Préstamo no encontrado');
      if (loan.worker_id !== req.user.id) throw forbidden('Solo quien tiene el préstamo puede devolverlo');
      if (loan.returned_at) throw conflict('Este préstamo ya fue devuelto');
      const photo = req.body.photoBase64 ? Buffer.from(req.body.photoBase64, 'base64') : null;
      await db.query(
        'UPDATE loans SET returned_at = now(), return_photo = $1, return_note = $2 WHERE id = $3',
        [photo, req.body.note ?? null, id],
      );
      await db.query("UPDATE tools SET status = 'AVAILABLE', updated_at = now() WHERE id = $1", [loan.tool_id]);
    });
    res.json(await findLoan(id));
  });

  r.get('/mine', worker, async (req, res) => {
    const { rows } = await pool.query(
      `${LOAN_SELECT} WHERE l.worker_id = $1 AND l.returned_at IS NULL ORDER BY l.due_at`, [req.user.id]);
    res.json(rows);
  });

  // Panel del dueño: ?status=active (por defecto) | overdue | all. Vencidos primero.
  r.get('/', owner, async (req, res) => {
    const status = req.query.status ?? 'active';
    const where = {
      active: 'l.returned_at IS NULL',
      overdue: 'l.returned_at IS NULL AND l.due_at < now()',
      all: 'true',
    }[status];
    if (!where) throw badRequest('status debe ser active, overdue o all');
    const { rows } = await pool.query(
      `${LOAN_SELECT} WHERE ${where} ORDER BY overdue DESC, l.due_at ASC LIMIT 200`);
    res.json(rows);
  });

  // Detalle (lo abre la notificación). El dueño ve todos; el trabajador solo los suyos.
  r.get('/:id', async (req, res) => {
    const loan = await findLoan(parseId(req.params.id));
    if (req.user.role !== ROLES.OWNER && loan.workerId !== req.user.id) throw forbidden();
    res.json(loan);
  });

  r.get('/:id/photo', owner, async (req, res) => {
    const { rows } = await pool.query('SELECT return_photo FROM loans WHERE id = $1', [parseId(req.params.id)]);
    if (!rows[0]?.return_photo) throw notFound('Este préstamo no tiene foto');
    res.type('image/jpeg').send(rows[0].return_photo);
  });

  return r;
}
