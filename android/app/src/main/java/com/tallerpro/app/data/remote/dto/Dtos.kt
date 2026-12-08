package com.tallerpro.app.data.remote.dto

import kotlinx.serialization.Serializable

// DTOs: la forma exacta del JSON de la API. No salen de la capa data; los mappers los convierten a dominio.

@Serializable data class LoginRequestDto(val email: String, val password: String)
@Serializable data class RegisterRequestDto(val name: String, val email: String, val phone: String? = null, val password: String)
@Serializable data class UserDto(val id: Int, val name: String, val email: String, val phone: String? = null, val role: String)
@Serializable data class AuthResponseDto(val token: String, val user: UserDto)

@Serializable data class DeviceRequestDto(val token: String, val platform: String = "android")
@Serializable data class ContactRequestDto(val subject: String, val message: String)
@Serializable data class ContactInfoDto(val phone: String, val email: String, val whatsapp: String)

@Serializable data class ToolDto(
    val id: Int, val name: String, val code: String, val description: String? = null, val status: String,
    val holderName: String? = null, val dueAt: String? = null,
)
@Serializable data class ToolRequestDto(val name: String? = null, val description: String? = null, val status: String? = null)

@Serializable data class LoanDto(
    val id: Int, val toolId: Int, val toolName: String, val toolCode: String,
    val workerId: Int, val workerName: String, val projectId: Int? = null, val projectName: String? = null,
    val takenAt: String, val dueAt: String, val returnedAt: String? = null,
    val latitude: Double? = null, val longitude: Double? = null, val returnNote: String? = null,
    val hasPhoto: Boolean = false, val overdue: Boolean = false,
)
@Serializable data class CreateLoanDto(
    val toolCode: String, val projectId: Int? = null, val dueAt: String,
    val latitude: Double? = null, val longitude: Double? = null,
)
@Serializable data class ReturnLoanDto(val photoBase64: String? = null, val note: String? = null)

@Serializable data class ProjectDto(val id: Int, val name: String, val client: String? = null, val address: String? = null, val active: Boolean = true)
@Serializable data class ProjectRequestDto(val name: String, val client: String? = null, val address: String? = null)
@Serializable data class ProjectCostItemDto(val materialId: Int, val name: String, val unit: String, val quantity: Double, val cost: Double)
@Serializable data class ProjectCostDto(val project: ProjectDto, val total: Double, val items: List<ProjectCostItemDto>)

@Serializable data class MaterialDto(
    val id: Int, val name: String, val unit: String, val stock: Double, val minStock: Double,
    val unitCost: Double, val lowStock: Boolean = false,
)
@Serializable data class MaterialRequestDto(
    val name: String, val unit: String, val stock: Double? = null, val minStock: Double, val unitCost: Double,
)
@Serializable data class MovementRequestDto(
    val materialId: Int, val type: String, val quantity: Double, val projectId: Int? = null, val note: String? = null,
)
@Serializable data class MovementDto(
    val id: Int, val type: String, val quantity: Double, val note: String? = null, val createdAt: String,
    val materialName: String, val unit: String, val projectName: String? = null, val userName: String,
    val stockAfter: Double? = null,
)

@Serializable data class PurchaseRequestDto(
    val id: Int, val description: String, val quantity: Double, val reason: String? = null, val status: String,
    val rejectReason: String? = null, val requesterName: String, val materialName: String? = null,
    val projectName: String? = null, val createdAt: String,
)
@Serializable data class CreatePurchaseRequestDto(
    val description: String, val quantity: Double, val materialId: Int? = null, val projectId: Int? = null, val reason: String? = null,
)
@Serializable data class RejectDto(val reason: String)

// Forma de los errores de la API: { "error": { "code", "message", "details": [{ field, message }] } }
@Serializable data class ErrorFieldDto(val field: String = "", val message: String = "")
@Serializable data class ErrorBodyDto(val code: String = "", val message: String = "", val details: List<ErrorFieldDto>? = null)
@Serializable data class ErrorEnvelopeDto(val error: ErrorBodyDto)
