// Pruebas de integración contra un PostgreSQL de prueba.
// Ejecutar: TEST_DATABASE_URL=postgres://postgres@localhost:5432/tallerpro_test npm test
import { test, before, after } from 'node:test';
import assert from 'node:assert/strict';
import request from 'supertest';
import bcrypt from 'bcryptjs';
import { createPool } from '../src/db/pool.js';
import { migrate } from '../src/db/migrate.js';
import { createApp } from '../src/app.js';
import { notifyOverdueLoans } from '../src/jobs/overdue.js';

const url = process.env.TEST_DATABASE_URL ?? 'postgres://postgres@localhost:5433/tallerpro_test';
const pool = createPool(url);

// Notificador falso: guarda los avisos en lugar de mandarlos a Firebase
const sent = [];
const fakeNotifier = {
  toUser: async (userId, msg) => { sent.push({ to: `user:${userId}`, ...msg }); },
  toRole: async (role, msg) => { sent.push({ to: `role:${role}`, ...msg }); },
};
const app = createApp({ pool, notifier: fakeNotifier, jwtSecret: 'secreto-de-prueba' });
const flush = () => new Promise((r) => setImmediate(r)); // deja correr los push "fire and forget"

let ownerToken, workerToken, worker2Token, workerId;
let projectId, materialId;

before(async () => {
  await pool.query('DROP SCHEMA public CASCADE; CREATE SCHEMA public;');
  await migrate(pool);
  await pool.query(
    "INSERT INTO users (name, email, password_hash, role) VALUES ('Dueño', 'dueno@test.mx', $1, 'OWNER')",
    [await bcrypt.hash('Cambiar123', 4)]);
  const p = await pool.query("INSERT INTO projects (name) VALUES ('Cocina Centro') RETURNING id");
  projectId = p.rows[0].id;
  await pool.query("INSERT INTO tools (name, code) VALUES ('Taladro', 'TP-0001'), ('Sierra', 'TP-0002')");
  const m = await pool.query(
    "INSERT INTO materials (name, unit, stock, min_stock, unit_cost) VALUES ('Tornillo', 'pieza', 100, 50, 2) RETURNING id");
  materialId = m.rows[0].id;
});
after(() => pool.end());

const auth = (t) => ({ Authorization: `Bearer ${t}` });
const tomorrow = () => new Date(Date.now() + 864e5).toISOString();

test('registro valida datos y crea siempre un trabajador', async () => {
  const bad = await request(app).post('/auth/register').send({ name: 'J', email: 'no-es-correo', password: '123' });
  assert.equal(bad.status, 400);
  assert.ok(bad.body.error.details.length >= 2);

  const ok = await request(app).post('/auth/register')
    .send({ name: 'Juan', email: 'JUAN@test.mx', password: 'Secreta123', role: 'OWNER' });
  assert.equal(ok.status, 201);
  assert.equal(ok.body.user.role, 'WORKER'); // aunque intente mandar role
  assert.equal(ok.body.user.email, 'juan@test.mx');
  workerToken = ok.body.token;
  workerId = ok.body.user.id;

  const dup = await request(app).post('/auth/register').send({ name: 'Juan', email: 'juan@test.mx', password: 'Secreta123' });
  assert.equal(dup.status, 409);

  const w2 = await request(app).post('/auth/register').send({ name: 'Pedro', email: 'pedro@test.mx', password: 'Secreta123' });
  worker2Token = w2.body.token;
});

test('login: credenciales malas 401, buenas devuelven token y rol', async () => {
  const bad = await request(app).post('/auth/login').send({ email: 'dueno@test.mx', password: 'otra' });
  assert.equal(bad.status, 401);
  assert.equal(bad.body.error.code, 'UNAUTHORIZED');
  const ok = await request(app).post('/auth/login').send({ email: 'dueno@test.mx', password: 'Cambiar123' });
  assert.equal(ok.status, 200);
  assert.equal(ok.body.user.role, 'OWNER');
  ownerToken = ok.body.token;
});

test('sin token 401, token falso 401, rol equivocado 403', async () => {
  assert.equal((await request(app).get('/users/me')).status, 401);
  assert.equal((await request(app).get('/users/me').set(auth('basura'))).status, 401);
  assert.equal((await request(app).post('/tools').set(auth(workerToken)).send({ name: 'X' })).status, 403);
  assert.equal((await request(app).get('/loans').set(auth(workerToken))).status, 403);
  assert.equal((await request(app).post('/loans').set(auth(ownerToken)).send({ toolCode: 'TP-0001', dueAt: tomorrow() })).status, 403);
  const me = await request(app).get('/users/me').set(auth(workerToken));
  assert.equal(me.status, 200);
  assert.equal(me.body.name, 'Juan');
});

