import { badRequest } from '../errors.js';

// Valida req.body con un esquema de zod y deja el resultado limpio en req.body.
export const validate = (schema) => (req, _res, next) => {
  const result = schema.safeParse(req.body ?? {});
  if (!result.success) {
    const details = result.error.issues.map((i) => ({ field: i.path.join('.'), message: i.message }));
    return next(badRequest('Datos inválidos', details));
  }
  req.body = result.data;
  next();
};

export const parseId = (value) => {
  const id = Number(value);
  if (!Number.isInteger(id) || id <= 0) throw badRequest('Id inválido');
  return id;
};
