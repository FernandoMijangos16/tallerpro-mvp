import { Router } from 'express';
import { z } from 'zod';
import { validate } from '../middleware/validate.js';

const schema = z.object({
  subject: z.string().trim().min(3, 'Escribe un asunto'),
  message: z.string().trim().min(10, 'El mensaje debe tener al menos 10 caracteres'),
});

export default function contactRoutes({ pool }) {
  const r = Router();

  // Datos para que la app abra teléfono, correo y WhatsApp con Intents
  r.get('/info', (_req, res) => {
    res.json({
      phone: process.env.CONTACT_PHONE ?? '+529610000000',
      email: process.env.CONTACT_EMAIL ?? 'contacto@tallerpro.mx',
      whatsapp: process.env.CONTACT_WHATSAPP ?? '529610000000',
    });
  });

  r.post('/', validate(schema), async (req, res) => {
    const { rows } = await pool.query(
      `INSERT INTO contact_messages (user_id, subject, message) VALUES ($1, $2, $3)
       RETURNING id, subject, message, created_at AS "createdAt"`,
      [req.user.id, req.body.subject, req.body.message],
    );
    res.status(201).json(rows[0]);
  });

  return r;
}
