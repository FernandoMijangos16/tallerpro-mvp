package com.tallerpro.app.presentation.navigation

import kotlinx.serialization.Serializable

// Rutas con tipos (Navigation Compose 2.8+). Cada rol tiene su propio grafo.

// Sin sesión
@Serializable object LoginRoute
@Serializable object RegisterRoute

// Compartidas
@Serializable object ContactRoute
@Serializable object ProfileRoute
@Serializable object ToolsRoute
@Serializable object MaterialsRoute
@Serializable data class LoanDetailRoute(val id: Int)
@Serializable data class RequestDetailRoute(val id: Int)

// Trabajador
@Serializable object WorkerHomeRoute
@Serializable object TakeToolRoute
@Serializable data class ReturnToolRoute(val loanId: Int, val toolName: String, val toolCode: String)
@Serializable object MovementRoute
@Serializable object NewRequestRoute
@Serializable object MyRequestsRoute

// Dueño
@Serializable object OwnerLoansRoute
@Serializable object OwnerRequestsRoute
@Serializable object ProjectsRoute
@Serializable data class ProjectCostRoute(val id: Int)

/** Convierte el "route" de una notificación (loan/12, request/5, material/3) en un destino. */
fun routeFromNotification(raw: String): Any? {
    val (kind, id) = raw.split("/").let { it.getOrNull(0) to it.getOrNull(1)?.toIntOrNull() }
    return when (kind) {
        "loan" -> id?.let { LoanDetailRoute(it) }
        "request" -> id?.let { RequestDetailRoute(it) }
        "material" -> MaterialsRoute
        else -> null
    }
}
