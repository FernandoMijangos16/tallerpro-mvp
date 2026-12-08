package com.tallerpro.app.fakes

import com.tallerpro.app.domain.model.*
import com.tallerpro.app.domain.repository.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import java.time.Instant

// Fakes: implementaciones en memoria de los contratos del dominio. No usan red, Room ni Android.

val sampleUser = User(1, "Juan Pérez", "juan@test.mx", null, Role.WORKER)

class FakeAuthRepository(var result: Outcome<Session> = Outcome.Success(Session("token-123", sampleUser))) : AuthRepository {
    var lastEmail: String? = null
    override suspend fun login(email: String, password: String): Outcome<Session> { lastEmail = email; return result }
    override suspend fun register(name: String, email: String, phone: String?, password: String) = result
}

class FakeSessionRepository : SessionRepository {
    val stored = MutableStateFlow<Session?>(null)
    override val session: Flow<Session?> = stored
    override suspend fun save(session: Session) { stored.value = session }
    override suspend fun clear() { stored.value = null }
}

class FakeDeviceRepository : DeviceRepository {
    var registered = 0
    var unregistered = 0
    override suspend fun registerCurrentDevice(): Outcome<Unit> { registered++; return Outcome.Success(Unit) }
    override suspend fun unregisterCurrentDevice(): Outcome<Unit> { unregistered++; return Outcome.Success(Unit) }
}

class FakeLocationRepository(var result: Outcome<GeoPoint> = Outcome.Success(GeoPoint(16.75, -93.12))) : LocationRepository {
    var calls = 0
    override suspend fun currentLocation(): Outcome<GeoPoint> { calls++; return result }
}

class FakeLoanRepository : LoanRepository {
    var lastLocation: GeoPoint? = null
    var takeResult: Outcome<Unit> = Outcome.Success(Unit)

    fun loan(code: String, dueAt: Instant, location: GeoPoint?) = Loan(
        id = 7, toolId = 1, toolName = "Taladro", toolCode = code, workerName = "Juan", projectName = null,
        takenAt = Instant.parse("2026-11-27T15:00:00Z"), dueAt = dueAt, returnedAt = null,
        location = location, hasPhoto = false, overdue = false,
    )

    override suspend fun take(toolCode: String, projectId: Int?, dueAt: Instant, location: GeoPoint?): Outcome<Loan> {
        lastLocation = location
        return when (val r = takeResult) {
            is Outcome.Success -> Outcome.Success(loan(toolCode, dueAt, location))
            is Outcome.Failure -> r
        }
    }
    override suspend fun giveBack(loanId: Int, photoJpeg: ByteArray?, note: String?) = Outcome.Failure(DataError.Unknown)
    override suspend fun mine() = Outcome.Success(emptyList<Loan>())
    override suspend fun all(onlyOverdue: Boolean) = Outcome.Success(emptyList<Loan>())
    override suspend fun detail(id: Int) = Outcome.Failure(DataError.Unknown)
}

class FakeRequestRepository : RequestRepository {
    var rejectedWith: String? = null
    private fun req(status: RequestStatus, reject: String? = null) = PurchaseRequest(
        3, "Hoja MDF", 3.0, null, status, reject, "Juan", null, null, Instant.parse("2026-11-27T15:00:00Z"),
    )
    override suspend fun create(description: String, quantity: Double, materialId: Int?, projectId: Int?, reason: String?) =
        Outcome.Success(req(RequestStatus.PENDING))
    override suspend fun mine() = Outcome.Success(emptyList<PurchaseRequest>())
    override suspend fun pending() = Outcome.Success(emptyList<PurchaseRequest>())
    override suspend fun detail(id: Int) = Outcome.Success(req(RequestStatus.PENDING))
    override suspend fun approve(id: Int) = Outcome.Success(req(RequestStatus.APPROVED))
    override suspend fun reject(id: Int, reason: String): Outcome<PurchaseRequest> {
        rejectedWith = reason
        return Outcome.Success(req(RequestStatus.REJECTED, reason))
    }
}

class FakeMaterialRepository : MaterialRepository {
    var lastQuantity: Double? = null
    override fun observeMaterials(): Flow<List<Material>> = MutableStateFlow(emptyList())
    override suspend fun refresh() = Outcome.Success(Unit)
    override suspend fun save(id: Int?, name: String, unit: String, stock: Double, minStock: Double, unitCost: Double) =
        Outcome.Failure(DataError.Unknown)
    override suspend fun registerMovement(materialId: Int, type: MovementType, quantity: Double, projectId: Int?, note: String?): Outcome<Movement> {
        lastQuantity = quantity
        return Outcome.Success(Movement(1, type, quantity, "Tornillo", "pieza", "Cocina Centro", "Juan", note, Instant.EPOCH, 80.0))
    }
}

val tornillo = Material(1, "Tornillo 1 pulg.", "pieza", 100.0, 20.0, 0.8, false)
val mdf = Material(2, "Hoja MDF 15 mm", "hoja", 6.0, 2.0, 620.0, false)
val cocina = Project(1, "Cocina Centro", null, null, true)
val closet = Project(2, "Closet Norte", null, null, true)
