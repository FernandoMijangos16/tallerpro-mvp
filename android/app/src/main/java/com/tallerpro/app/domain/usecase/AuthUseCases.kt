package com.tallerpro.app.domain.usecase

import com.tallerpro.app.domain.model.Outcome
import com.tallerpro.app.domain.model.Session
import com.tallerpro.app.domain.model.onSuccess
import com.tallerpro.app.domain.repository.AuthRepository
import com.tallerpro.app.domain.repository.DeviceRepository
import com.tallerpro.app.domain.repository.SessionRepository
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

class ObserveSessionUseCase @Inject constructor(private val sessions: SessionRepository) {
    operator fun invoke(): Flow<Session?> = sessions.session
}

/** Inicia sesión, guarda la sesión y registra el celular para recibir push. */
class LoginUseCase @Inject constructor(
    private val auth: AuthRepository,
    private val sessions: SessionRepository,
    private val devices: DeviceRepository,
) {
    suspend operator fun invoke(email: String, password: String): Outcome<Session> =
        auth.login(email.trim().lowercase(), password).onSuccess {
            sessions.save(it)
            devices.registerCurrentDevice() // si falla, la sesión sigue: los push no bloquean el login
        }
}

class RegisterUseCase @Inject constructor(
    private val auth: AuthRepository,
    private val sessions: SessionRepository,
    private val devices: DeviceRepository,
) {
    suspend operator fun invoke(name: String, email: String, phone: String?, password: String): Outcome<Session> =
        auth.register(name.trim(), email.trim().lowercase(), phone?.trim()?.ifBlank { null }, password).onSuccess {
            sessions.save(it)
            devices.registerCurrentDevice()
        }
}

/** Desasocia el celular en la API y borra la sesión local. */
class LogoutUseCase @Inject constructor(
    private val sessions: SessionRepository,
    private val devices: DeviceRepository,
) {
    suspend operator fun invoke() {
        devices.unregisterCurrentDevice()
        sessions.clear()
    }
}
