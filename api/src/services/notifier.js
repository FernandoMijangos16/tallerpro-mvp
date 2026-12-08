import { initializeApp, getApps, cert } from 'firebase-admin/app';
import { getMessaging } from 'firebase-admin/messaging';

/**
 * Envía notificaciones push a los celulares registrados de un usuario o de un rol.
 * La cuenta de servicio de Firebase vive SOLO aquí, en el servidor (variable FIREBASE_SERVICE_ACCOUNT).
 * Cada aviso lleva data.route (por ejemplo "loan/12") para que la app abra esa pantalla al tocarlo.
 */
export function createNotifier(pool, { serviceAccountJson = process.env.FIREBASE_SERVICE_ACCOUNT, log = console } = {}) {
  let messaging = null;
  if (serviceAccountJson) {
    const credentials = JSON.parse(serviceAccountJson);
    const app = getApps()[0] ?? initializeApp({ credential: cert(credentials) });
    messaging = getMessaging(app);
  } else {
    log.warn('[push] FIREBASE_SERVICE_ACCOUNT no está definido: las notificaciones solo se escriben en el log');
  }

  async function sendToTokens(tokens, { title, body, route }) {
    if (tokens.length === 0) return;
    if (!messaging) {
      log.info(`[push] (simulado) ${title}: ${body} → ${tokens.length} dispositivo(s)`);
      return;
    }
    const res = await messaging.sendEachForMulticast({
      tokens,
      notification: { title, body },
      data: { route: route ?? '' },
      android: { priority: 'high', notification: { channelId: 'taller_avisos' } },
    });
    // Borra tokens que Firebase ya no reconoce (app desinstalada, token rotado)
    const dead = res.responses
      .map((r, i) => (!r.success && ['messaging/registration-token-not-registered', 'messaging/invalid-registration-token'].includes(r.error?.code) ? tokens[i] : null))
      .filter(Boolean);
    if (dead.length) await pool.query('DELETE FROM devices WHERE token = ANY($1)', [dead]);
  }

  return {
    async toUser(userId, message) {
      const { rows } = await pool.query('SELECT token FROM devices WHERE user_id = $1', [userId]);
      await sendToTokens(rows.map((r) => r.token), message);
    },
    async toRole(role, message) {
      const { rows } = await pool.query(
        'SELECT d.token FROM devices d JOIN users u ON u.id = d.user_id WHERE u.role = $1', [role]);
      await sendToTokens(rows.map((r) => r.token), message);
    },
  };
}

// Un push que falla nunca debe tumbar la operación de negocio que ya se guardó.
export function notifySafely(promise) {
  Promise.resolve(promise).catch((err) => console.error('[push] error al enviar', err));
}
