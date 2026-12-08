package com.tallerpro.app.domain.usecase

import com.tallerpro.app.domain.model.DataError
import com.tallerpro.app.domain.model.Outcome
import com.tallerpro.app.domain.model.PurchaseRequest
import com.tallerpro.app.domain.repository.RequestRepository
import javax.inject.Inject

/** Proceso 3 · paso 1: el trabajador pide material. */
class CreateRequestUseCase @Inject constructor(private val repo: RequestRepository) {
    suspend operator fun invoke(description: String, quantity: Double?, materialId: Int?, projectId: Int?, reason: String?): Outcome<PurchaseRequest> {
        if (description.trim().length < 3) return Outcome.Failure(DataError.Validation("Describe qué se necesita"))
        if (quantity == null || quantity <= 0) return Outcome.Failure(DataError.Validation("La cantidad debe ser mayor que 0"))
        return repo.create(description.trim(), quantity, materialId, projectId, reason?.trim()?.ifBlank { null })
    }
}

class GetMyRequestsUseCase @Inject constructor(private val repo: RequestRepository) {
    suspend operator fun invoke(): Outcome<List<PurchaseRequest>> = repo.mine()
}

class GetPendingRequestsUseCase @Inject constructor(private val repo: RequestRepository) {
    suspend operator fun invoke(): Outcome<List<PurchaseRequest>> = repo.pending()
}

class GetRequestUseCase @Inject constructor(private val repo: RequestRepository) {
    suspend operator fun invoke(id: Int): Outcome<PurchaseRequest> = repo.detail(id)
}

class ApproveRequestUseCase @Inject constructor(private val repo: RequestRepository) {
    suspend operator fun invoke(id: Int): Outcome<PurchaseRequest> = repo.approve(id)
}

/** Rechazar exige un motivo (regla de negocio, también la valida el servidor). */
class RejectRequestUseCase @Inject constructor(private val repo: RequestRepository) {
    suspend operator fun invoke(id: Int, reason: String): Outcome<PurchaseRequest> {
        if (reason.trim().length < 3) return Outcome.Failure(DataError.Validation("Indica el motivo del rechazo"))
        return repo.reject(id, reason.trim())
    }
}
