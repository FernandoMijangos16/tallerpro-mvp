package com.tallerpro.app.data.local.session

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.tallerpro.app.domain.model.Role
import com.tallerpro.app.domain.model.Session
import com.tallerpro.app.domain.model.User
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/** Guarda token y datos del usuario en DataStore. Solo la usa la capa data (detrás de SessionRepository). */
@Singleton
class SessionLocalDataSource @Inject constructor(private val store: DataStore<Preferences>) {
    private object Keys {
        val token = stringPreferencesKey("token")
        val id = intPreferencesKey("user_id")
        val name = stringPreferencesKey("user_name")
        val email = stringPreferencesKey("user_email")
        val phone = stringPreferencesKey("user_phone")
        val role = stringPreferencesKey("user_role")
        val fcm = stringPreferencesKey("fcm_token")
    }

    val session: Flow<Session?> = store.data.map { p ->
        val token = p[Keys.token] ?: return@map null
        val role = p[Keys.role]?.let { runCatching { Role.valueOf(it) }.getOrNull() } ?: return@map null
        Session(token, User(p[Keys.id] ?: 0, p[Keys.name].orEmpty(), p[Keys.email].orEmpty(), p[Keys.phone], role))
    }

    suspend fun currentToken(): String? = store.data.first()[Keys.token]

    suspend fun save(session: Session) {
        store.edit { p ->
            p[Keys.token] = session.token
            p[Keys.id] = session.user.id
            p[Keys.name] = session.user.name
            p[Keys.email] = session.user.email
            val phone = session.user.phone
            if (phone != null) p[Keys.phone] = phone else p.remove(Keys.phone)
            p[Keys.role] = session.user.role.name
        }
    }

    suspend fun clear() {
        store.edit { p ->
            p.remove(Keys.token); p.remove(Keys.id); p.remove(Keys.name)
            p.remove(Keys.email); p.remove(Keys.phone); p.remove(Keys.role)
        }
    }

    suspend fun lastFcmToken(): String? = store.data.first()[Keys.fcm]
    suspend fun saveFcmToken(token: String?) {
        store.edit { p -> if (token == null) p.remove(Keys.fcm) else p[Keys.fcm] = token }
    }
}
