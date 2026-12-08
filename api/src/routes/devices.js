import { Router } from 'express';
import { z } from 'zod';
import { validate } from '../middleware/validate.js';

const schema = z.object({
  token: z.string().min(10, 'Token FCM inválido'),
  platform: z.enum(['android', 'ios', 'web']).default('android'),
});

export default function deviceRoutes({ pool }) {
  const r = Router();

  // Se llama al iniciar sesión. Si el token ya era de otro usuario (celular compartido), pasa al actual.
  r.post('/', validate(schema), async (req, res) => {
    const { rows } = await pool.query(
      `INSERT INTO devices (user_id, token, platform) VALUES ($1, $2, $3)
       ON CONFLICT (token) DO UPDATE SET user_id = EXCLUDED.user_id, platform = EXCLUDED.platform
       RETURNING id, token, platform`,
      [req.user.id, req.body.token, req.body.platform],
    );
    res.status(201).json(rows[0]);
  });

  // Se llama al cerrar sesión: el celular deja de recibir avisos de esta cuenta.
  r.delete('/:token', async (req, res) => {
    await pool.query('DELETE FROM devices WHERE token = $1 AND user_id = $2', [req.params.token, req.user.id]);
    res.status(204).end();
  });

  return r;
}
