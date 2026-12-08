import jwt from 'jsonwebtoken';
import { unauthorized, forbidden } from '../errors.js';

export const ROLES = { OWNER: 'OWNER', WORKER: 'WORKER' };

export function signToken(user, secret = process.env.JWT_SECRET) {
  return jwt.sign({ sub: user.id, role: user.role, name: user.name }, secret, { expiresIn: '7d' });
}

// Exige "Authorization: Bearer <token>". Sin token o con token inválido → 401.
export const requireAuth = (secret = process.env.JWT_SECRET) => (req, _res, next) => {
  const header = req.get('authorization') ?? '';
  const [scheme, token] = header.split(' ');
  if (scheme !== 'Bearer' || !token) return next(unauthorized('Falta el token'));
  try {
    const payload = jwt.verify(token, secret);
    req.user = { id: Number(payload.sub), role: payload.role, name: payload.name };
    next();
  } catch {
    next(unauthorized());
  }
};

// Autorización por rol en el servidor: rol incorrecto → 403.
export const requireRole = (...roles) => (req, _res, next) =>
  roles.includes(req.user?.role) ? next() : next(forbidden());