test('contacto y dispositivos', async () => {
  const c = await request(app).post('/contact').set(auth(workerToken)).send({ subject: 'Hola', message: 'Necesito ayuda con la app' });
  assert.equal(c.status, 201);
  const info = await request(app).get('/contact/info').set(auth(workerToken));
  assert.ok(info.body.whatsapp);
  const d = await request(app).post('/devices').set(auth(ownerToken)).send({ token: 'token-fcm-del-dueno-123' });
  assert.equal(d.status, 201);
  assert.equal((await request(app).delete('/devices/token-fcm-del-dueno-123').set(auth(ownerToken))).status, 204);
});

test('proceso 1: tomar, no se puede tomar dos veces, devolver solo el dueño del préstamo', async () => {
  sent.length = 0;
  const loan = await request(app).post('/loans').set(auth(workerToken))
    .send({ toolCode: 'TP-0001', projectId, dueAt: tomorrow(), latitude: 16.75, longitude: -93.12 });
  assert.equal(loan.status, 201);
  assert.equal(loan.body.toolName, 'Taladro');
  assert.equal(loan.body.projectName, 'Cocina Centro');
  await flush();
  assert.ok(sent.some((m) => m.to === 'role:OWNER' && m.route === `loan/${loan.body.id}`));

  const tool = await request(app).get('/tools/code/TP-0001').set(auth(workerToken));
  assert.equal(tool.body.status, 'LOANED');
  assert.equal(tool.body.holderName, 'Juan');

  const again = await request(app).post('/loans').set(auth(worker2Token)).send({ toolCode: 'TP-0001', dueAt: tomorrow() });
  assert.equal(again.status, 409);

  const past = await request(app).post('/loans').set(auth(workerToken))
    .send({ toolCode: 'TP-0002', dueAt: new Date(Date.now() - 1000).toISOString() });
  assert.equal(past.status, 400);

  const mine = await request(app).get('/loans/mine').set(auth(workerToken));
  assert.equal(mine.body.length, 1);

  const other = await request(app).post(`/loans/${loan.body.id}/return`).set(auth(worker2Token)).send({});
  assert.equal(other.status, 403);
  assert.equal((await request(app).delete(`/tools/${loan.body.toolId}`).set(auth(ownerToken))).status, 409);

  const back = await request(app).post(`/loans/${loan.body.id}/return`).set(auth(workerToken))
    .send({ photoBase64: Buffer.from('foto-falsa').toString('base64'), note: 'Sin daños' });
  assert.equal(back.status, 200);
  assert.ok(back.body.returnedAt);
  assert.equal(back.body.hasPhoto, true);
  assert.equal((await request(app).post(`/loans/${loan.body.id}/return`).set(auth(workerToken)).send({})).status, 409);
  const after = await request(app).get('/tools/code/TP-0001').set(auth(workerToken));
  assert.equal(after.body.status, 'AVAILABLE');
});

test('proceso 1: el job avisa una sola vez de los préstamos vencidos', async () => {
  const loan = await request(app).post('/loans').set(auth(workerToken)).send({ toolCode: 'TP-0002', dueAt: tomorrow() });
  await pool.query("UPDATE loans SET due_at = now() - interval '1 hour' WHERE id = $1", [loan.body.id]);
  sent.length = 0;
  assert.equal(await notifyOverdueLoans(pool, fakeNotifier), 1);
  assert.ok(sent.some((m) => m.to === `user:${workerId}` && m.title === 'Préstamo vencido'));
  assert.ok(sent.some((m) => m.to === 'role:OWNER'));
  assert.equal(await notifyOverdueLoans(pool, fakeNotifier), 0);

  const list = await request(app).get('/loans?status=overdue').set(auth(ownerToken));
  assert.equal(list.body.length, 1);
  assert.equal(list.body[0].overdue, true);
});

