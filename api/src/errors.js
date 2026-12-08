// Error con código HTTP. Todas las respuestas de error tienen la forma { error: { code, message, details? } }.
export class HttpError extends Error {
  constructor(status, code, message, details) {
    super(message);
    this.status = status;
    this.code = code;
    this.details = details;
  }
}

export const badRequest = (msg, details) => new HttpError(400, 'BAD_REQUEST', msg, details);
export const unauthorized = (msg = 'Sesión inválida o expirada') => new HttpError(401, 'UNAUTHORIZED', msg);
export const forbidden = (msg = 'Tu rol no tiene permiso para esta acción') => new HttpError(403, 'FORBIDDEN', msg);
export const notFound = (msg = 'No encontrado') => new HttpError(404, 'NOT_FOUND', msg);
export const conflict = (msg) => new HttpError(409, 'CONFLICT', msg);

export function errorHandler(err, req, res, _next) {
  if (err instanceof HttpError) {
    return res.status(err.status).json({ error: { code: err.code, message: err.message, details: err.details } });
  }
  if (err?.type === 'entity.parse.failed') {
    return res.status(400).json({ error: { code: 'BAD_REQUEST', message: 'JSON inválido' } });
  }
  if (err?.type === 'entity.too.large') {
    return res.status(413).json({ error: { code: 'PAYLOAD_TOO_LARGE', message: 'El cuerpo es demasiado grande' } });
  }
  // Errores de PostgreSQL que son culpa del cliente
  if (err?.code === '23505') {
    return res.status(409).json({ error: { code: 'CONFLICT', message: 'Ya existe un registro con ese valor' } });
  }
  if (err?.code === '23503') {
    return res.status(409).json({ error: { code: 'CONFLICT', message: 'El registro está en uso o hace referencia a algo que no existe' } });
  }
  console.error(err);
  res.status(500).json({ error: { code: 'INTERNAL', message: 'Error interno del servidor' } });
}
