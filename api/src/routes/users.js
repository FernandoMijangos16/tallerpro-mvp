import { Router } from 'express';
import { z } from 'zod';
import { validate } from '../middleware/validate.js';
import { notFound } from '../errors.js';

const patchSchema = z.object({
  name: z.string().trim().min(2).optional(),
  phone: z.string().trim().min(10).optional(),
});

export default function userRoutes({ pool }) {
  const r = Router();
  const select = 'SELECT id, name, email, phone, role, created_at AS "createdAt" FROM users WHERE id = $1';

  r.get('/me', async (req, res) => {
    const { rows } = await pool.query(select, [req.user.id]);
    if (!rows[0]) throw notFound('Usuario no encontrado');
    res.json(rows[0]);
  });

  r.patch('/me', validate(patchSchema), async (req, res) => {
    const { name, phone } = req.body;
    await pool.query(
      'UPDATE users SET name = COALESCE($1, name), phone = COALESCE($2, phone) WHERE id = $3',
      [name ?? null, phone ?? null, req.user.id],
    );
    const { rows } = await pool.query(select, [req.user.id]);
    res.json(rows[0]);
  });

  return r;
}
