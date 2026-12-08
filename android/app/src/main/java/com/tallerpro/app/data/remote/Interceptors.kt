package com.tallerpro.app.data.remote

import com.tallerpro.app.data.local.session.SessionLocalDataSource
import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.Response
import javax.inject.Inject
import javax.inject.Singleton

/** Agrega "Authorization: Bearer <token>" a cada petición si hay sesión. */
@Singleton
class AuthInterceptor @Inject constructor(private val session: SessionLocalDataSource) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        // OkHttp corre en un hilo de fondo: aquí sí se puede bloquear para leer DataStore
        val token = runBlocking { session.currentToken() }
        val request = if (token != null) {
            chain.request().newBuilder().header("Authorization", "Bearer $token").build()
        } else chain.request()
        return chain.proceed(request)
    }
}

/**
 * Si la API responde 401 a una petición que llevaba token, la sesión expiró:
 * se borra y la app regresa sola al Login (la raíz observa la sesión).
 */
@Singleton
class UnauthorizedInterceptor @Inject constructor(private val session: SessionLocalDataSource) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val response = chain.proceed(chain.request())
        if (response.code == 401 && chain.request().header("Authorization") != null) {
            runBlocking { session.clear() }
        }
        return response
    }
}
