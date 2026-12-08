package com.tallerpro.app.presentation.materials

import android.Manifest
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.tallerpro.app.domain.model.*
import com.tallerpro.app.domain.usecase.*
import com.tallerpro.app.presentation.common.*
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

data class MovementUiState(
    val materials: List<Material> = emptyList(),
    val projects: List<Project> = emptyList(),
    val material: Material? = null,
    val project: Project? = null,
    val quantity: String = "",
    val listening: Boolean = false,
    val heard: String = "",
    val isSubmitting: Boolean = false,
    val error: String? = null,
    val done: Movement? = null,
)

/** Proceso 2: salida de material a una obra, capturada a mano o dictada con el micrófono. */
@HiltViewModel
class MovementViewModel @Inject constructor(
    observeMaterials: ObserveMaterialsUseCase,
    private val getProjects: GetProjectsUseCase,
    private val listenDictation: ListenDictationUseCase,
    private val parseDictation: ParseDictationUseCase,
    private val registerMovement: RegisterMovementUseCase,
) : ViewModel() {
    private val _state = MutableStateFlow(MovementUiState())
    val state: StateFlow<MovementUiState> = _state.asStateFlow()
    private var listenJob: Job? = null

    init {
        observeMaterials().onEach { list -> _state.update { it.copy(materials = list) } }.launchIn(viewModelScope)
        viewModelScope.launch { getProjects().getOrNull()?.let { p -> _state.update { it.copy(projects = p) } } }
    }

    fun toggleListening() {
        if (listenJob != null) { stopListening(); return }
        _state.update { it.copy(error = null, heard = "") }
        listenJob = listenDictation()
            .onEach { e ->
                when (e) {
                    SpeechEvent.Listening -> _state.update { it.copy(listening = true) }
                    is SpeechEvent.Partial -> _state.update { it.copy(heard = e.text) }
                    is SpeechEvent.Final -> applyDictation(e.text)
                    is SpeechEvent.Error -> _state.update { it.copy(error = e.message) }
                }
            }
            .onCompletion { listenJob = null; _state.update { it.copy(listening = false) } }
            .launchIn(viewModelScope)
    }

    fun stopListening() { listenJob?.cancel(); listenJob = null; _state.update { it.copy(listening = false) } }

    /** Rellena el formulario con lo que se entendió; el trabajador revisa y confirma. */
    private fun applyDictation(text: String) {
        val s = _state.value
        val d = parseDictation(text, s.materials, s.projects)
        _state.update {
            it.copy(
                heard = text,
                material = d.material ?: it.material,
                project = d.project ?: it.project,
                quantity = d.quantity?.clean() ?: it.quantity,
                error = if (d.material == null) "No reconocí el material; elígelo de la lista" else null,
            )
        }
    }

    fun selectMaterial(m: Material) = _state.update { it.copy(material = m, error = null) }
    fun selectProject(p: Project) = _state.update { it.copy(project = p, error = null) }
    fun onQuantity(v: String) = _state.update { it.copy(quantity = v.filter { c -> c.isDigit() || c == '.' }, error = null) }

    fun submit() {
        val s = _state.value
        _state.update { it.copy(isSubmitting = true, error = null) }
        viewModelScope.launch {
            when (val r = registerMovement(s.material, MovementType.OUT, s.quantity.toDoubleOrNull(), s.project?.id, s.heard.ifBlank { null })) {
                is Outcome.Success -> _state.update { it.copy(isSubmitting = false, done = r.data) }
                is Outcome.Failure -> _state.update { it.copy(isSubmitting = false, error = r.error.toMessage()) }
            }
        }
    }

    fun again() = _state.update { it.copy(done = null, quantity = "", heard = "") }

    override fun onCleared() { stopListening() }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MovementScreen(onBack: () -> Unit, vm: MovementViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    val mic = rememberPermission(Manifest.permission.RECORD_AUDIO)
    DisposableEffect(Unit) { onDispose { vm.stopListening() } } // libera el micrófono al salir

    Scaffold(topBar = {
        TopAppBar(title = { Text("Salida de material") }, navigationIcon = {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Atrás") }
        })
    }) { padding ->
        Column(Modifier.padding(padding).padding(16.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val done = s.done
            if (done != null) {
                Text("Registrado: ${done.quantity.clean()} ${done.unit} de ${done.materialName} para ${done.projectName}", style = MaterialTheme.typography.titleMedium)
                done.stockAfter?.let { Text("Quedan ${it.clean()} ${done.unit}") }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = vm::again) { Text("Registrar otra") }
                    OutlinedButton(onClick = onBack) { Text("Listo") }
                }
                return@Column
            }
            if (mic.status == PermissionStatus.Granted) {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    LargeFloatingActionButton(onClick = vm::toggleListening) {
                        Icon(if (s.listening) Icons.Default.Stop else Icons.Default.Mic, "Dictar", Modifier.size(36.dp))
                    }
                    Text(if (s.listening) "Escuchando…" else "Toca y di: «20 tornillos para Cocina Centro»", style = MaterialTheme.typography.bodySmall)
                    if (s.heard.isNotBlank()) Text("«${s.heard}»", style = MaterialTheme.typography.titleMedium)
                }
            } else {
                PermissionCard(mic, "Con el micrófono puedes dictar la salida sin escribir. También puedes llenar el formulario.")
            }
            Picker("Material", s.materials, s.material, { "${it.name} (${it.stock.clean()} ${it.unit})" }, vm::selectMaterial)
            NumberField("Cantidad${s.material?.let { " (${it.unit})" }.orEmpty()}", s.quantity, vm::onQuantity)
            Picker("Obra", s.projects, s.project, { it.name }, vm::selectProject)
            s.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Button(onClick = vm::submit, enabled = !s.isSubmitting, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                Text(if (s.isSubmitting) "Guardando…" else "Registrar salida")
            }
        }
    }
}
