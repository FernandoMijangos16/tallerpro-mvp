package com.tallerpro.app.domain.usecase

import com.tallerpro.app.domain.model.DataError
import com.tallerpro.app.domain.model.Outcome
import com.tallerpro.app.domain.model.Tool
import com.tallerpro.app.domain.repository.ToolRepository
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

class ObserveToolsUseCase @Inject constructor(private val repo: ToolRepository) {
    operator fun invoke(): Flow<List<Tool>> = repo.observeTools()
}

class RefreshToolsUseCase @Inject constructor(private val repo: ToolRepository) {
    suspend operator fun invoke(): Outcome<Unit> = repo.refresh()
}

class GetToolByCodeUseCase @Inject constructor(private val repo: ToolRepository) {
    suspend operator fun invoke(code: String): Outcome<Tool> = repo.byCode(code.trim())
}

class SaveToolUseCase @Inject constructor(private val repo: ToolRepository) {
    suspend operator fun invoke(id: Int?, name: String, description: String?): Outcome<Tool> {
        if (name.trim().length < 2) return Outcome.Failure(DataError.Validation("Escribe el nombre de la herramienta"))
        return repo.save(id, name.trim(), description?.trim()?.ifBlank { null })
    }
}

class SetToolMaintenanceUseCase @Inject constructor(private val repo: ToolRepository) {
    suspend operator fun invoke(id: Int, maintenance: Boolean): Outcome<Tool> = repo.setMaintenance(id, maintenance)
}

class DeleteToolUseCase @Inject constructor(private val repo: ToolRepository) {
    suspend operator fun invoke(id: Int): Outcome<Unit> = repo.delete(id)
}
