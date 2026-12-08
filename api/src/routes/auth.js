import { Router } from 'express';
import bcrypt from 'bcryptjs';
import { z } from 'zod';
import { validate } from '../middleware/validate.js';
import { signToken, ROLES } from '../middleware/auth.js';
import { conflict, unauthorized } from '../errors.js';

const registerSchema = z.object({
  name: z.string().trim().min(2, 'El nombre es obligatorio'),
  email: z.email('Correo inválido').trim().toLowerCase(),
  phone: z.string().trim().min(10, 'Teléfono de al menos 10 dígitos').optional(),
  password: z.string().min(8, 'La contraseña debe tener al menos 8 caracteres'),
});
const loginSchema = z.object({
  email: z.email('Correo inválido').trim().toLowerCase(),
  password: z.string().min(1, 'La contraseña es obligatoria'),
});

const publicUser = (u) => ({ id: u.id, name: u.name, email: u.email, phone: u.phone, role: u.role });

export default function authRoutes({ pool, jwtSecret }) {
  const r = Router();

  // Quien se registra desde la app siempre es TRABAJADOR. El dueño se crea con la semilla.
  r.post('/register', validate(registerSchema), async (req, res) => {
    const { name, email, phone, password } = req.body;
    const exists = await pool.query('SELECT 1 FROM users WHERE email = $1', [email]);
    if (exists.rowCount) throw conflict('Ese correo ya está registrado');
    const hash = await bcrypt.hash(password, 10);
    const { rows } = await pool.query(
      `INSERT INTO users (name, email, phone, password_hash, role) VALUES ($1, $2, $3, $4, $5)
       RETURNING id, name, email, phone, role`,
      [name, email, phone ?? null, hash, ROLES.WORKER],
    );
    const user = rows[0];
    res.status(201).json({ token: signToken(user, jwtSecret), user: publicUser(user) });
  });

  r.post('/login', validate(loginSchema), async (req, res) => {
    const { email, password } = req.body;
    const { rows } = await pool.query('SELECT * FROM users WHERE email = $1', [email]);
    const user = rows[0];
    if (!user || !(await bcrypt.compare(password, user.password_hash))) {
      throw unauthorized('Correo o contraseña incorrectos');
    }
    res.json({ token: signToken(user, jwtSecret), user: publicUser(user) });
  });

  return r;
}
