package com.tallerpro.app.domain.repository

import com.tallerpro.app.domain.model.*
import kotlinx.coroutines.flow.Flow
import java.time.Instant

// Contratos del dominio. Las implementaciones viven en data/repository (inversión de dependencias).

interface SessionRepository {
    val session: Flow<Session?>
    suspend fun save(session: Session)
    suspend fun clear()
}

interface AuthRepository {
    suspend fun login(email: String, password: String): Outcome<Session>
    suspend fun register(name: String, email: String, phone: String?, password: String): Outcome<Session>
}

interface DeviceRepository {
    suspend fun registerCurrentDevice(): Outcome<Unit>
    suspend fun unregisterCurrentDevice(): Outcome<Unit>
}

interface ContactRepository {
    suspend fun info(): Outcome<ContactInfo>
    suspend fun send(subject: String, message: String): Outcome<Unit>
}

interface ToolRepository {
    /** Lee de Room: funciona sin conexión. */
    fun observeTools(): Flow<List<Tool>>
    /** Trae de la API y reemplaza la caché. */
    suspend fun refresh(): Outcome<Unit>
    suspend fun byCode(code: String): Outcome<Tool>
    suspend fun save(id: Int?, name: String, description: String?): Outcome<Tool>
    suspend fun setMaintenance(id: Int, maintenance: Boolean): Outcome<Tool>
    suspend fun delete(id: Int): Outcome<Unit>
}

interface LoanRepository {
    suspend fun take(toolCode: String, projectId: Int?, dueAt: Instant, location: GeoPoint?): Outcome<Loan>
    suspend fun giveBack(loanId: Int, photoJpeg: ByteArray?, note: String?): Outcome<Loan>
    suspend fun mine(): Outcome<List<Loan>>
    suspend fun all(onlyOverdue: Boolean): Outcome<List<Loan>>
    suspend fun detail(id: Int): Outcome<Loan>
}

interface ProjectRepository {
    suspend fun list(): Outcome<List<Project>>
    suspend fun save(id: Int?, name: String, client: String?, address: String?): Outcome<Project>
    suspend fun close(id: Int): Outcome<Unit>
    suspend fun cost(id: Int): Outcome<ProjectCost>
}

interface MaterialRepository {
    fun observeMaterials(): Flow<List<Material>>
    suspend fun refresh(): Outcome<Unit>
    suspend fun save(id: Int?, name: String, unit: String, stock: Double, minStock: Double, unitCost: Double): Outcome<Material>
    suspend fun registerMovement(materialId: Int, type: MovementType, quantity: Double, projectId: Int?, note: String?): Outcome<Movement>
}

interface RequestRepository {
    suspend fun create(description: String, quantity: Double, materialId: Int?, projectId: Int?, reason: String?): Outcome<PurchaseRequest>
    suspend fun mine(): Outcome<List<PurchaseRequest>>
    suspend fun pending(): Outcome<List<PurchaseRequest>>
    suspend fun detail(id: Int): Outcome<PurchaseRequest>
    suspend fun approve(id: Int): Outcome<PurchaseRequest>
    suspend fun reject(id: Int, reason: String): Outcome<PurchaseRequest>
}

/** Conectividad: para refrescar la caché cuando vuelve la red. */
interface NetworkMonitor {
    val isOnline: Flow<Boolean>
}

// ---------- Hardware: interfaces de dominio; las implementaciones (DataSource + RepositoryImpl) están en data ----------

/** Marcador para la superficie donde se dibuja la vista previa de la cámara (la aporta la UI). */
interface PreviewTarget

interface CameraRepository {
    /** Abre la cámara, emite cada código QR leído y la libera al cancelar la colección. */
    fun scanCodes(target: PreviewTarget): Flow<String>
    /** Toma una foto con la cámara abierta y la devuelve como JPEG comprimido. */
    suspend fun takePhoto(): Outcome<ByteArray>
}

interface LocationRepository {
    suspend fun currentLocation(): Outcome<GeoPoint>
}

interface SpeechRepository {
    /** Escucha una frase; libera el reconocedor al cancelar. */
    fun listen(): Flow<SpeechEvent>
}
