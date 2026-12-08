package com.tallerpro.app.data.repository

import com.tallerpro.app.data.local.session.SessionLocalDataSource
import com.tallerpro.app.data.mapper.toDomain
import com.tallerpro.app.data.push.FcmTokenDataSource
import com.tallerpro.app.data.remote.TallerApi
import com.tallerpro.app.data.remote.dto.*
import com.tallerpro.app.data.remote.safeApiCall
import com.tallerpro.app.domain.model.*
import com.tallerpro.app.domain.repository.*
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.json.Json
import javax.inject.Inject

class SessionRepositoryImpl @Inject constructor(private val local: SessionLocalDataSource) : SessionRepository {
    override val session: Flow<Session?> = local.session
    override suspend fun save(session: Session) = local.save(session)
    override suspend fun clear() = local.clear()
}

class AuthRepositoryImpl @Inject constructor(private val api: TallerApi, private val json: Json) : AuthRepository {
    override suspend fun login(email: String, password: String) =
        safeApiCall(json) { api.login(LoginRequestDto(email, password)).toDomain() }

    override suspend fun register(name: String, email: String, phone: String?, password: String) =
        safeApiCall(json) { api.register(RegisterRequestDto(name, email, phone, password)).toDomain() }
}

class DeviceRepositoryImpl @Inject constructor(
    private val api: TallerApi,
    private val json: Json,
    private val fcm: FcmTokenDataSource,
    private val local: SessionLocalDataSource,
) : DeviceRepository {
    override suspend fun registerCurrentDevice(): Outcome<Unit> {
        val token = fcm.currentToken() ?: return Outcome.Failure(DataError.Hardware("No se obtuvo el token de notificaciones"))
        return safeApiCall(json) { api.registerDevice(DeviceRequestDto(token)) }
            .also { if (it is Outcome.Success) local.saveFcmToken(token) }
    }

    override suspend fun unregisterCurrentDevice(): Outcome<Unit> {
        val token = local.lastFcmToken() ?: fcm.currentToken() ?: return Outcome.Success(Unit)
        return safeApiCall(json) { api.unregisterDevice(token) }.also { local.saveFcmToken(null) }
    }
}

class ContactRepositoryImpl @Inject constructor(private val api: TallerApi, private val json: Json) : ContactRepository {
    override suspend fun info() = safeApiCall(json) { api.contactInfo().toDomain() }
    override suspend fun send(subject: String, message: String) =
        safeApiCall(json) { api.sendContact(ContactRequestDto(subject, message)) }
}
