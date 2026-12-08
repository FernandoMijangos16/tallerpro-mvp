package com.tallerpro.app.data.repository

import android.util.Base64
import com.tallerpro.app.data.local.db.MaterialDao
import com.tallerpro.app.data.local.db.ToolDao
import com.tallerpro.app.data.mapper.toDomain
import com.tallerpro.app.data.mapper.toEntity
import com.tallerpro.app.data.remote.TallerApi
import com.tallerpro.app.data.remote.dto.*
import com.tallerpro.app.data.remote.safeApiCall
import com.tallerpro.app.domain.model.*
import com.tallerpro.app.domain.repository.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json
import java.time.Instant
import javax.inject.Inject

/** Room es la fuente única de verdad del catálogo; la red solo la actualiza. */
class ToolRepositoryImpl @Inject constructor(
    private val api: TallerApi,
    private val dao: ToolDao,
    private val json: Json,
) : ToolRepository {
    override fun observeTools(): Flow<List<Tool>> = dao.observeAll().map { list -> list.map { it.toDomain() } }

    override suspend fun refresh(): Outcome<Unit> = safeApiCall(json) {
        dao.replaceAll(api.tools().map { it.toEntity() })
    }

    override suspend fun byCode(code: String) = safeApiCall(json) { api.toolByCode(code).toDomain() }

    override suspend fun save(id: Int?, name: String, description: String?) = safeApiCall(json) {
        val body = ToolRequestDto(name = name, description = description)
        val dto = if (id == null) api.createTool(body) else api.updateTool(id, body)
        dao.upsert(listOf(dto.toEntity()))
        dto.toDomain()
    }

    override suspend fun setMaintenance(id: Int, maintenance: Boolean) = safeApiCall(json) {
        val dto = api.updateTool(id, ToolRequestDto(status = if (maintenance) "MAINTENANCE" else "AVAILABLE"))
        dao.upsert(listOf(dto.toEntity()))
        dto.toDomain()
    }

    override suspend fun delete(id: Int) = safeApiCall(json) {
        api.deleteTool(id)
        dao.delete(id)
    }
}

class LoanRepositoryImpl @Inject constructor(private val api: TallerApi, private val json: Json) : LoanRepository {
    override suspend fun take(toolCode: String, projectId: Int?, dueAt: Instant, location: GeoPoint?) = safeApiCall(json) {
        api.takeTool(CreateLoanDto(toolCode, projectId, dueAt.toString(), location?.latitude, location?.longitude)).toDomain()
    }

    override suspend fun giveBack(loanId: Int, photoJpeg: ByteArray?, note: String?) = safeApiCall(json) {
        val photo = photoJpeg?.let { Base64.encodeToString(it, Base64.NO_WRAP) }
        api.returnTool(loanId, ReturnLoanDto(photo, note)).toDomain()
    }

    override suspend fun mine() = safeApiCall(json) { api.myLoans().map { it.toDomain() } }
    override suspend fun all(onlyOverdue: Boolean) =
        safeApiCall(json) { api.loans(if (onlyOverdue) "overdue" else "active").map { it.toDomain() } }
    override suspend fun detail(id: Int) = safeApiCall(json) { api.loan(id).toDomain() }
}

class ProjectRepositoryImpl @Inject constructor(private val api: TallerApi, private val json: Json) : ProjectRepository {
    override suspend fun list() = safeApiCall(json) { api.projects().map { it.toDomain() } }
    override suspend fun save(id: Int?, name: String, client: String?, address: String?) = safeApiCall(json) {
        val body = ProjectRequestDto(name, client, address)
        (if (id == null) api.createProject(body) else api.updateProject(id, body)).toDomain()
    }
    override suspend fun close(id: Int) = safeApiCall(json) { api.closeProject(id) }
    override suspend fun cost(id: Int) = safeApiCall(json) { api.projectCost(id).toDomain() }
}

class MaterialRepositoryImpl @Inject constructor(
    private val api: TallerApi,
    private val dao: MaterialDao,
    private val json: Json,
) : MaterialRepository {
    override fun observeMaterials(): Flow<List<Material>> = dao.observeAll().map { list -> list.map { it.toDomain() } }

    override suspend fun refresh() = safeApiCall(json) { dao.replaceAll(api.materials().map { it.toEntity() }) }

    override suspend fun save(id: Int?, name: String, unit: String, stock: Double, minStock: Double, unitCost: Double) =
        safeApiCall(json) {
            val dto = if (id == null) api.createMaterial(MaterialRequestDto(name, unit, stock, minStock, unitCost))
            else api.updateMaterial(id, MaterialRequestDto(name, unit, null, minStock, unitCost))
            dao.upsert(listOf(dto.toEntity()))
            dto.toDomain()
        }

    override suspend fun registerMovement(materialId: Int, type: MovementType, quantity: Double, projectId: Int?, note: String?) =
        safeApiCall(json) {
            val dto = api.registerMovement(MovementRequestDto(materialId, type.name, quantity, projectId, note))
            dto.stockAfter?.let { dao.updateStock(materialId, it) } // la caché refleja el nuevo stock al instante
            dto.toDomain()
        }
}

class RequestRepositoryImpl @Inject constructor(private val api: TallerApi, private val json: Json) : RequestRepository {
    override suspend fun create(description: String, quantity: Double, materialId: Int?, projectId: Int?, reason: String?) =
        safeApiCall(json) { api.createRequest(CreatePurchaseRequestDto(description, quantity, materialId, projectId, reason)).toDomain() }
    override suspend fun mine() = safeApiCall(json) { api.myRequests().map { it.toDomain() } }
    override suspend fun pending() = safeApiCall(json) { api.requests().map { it.toDomain() } }
    override suspend fun detail(id: Int) = safeApiCall(json) { api.request(id).toDomain() }
    override suspend fun approve(id: Int) = safeApiCall(json) { api.approve(id).toDomain() }
    override suspend fun reject(id: Int, reason: String) = safeApiCall(json) { api.reject(id, RejectDto(reason)).toDomain() }
}
