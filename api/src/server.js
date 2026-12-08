import 'dotenv/config';
import { createPool } from './db/pool.js';
import { migrate } from './db/migrate.js';
import { createNotifier } from './services/notifier.js';
import { createApp } from './app.js';
import { startOverdueJob } from './jobs/overdue.js';

const pool = createPool();
await migrate(pool);
const notifier = createNotifier(pool);
const app = createApp({ pool, notifier });
startOverdueJob(pool, notifier);

const port = Number(process.env.PORT ?? 3000);
app.listen(port, () => console.log(`TallerPro API escuchando en :${port} · docs en /docs`));