test('proceso 2: salidas, entradas, stock insuficiente y aviso de stock bajo', async () => {
  sent.length = 0;
  const noProject = await request(app).post('/movements').set(auth(workerToken))
    .send({ materialId, type: 'OUT', quantity: 5 });
  assert.equal(noProject.status, 400);

  const inByWorker = await request(app).post('/movements').set(auth(workerToken))
    .send({ materialId, type: 'IN', quantity: 5 });
  assert.equal(inByWorker.status, 403);

  const out = await request(app).post('/movements').set(auth(workerToken))
    .send({ materialId, type: 'OUT', quantity: 60, projectId, note: '60 tornillos para Cocina Centro' });
  assert.equal(out.status, 201);
  assert.equal(out.body.stockAfter, 40);
  await flush();
  assert.ok(sent.some((m) => m.title === 'Stock bajo' && m.to === 'role:OWNER'));

  sent.length = 0;
  await request(app).post('/movements').set(auth(workerToken)).send({ materialId, type: 'OUT', quantity: 10, projectId });
  await flush();
  assert.equal(sent.length, 0); // ya estaba bajo: no repite el aviso

  const tooMuch = await request(app).post('/movements').set(auth(workerToken))
    .send({ materialId, type: 'OUT', quantity: 999, projectId });
  assert.equal(tooMuch.status, 409);

  const inn = await request(app).post('/movements').set(auth(ownerToken)).send({ materialId, type: 'IN', quantity: 100 });
  assert.equal(inn.body.stockAfter, 130);

  const cost = await request(app).get(`/projects/${projectId}/cost`).set(auth(ownerToken));
  assert.equal(cost.status, 200);
  assert.equal(cost.body.total, 140); // 70 piezas × $2

  const mat = await request(app).get(`/materials/${materialId}`).set(auth(workerToken));
  assert.equal(mat.body.stock, 130);
  assert.equal(mat.body.lowStock, false);
});

test('proceso 3: solicitud, rechazo sin motivo, aprobación y aviso al trabajador', async () => {
  sent.length = 0;
  const req1 = await request(app).post('/requests').set(auth(workerToken))
    .send({ description: 'Hoja MDF 15 mm', quantity: 3, projectId, reason: 'Se acabó' });
  assert.equal(req1.status, 201);
  assert.equal(req1.body.status, 'PENDING');
  await flush();
  assert.ok(sent.some((m) => m.title === 'Nueva solicitud de compra'));

  assert.equal((await request(app).post(`/requests/${req1.body.id}/approve`).set(auth(workerToken))).status, 403);
  const noReason = await request(app).post(`/requests/${req1.body.id}/reject`).set(auth(ownerToken)).send({});
  assert.equal(noReason.status, 400);

  sent.length = 0;
  const ok = await request(app).post(`/requests/${req1.body.id}/approve`).set(auth(ownerToken));
  assert.equal(ok.status, 200);
  assert.equal(ok.body.status, 'APPROVED');
  await flush();
  assert.ok(sent.some((m) => m.to === `user:${workerId}` && m.route === `request/${req1.body.id}`));

  assert.equal((await request(app).post(`/requests/${req1.body.id}/approve`).set(auth(ownerToken))).status, 409);

  const req2 = await request(app).post('/requests').set(auth(workerToken)).send({ description: 'Lija', quantity: 10 });
  const rej = await request(app).post(`/requests/${req2.body.id}/reject`).set(auth(ownerToken)).send({ reason: 'Hay en bodega' });
  assert.equal(rej.body.status, 'REJECTED');
  assert.equal(rej.body.rejectReason, 'Hay en bodega');

  const other = await request(app).get(`/requests/${req2.body.id}`).set(auth(worker2Token));
  assert.equal(other.status, 403);
  const pending = await request(app).get('/requests').set(auth(ownerToken));
  assert.equal(pending.body.length, 0);
});

test('CRUD del dueño y documentación', async () => {
  const t = await request(app).post('/tools').set(auth(ownerToken)).send({ name: 'Cepillo' });
  assert.equal(t.status, 201);
  assert.match(t.body.code, /^TP-/);
  const upd = await request(app).put(`/tools/${t.body.id}`).set(auth(ownerToken)).send({ status: 'MAINTENANCE' });
  assert.equal(upd.body.status, 'MAINTENANCE');
  assert.equal((await request(app).delete(`/tools/${t.body.id}`).set(auth(ownerToken))).status, 204);
  assert.equal((await request(app).get(`/tools/${t.body.id}`).set(auth(ownerToken))).status, 404);

  const p = await request(app).post('/projects').set(auth(ownerToken)).send({ name: 'Closet Norte' });
  assert.equal(p.status, 201);
  assert.equal((await request(app).delete(`/projects/${p.body.id}`).set(auth(ownerToken))).status, 204);
  const active = await request(app).get('/projects').set(auth(workerToken));
  assert.ok(!active.body.some((x) => x.id === p.body.id));

  assert.equal((await request(app).delete(`/materials/${materialId}`).set(auth(ownerToken))).status, 409); // tiene movimientos

  const docs = await request(app).get('/openapi.json');
  assert.equal(docs.status, 200);
  assert.ok(docs.body.paths['/loans']);
  assert.equal((await request(app).get('/no-existe')).status, 404);
});
