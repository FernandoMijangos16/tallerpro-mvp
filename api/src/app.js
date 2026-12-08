import express from 'express';
import cors from 'cors';
import helmet from 'helmet';
import { readFileSync } from 'node:fs';
import YAML from 'yaml';
import swaggerUi from 'swagger-ui-express';
import { requireAuth } from './middleware/auth.js';
import { errorHandler, notFound } from './errors.js';
import authRoutes from './routes/auth.js';
import userRoutes from './routes/users.js';
import contactRoutes from './routes/contact.js';
import deviceRoutes from './routes/devices.js';
import toolRoutes from './routes/tools.js';
import loanRoutes from './routes/loans.js';
import projectRoutes from './routes/projects.js';
import materialRoutes from './routes/materials.js';
import movementRoutes from './routes/movements.js';
import requestRoutes from './routes/requests.js';

/** Crea la app de Express. Recibe sus dependencias (BD y notificador) para poder probarla con fakes. */
export function createApp({ pool, notifier, jwtSecret = process.env.JWT_SECRET }) {
  if (!jwtSecret) throw new Error('Falta JWT_SECRET');
  const app = express();
  const deps = { pool, notifier, jwtSecret };
  const auth = requireAuth(jwtSecret);

  app.set('trust proxy', 1); // detrás del proxy HTTPS de Render/Railway
  app.use(helmet());
  app.use(cors());
  app.use(express.json({ limit: '3mb' }));

  app.get('/health', (_req, res) => res.json({ status: 'ok' }));
  const openapi = YAML.parse(readFileSync(new URL('./docs/openapi.yaml', import.meta.url), 'utf8'));
  app.get('/openapi.json', (_req, res) => res.json(openapi));
  app.use('/docs', swaggerUi.serve, swaggerUi.setup(openapi));

  app.use('/auth', authRoutes(deps));
  app.use('/users', auth, userRoutes(deps));
  app.use('/contact', auth, contactRoutes(deps));
  app.use('/devices', auth, deviceRoutes(deps));
  app.use('/tools', auth, toolRoutes(deps));
  app.use('/loans', auth, loanRoutes(deps));
  app.use('/projects', auth, projectRoutes(deps));
  app.use('/materials', auth, materialRoutes(deps));
  app.use('/movements', auth, movementRoutes(deps));
  app.use('/requests', auth, requestRoutes(deps));

  app.use((_req, _res, next) => next(notFound('Ruta no encontrada')));
  app.use(errorHandler);
  return app;
}
