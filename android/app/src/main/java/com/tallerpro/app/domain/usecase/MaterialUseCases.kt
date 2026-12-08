package com.tallerpro.app.domain.usecase

import com.tallerpro.app.domain.model.*
import com.tallerpro.app.domain.repository.MaterialRepository
import com.tallerpro.app.domain.repository.ProjectRepository
import com.tallerpro.app.domain.repository.SpeechRepository
import kotlinx.coroutines.flow.Flow
import java.text.Normalizer
import javax.inject.Inject

class ObserveMaterialsUseCase @Inject constructor(private val repo: MaterialRepository) {
    operator fun invoke(): Flow<List<Material>> = repo.observeMaterials()
}

class RefreshMaterialsUseCase @Inject constructor(private val repo: MaterialRepository) {
    suspend operator fun invoke(): Outcome<Unit> = repo.refresh()
}

class SaveMaterialUseCase @Inject constructor(private val repo: MaterialRepository) {
    suspend operator fun invoke(id: Int?, name: String, unit: String, stock: Double, minStock: Double, unitCost: Double): Outcome<Material> {
        if (name.trim().length < 2) return Outcome.Failure(DataError.Validation("Escribe el nombre del material"))
        if (stock < 0 || minStock < 0 || unitCost < 0) return Outcome.Failure(DataError.Validation("Los números no pueden ser negativos"))
        return repo.save(id, name.trim(), unit.trim().ifBlank { "pieza" }, stock, minStock, unitCost)
    }
}

/** Proceso 2: salida (a una obra) o entrada de material. */
class RegisterMovementUseCase @Inject constructor(private val repo: MaterialRepository) {
    suspend operator fun invoke(material: Material?, type: MovementType, quantity: Double?, projectId: Int?, note: String?): Outcome<Movement> {
        if (material == null) return Outcome.Failure(DataError.Validation("Elige el material"))
        if (quantity == null || quantity <= 0) return Outcome.Failure(DataError.Validation("La cantidad debe ser mayor que 0"))
        if (type == MovementType.OUT && projectId == null) return Outcome.Failure(DataError.Validation("Elige la obra"))
        if (type == MovementType.OUT && quantity > material.stock) {
            return Outcome.Failure(DataError.Validation("Solo hay ${material.stock.clean()} ${material.unit} de ${material.name}"))
        }
        return repo.registerMovement(material.id, type, quantity, projectId, note?.trim()?.ifBlank { null })
    }
}

class ListenDictationUseCase @Inject constructor(private val speech: SpeechRepository) {
    operator fun invoke(): Flow<SpeechEvent> = speech.listen()
}

/**
 * Entiende frases como "20 tornillos para la obra cocina centro" o "cinco hojas de mdf para closet norte".
 * Kotlin puro: se prueba sin Android.
 */
class ParseDictationUseCase @Inject constructor() {
    private val numberWords = mapOf(
        "un" to 1.0, "uno" to 1.0, "una" to 1.0, "dos" to 2.0, "tres" to 3.0, "cuatro" to 4.0, "cinco" to 5.0,
        "seis" to 6.0, "siete" to 7.0, "ocho" to 8.0, "nueve" to 9.0, "diez" to 10.0, "once" to 11.0,
        "doce" to 12.0, "quince" to 15.0, "veinte" to 20.0, "treinta" to 30.0, "cincuenta" to 50.0, "cien" to 100.0,
    )

    operator fun invoke(text: String, materials: List<Material>, projects: List<Project>): Dictation {
        val norm = normalize(text)
        val words = norm.split(Regex("\\s+")).filter { it.isNotBlank() }
        val quantity = words.firstNotNullOfOrNull { w -> w.replace(',', '.').toDoubleOrNull() ?: numberWords[w] }

        // Lo que va después de "para" (o "obra") es la obra; lo de antes, el material
        val splitAt = Regex("\\b(para|obra)\\b").find(norm)?.range?.first ?: norm.length
        val materialPart = norm.substring(0, splitAt)
        val projectPart = norm.substring(splitAt)

        return Dictation(
            quantity = quantity,
            material = bestMatch(materialPart, materials) { it.name },
            project = bestMatch(projectPart, projects) { it.name },
        )
    }

    /** Elige el elemento con más palabras en común (ignorando plurales simples). */
    private fun <T> bestMatch(text: String, items: List<T>, name: (T) -> String): T? {
        val spoken = text.split(Regex("\\s+")).map(::stem).filter { it.length > 2 }.toSet()
        return items
            .map { it to normalize(name(it)).split(Regex("\\s+")).map(::stem).count { w -> w.length > 2 && w in spoken } }
            .filter { it.second > 0 }
            .maxByOrNull { it.second }?.first
    }

    private fun stem(w: String) = w.removeSuffix("es").removeSuffix("s")

    private fun normalize(s: String) = Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD)
        .replace(Regex("\\p{M}"), "").replace(Regex("[^a-z0-9., ]"), " ").trim()
}

class GetProjectsUseCase @Inject constructor(private val repo: ProjectRepository) {
    suspend operator fun invoke(): Outcome<List<Project>> = repo.list()
}

class SaveProjectUseCase @Inject constructor(private val repo: ProjectRepository) {
    suspend operator fun invoke(id: Int?, name: String, client: String?, address: String?): Outcome<Project> {
        if (name.trim().length < 2) return Outcome.Failure(DataError.Validation("Escribe el nombre de la obra"))
        return repo.save(id, name.trim(), client?.trim()?.ifBlank { null }, address?.trim()?.ifBlank { null })
    }
}

class CloseProjectUseCase @Inject constructor(private val repo: ProjectRepository) {
    suspend operator fun invoke(id: Int): Outcome<Unit> = repo.close(id)
}

class GetProjectCostUseCase @Inject constructor(private val repo: ProjectRepository) {
    suspend operator fun invoke(id: Int): Outcome<ProjectCost> = repo.cost(id)
}

fun Double.clean(): String = if (this % 1.0 == 0.0) toLong().toString() else "%.2f".format(this)
