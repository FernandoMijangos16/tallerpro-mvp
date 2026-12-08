package com.tallerpro.app.data.mapper

import com.tallerpro.app.data.local.db.MaterialEntity
import com.tallerpro.app.data.local.db.ToolEntity
import com.tallerpro.app.data.remote.dto.*
import com.tallerpro.app.domain.model.*
import java.time.Instant

// Todos los mapeos en un solo lugar: DTO → dominio, DTO → entidad de Room, entidad → dominio.

private fun String.toInstant(): Instant = Instant.parse(this)

fun UserDto.toDomain() = User(id, name, email, phone, Role.valueOf(role))
fun AuthResponseDto.toDomain() = Session(token, user.toDomain())
fun ContactInfoDto.toDomain() = ContactInfo(phone, email, whatsapp)

fun ToolDto.toDomain() = Tool(id, name, code, description, ToolStatus.valueOf(status), holderName, dueAt?.toInstant())
fun ToolDto.toEntity() = ToolEntity(id, name, code, description, status, holderName, dueAt?.toInstant()?.toEpochMilli())
fun ToolEntity.toDomain() = Tool(id, name, code, description, ToolStatus.valueOf(status), holderName, dueAtEpochMs?.let(Instant::ofEpochMilli))

fun LoanDto.toDomain() = Loan(
    id = id, toolId = toolId, toolName = toolName, toolCode = toolCode, workerName = workerName,
    projectName = projectName, takenAt = takenAt.toInstant(), dueAt = dueAt.toInstant(),
    returnedAt = returnedAt?.toInstant(),
    location = if (latitude != null && longitude != null) GeoPoint(latitude, longitude) else null,
    hasPhoto = hasPhoto, overdue = overdue,
)

fun ProjectDto.toDomain() = Project(id, name, client, address, active)
fun ProjectCostDto.toDomain() = ProjectCost(project.toDomain(), total, items.map { ProjectCostItem(it.name, it.unit, it.quantity, it.cost) })

fun MaterialDto.toDomain() = Material(id, name, unit, stock, minStock, unitCost, lowStock)
fun MaterialDto.toEntity() = MaterialEntity(id, name, unit, stock, minStock, unitCost, lowStock)
fun MaterialEntity.toDomain() = Material(id, name, unit, stock, minStock, unitCost, lowStock)

fun MovementDto.toDomain() = Movement(
    id, MovementType.valueOf(type), quantity, materialName, unit, projectName, userName, note, createdAt.toInstant(), stockAfter,
)

fun PurchaseRequestDto.toDomain() = PurchaseRequest(
    id, description, quantity, reason, RequestStatus.valueOf(status), rejectReason, requesterName,
    materialName, projectName, createdAt.toInstant(),
)
