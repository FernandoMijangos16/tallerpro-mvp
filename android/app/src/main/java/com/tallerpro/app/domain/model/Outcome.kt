package com.tallerpro.app.domain.model

/** Errores que la UI sabe mostrar. La capa data convierte excepciones de red en uno de estos. */
sealed interface DataError {
    data object Network : DataError                 // sin internet o tiempo agotado
    data object Unauthorized : DataError            // 401: la sesión ya no sirve
    data object Forbidden : DataError               // 403: el rol no puede
    data class Validation(val message: String) : DataError
    data class Server(val code: Int, val message: String, val fields: Map<String, String> = emptyMap()) : DataError
    data class Hardware(val message: String) : DataError
    data object Unknown : DataError
}

/** Resultado de una operación: éxito con datos o fallo con un error tipado. Nunca lanza excepciones a la UI. */
sealed interface Outcome<out T> {
    data class Success<T>(val data: T) : Outcome<T>
    data class Failure(val error: DataError) : Outcome<Nothing>
}

inline fun <T, R> Outcome<T>.map(transform: (T) -> R): Outcome<R> = when (this) {
    is Outcome.Success -> Outcome.Success(transform(data))
    is Outcome.Failure -> this
}

inline fun <T> Outcome<T>.onSuccess(action: (T) -> Unit): Outcome<T> {
    if (this is Outcome.Success) action(data)
    return this
}

fun <T> Outcome<T>.getOrNull(): T? = (this as? Outcome.Success<T>)?.data
