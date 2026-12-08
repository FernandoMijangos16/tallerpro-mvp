import { ROLES } from '../middleware/auth.js';

/**
 * Busca préstamos vencidos que aún no se avisaron, avisa al trabajador y al dueño,
 * y los marca para no repetir el aviso. Devuelve cuántos encontró.
 */
export async function notifyOverdueLoans(pool, notifier) {
  const { rows } = await pool.query(`
    UPDATE loans l SET overdue_notified = true
    FROM tools t, users u
    WHERE l.tool_id = t.id AND l.worker_id = u.id
      AND l.returned_at IS NULL AND l.due_at < now() AND NOT l.overdue_notified
    RETURNING l.id, l.worker_id AS "workerId", t.name AS "toolName", u.name AS "workerName"`);
  for (const loan of rows) {
    await notifier.toUser(loan.workerId, {
      title: 'Préstamo vencido',
      body: `Debes devolver ${loan.toolName}`,
      route: `loan/${loan.id}`,
    });
    await notifier.toRole(ROLES.OWNER, {
      title: 'Préstamo vencido',
      body: `${loan.workerName} no ha devuelto ${loan.toolName}`,
      route: `loan/${loan.id}`,
    });
  }
  return rows.length;
}

export function startOverdueJob(pool, notifier, everyMs = 15 * 60 * 1000) {
  const run = () => notifyOverdueLoans(pool, notifier).catch((e) => console.error('[job] vencidos', e));
  run();
  return setInterval(run, everyMs);
}
