package com.tallerpro.app.data.push

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.tallerpro.app.MainActivity
import com.tallerpro.app.R
import com.tallerpro.app.domain.repository.DeviceRepository
import com.tallerpro.app.domain.repository.SessionRepository
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

const val CHANNEL_ID = "taller_avisos"
const val EXTRA_ROUTE = "route"

/** Token FCM del celular. */
@Singleton
class FcmTokenDataSource @Inject constructor() {
    suspend fun currentToken(): String? = runCatching { FirebaseMessaging.getInstance().token.await() }.getOrNull()
}

/** Crea el canal propio y muestra avisos que, al tocarlos, abren la pantalla indicada en "route". */
@Singleton
class NotificationHelper @Inject constructor(@ApplicationContext private val context: Context) {
    fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(CHANNEL_ID, context.getString(R.string.channel_name), NotificationManager.IMPORTANCE_HIGH)
                .apply { description = context.getString(R.string.channel_description) }
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    @SuppressLint("MissingPermission") // se revisa POST_NOTIFICATIONS justo abajo
    fun show(title: String, body: String, route: String?) {
        val granted = Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        if (!granted) return
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_ROUTE, route)
        }
        val pending = PendingIntent.getActivity(
            context, (route ?: title).hashCode(), intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .setContentIntent(pending)
            .build()
        NotificationManagerCompat.from(context).notify((route ?: title).hashCode(), notification)
    }
}

@AndroidEntryPoint
class TallerMessagingService : FirebaseMessagingService() {
    @Inject lateinit var devices: DeviceRepository
    @Inject lateinit var sessions: SessionRepository
    @Inject lateinit var notifications: NotificationHelper

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** El token cambió: si hay sesión, se vuelve a registrar en la API. */
    override fun onNewToken(token: String) {
        scope.launch { if (sessions.session.first() != null) devices.registerCurrentDevice() }
    }

    /** Con la app abierta el sistema no muestra el aviso: lo mostramos nosotros. */
    override fun onMessageReceived(message: RemoteMessage) {
        val title = message.notification?.title ?: message.data["title"] ?: return
        val body = message.notification?.body ?: message.data["body"].orEmpty()
        notifications.show(title, body, message.data[EXTRA_ROUTE])
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
