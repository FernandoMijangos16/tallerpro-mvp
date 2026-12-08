package com.tallerpro.app.data.remote

import com.tallerpro.app.data.remote.dto.ErrorEnvelopeDto
import com.tallerpro.app.domain.model.DataError
import com.tallerpro.app.domain.model.Outcome
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerializationException
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import retrofit2.HttpException
import java.io.IOException

/**
 * Ejecuta una llamada de red y convierte cualquier excepción en un Outcome que la UI sabe mostrar.
 * IOException → sin red; HttpException → se lee el mensaje que mandó el servidor.
 */
suspend fun <T> safeApiCall(json: Json, call: suspend () -> T): Outcome<T> = try {
    Outcome.Success(call())
} catch (e: CancellationException) {
    throw e // nunca tragarse la cancelación de corrutinas
} catch (e: IOException) {
    Outcome.Failure(DataError.Network)
} catch (e: HttpException) {
    Outcome.Failure(e.toDataError(json))
} catch (e: SerializationException) {
    Outcome.Failure(DataError.Unknown)
}

private fun HttpException.toDataError(json: Json): DataError {
    val body = response()?.errorBody()?.string()
    val parsed = body?.let { runCatching { json.decodeFromString<ErrorEnvelopeDto>(it).error }.getOrNull() }
    return when (code()) {
        401 -> DataError.Unauthorized
        403 -> DataError.Forbidden
        else -> DataError.Server(
            code = code(),
            message = parsed?.message?.ifBlank { null } ?: "Error del servidor (${code()})",
            fields = parsed?.details.orEmpty().associate { it.field to it.message },
        )
    }
}
