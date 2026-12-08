package com.tallerpro.app.domain.usecase

import com.tallerpro.app.domain.model.*
import com.tallerpro.app.domain.repository.CameraRepository
import com.tallerpro.app.domain.repository.LoanRepository
import com.tallerpro.app.domain.repository.LocationRepository
import com.tallerpro.app.domain.repository.PreviewTarget
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import java.time.Clock
import java.time.Instant
import javax.inject.Inject

/** Abre la cámara y emite los códigos QR leídos (sin repetir el mismo seguido). */
class ScanToolCodeUseCase @Inject constructor(private val camera: CameraRepository) {
    operator fun invoke(target: PreviewTarget): Flow<String> = camera.scanCodes(target).distinctUntilChanged()
}

class TakePhotoUseCase @Inject constructor(private val camera: CameraRepository) {
    suspend operator fun invoke(): Outcome<ByteArray> = camera.takePhoto()
}

/**
 * Proceso 1: tomar una herramienta. Valida la fecha, intenta leer el GPS
 * (si no hay permiso o falla, el préstamo se guarda sin ubicación) y crea el préstamo.
 */
class TakeToolUseCase @Inject constructor(
    private val loans: LoanRepository,
    private val location: LocationRepository,
    private val clock: Clock,
) {
    data class Result(val loan: Loan, val savedLocation: Boolean)

    suspend operator fun invoke(toolCode: String, projectId: Int?, dueAt: Instant, useLocation: Boolean): Outcome<Result> {
        if (toolCode.isBlank()) return Outcome.Failure(DataError.Validation("Escanea el código de la herramienta"))
        if (!dueAt.isAfter(clock.instant())) return Outcome.Failure(DataError.Validation("La fecha límite debe ser futura"))
        val point = if (useLocation) location.currentLocation().getOrNull() else null
        return loans.take(toolCode.trim(), projectId, dueAt, point).map { Result(it, point != null) }
    }
}

class ReturnToolUseCase @Inject constructor(private val loans: LoanRepository) {
    suspend operator fun invoke(loanId: Int, photoJpeg: ByteArray?, note: String?): Outcome<Loan> =
        loans.giveBack(loanId, photoJpeg, note?.trim()?.ifBlank { null })
}

class GetMyLoansUseCase @Inject constructor(private val loans: LoanRepository) {
    suspend operator fun invoke(): Outcome<List<Loan>> = loans.mine()
}

/** Panel del dueño: vencidos primero. */
class GetWorkshopLoansUseCase @Inject constructor(private val loans: LoanRepository) {
    suspend operator fun invoke(onlyOverdue: Boolean): Outcome<List<Loan>> =
        loans.all(onlyOverdue).map { list -> list.sortedWith(compareByDescending<Loan> { it.overdue }.thenBy { it.dueAt }) }
}

class GetLoanUseCase @Inject constructor(private val loans: LoanRepository) {
    suspend operator fun invoke(id: Int): Outcome<Loan> = loans.detail(id)
}
