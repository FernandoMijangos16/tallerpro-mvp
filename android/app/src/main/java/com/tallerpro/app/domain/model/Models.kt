package com.tallerpro.app.domain.model

import java.time.Instant

// Modelos de dominio: Kotlin puro, sin Retrofit, Room ni Android. La UI solo conoce estos.

enum class Role { OWNER, WORKER }

data class User(val id: Int, val name: String, val email: String, val phone: String?, val role: Role)

data class Session(val token: String, val user: User)

enum class ToolStatus { AVAILABLE, LOANED, MAINTENANCE }

data class Tool(
    val id: Int,
    val name: String,
    val code: String,
    val description: String?,
    val status: ToolStatus,
    val holderName: String?,
    val dueAt: Instant?,
)

data class GeoPoint(val latitude: Double, val longitude: Double)

data class Loan(
    val id: Int,
    val toolId: Int,
    val toolName: String,
    val toolCode: String,
    val workerName: String,
    val projectName: String?,
    val takenAt: Instant,
    val dueAt: Instant,
    val returnedAt: Instant?,
    val location: GeoPoint?,
    val hasPhoto: Boolean,
    val overdue: Boolean,
)

data class Project(val id: Int, val name: String, val client: String?, val address: String?, val active: Boolean)

data class ProjectCostItem(val materialName: String, val unit: String, val quantity: Double, val cost: Double)
data class ProjectCost(val project: Project, val total: Double, val items: List<ProjectCostItem>)

data class Material(
    val id: Int,
    val name: String,
    val unit: String,
    val stock: Double,
    val minStock: Double,
    val unitCost: Double,
    val lowStock: Boolean,
)

enum class MovementType { IN, OUT }

data class Movement(
    val id: Int,
    val type: MovementType,
    val quantity: Double,
    val materialName: String,
    val unit: String,
    val projectName: String?,
    val userName: String,
    val note: String?,
    val createdAt: Instant,
    val stockAfter: Double?,
)

enum class RequestStatus { PENDING, APPROVED, REJECTED }

data class PurchaseRequest(
    val id: Int,
    val description: String,
    val quantity: Double,
    val reason: String?,
    val status: RequestStatus,
    val rejectReason: String?,
    val requesterName: String,
    val materialName: String?,
    val projectName: String?,
    val createdAt: Instant,
)

data class ContactInfo(val phone: String, val email: String, val whatsapp: String)

/** Lo que se entendió de un dictado como "20 tornillos para la obra Cocina Centro". */
data class Dictation(val quantity: Double?, val material: Material?, val project: Project?)

/** Eventos del reconocimiento de voz. */
sealed interface SpeechEvent {
    data object Listening : SpeechEvent
    data class Partial(val text: String) : SpeechEvent
    data class Final(val text: String) : SpeechEvent
    data class Error(val message: String) : SpeechEvent
}
