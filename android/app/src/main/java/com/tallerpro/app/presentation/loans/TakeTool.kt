package com.tallerpro.app.presentation.loans

import android.Manifest
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.tallerpro.app.domain.model.*
import com.tallerpro.app.domain.repository.PreviewTarget
import com.tallerpro.app.domain.usecase.*
import com.tallerpro.app.presentation.common.*
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.Instant
import java.time.LocalTime
import java.time.ZonedDateTime
import javax.inject.Inject

data class DueOption(val label: String, val instant: Instant)

data class TakeToolUiState(
    val tool: Tool? = null,                 // null = escaneando
    val lookingUp: Boolean = false,
    val projects: List<Project> = emptyList(),
    val project: Project? = null,
    val dueOptions: List<DueOption> = emptyList(),
    val due: DueOption? = null,
    val isSubmitting: Boolean = false,
    val error: String? = null,
    val done: TakeToolUseCase.Result? = null,
)

@HiltViewModel
class TakeToolViewModel @Inject constructor(
    private val scanToolCode: ScanToolCodeUseCase,
    private val getToolByCode: GetToolByCodeUseCase,
    private val getProjects: GetProjectsUseCase,
    private val takeTool: TakeToolUseCase,
    private val clock: Clock,
) : ViewModel() {
    private val _state = MutableStateFlow(TakeToolUiState())
    val state: StateFlow<TakeToolUiState> = _state.asStateFlow()
    private var scanJob: Job? = null

    init {
        val options = dueOptions()
        _state.update { it.copy(dueOptions = options, due = options.first()) }
        viewModelScope.launch { getProjects().getOrNull()?.let { p -> _state.update { it.copy(projects = p) } } }
    }

    /** La UI entrega la superficie; el escaneo corre hasta que se lee un código o se sale de la pantalla. */
    fun startScanning(target: PreviewTarget) {
        if (_state.value.tool != null) return
        scanJob?.cancel()
        scanJob = scanToolCode(target)
            .onEach { code -> onCode(code) }
            .catch { _state.update { it.copy(error = "No se pudo abrir la cámara") } }
            .launchIn(viewModelScope)
    }

    fun stopScanning() { scanJob?.cancel(); scanJob = null }

    fun onCode(code: String) {
        stopScanning() // libera la cámara en cuanto hay un código
        _state.update { it.copy(lookingUp = true, error = null) }
        viewModelScope.launch {
            when (val r = getToolByCode(code)) {
                is Outcome.Success -> _state.update {
                    if (r.data.status == ToolStatus.AVAILABLE) it.copy(lookingUp = false, tool = r.data)
                    else it.copy(lookingUp = false, error = "${r.data.name} no está disponible (${if (r.data.status == ToolStatus.LOANED) "la tiene ${r.data.holderName}" else "en mantenimiento"})")
                }
                is Outcome.Failure -> _state.update { it.copy(lookingUp = false, error = r.error.toMessage()) }
            }
        }
    }

    fun rescan() = _state.update { it.copy(tool = null, error = null) }
    fun selectProject(p: Project) = _state.update { it.copy(project = p) }
    fun selectDue(d: DueOption) = _state.update { it.copy(due = d) }

    fun confirm(useLocation: Boolean) {
        val s = _state.value
        val tool = s.tool ?: return
        _state.update { it.copy(isSubmitting = true, error = null) }
        viewModelScope.launch {
            when (val r = takeTool(tool.code, s.project?.id, s.due!!.instant, useLocation)) {
                is Outcome.Success -> _state.update { it.copy(isSubmitting = false, done = r.data) }
                is Outcome.Failure -> _state.update { it.copy(isSubmitting = false, error = r.error.toMessage()) }
            }
        }
    }

    /** Hoy 19:00 (si aún falta más de una hora), mañana 19:00 y en 3 días. */
    private fun dueOptions(): List<DueOption> {
        val now = ZonedDateTime.now(clock)
        val today7 = now.with(LocalTime.of(19, 0))
        return buildList {
            if (now.plusHours(1).isBefore(today7)) add(DueOption("Hoy 19:00", today7.toInstant()))
            add(DueOption("Mañana 19:00", today7.plusDays(1).toInstant()))
            add(DueOption("En 3 días", today7.plusDays(3).toInstant()))
        }
    }

    override fun onCleared() { stopScanning() }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TakeToolScreen(onBack: () -> Unit, vm: TakeToolViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    val camera = rememberPermission(Manifest.permission.CAMERA)
    val location = rememberPermission(Manifest.permission.ACCESS_FINE_LOCATION)

    Scaffold(topBar = {
        TopAppBar(title = { Text("Tomar herramienta") }, navigationIcon = {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Atrás") }
        })
    }) { padding ->
        Column(Modifier.padding(padding).padding(16.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val done = s.done
            val tool = s.tool
            when {
                done != null -> Done(done, onBack)
                tool == null -> {
                    if (camera.status == PermissionStatus.Granted) {
                        Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(MaterialTheme.shapes.large)) {
                            CameraPreview(Modifier.fillMaxSize(), onTargetReady = vm::startScanning)
                        }
                        // Al salir de la pantalla se cancela el escaneo y se libera la cámara
                        DisposableEffect(Unit) { onDispose { vm.stopScanning() } }
                        Text("Apunta al código QR de la herramienta", Modifier.align(Alignment.CenterHorizontally))
                    } else {
                        PermissionCard(camera, "Para leer el QR de la herramienta necesitamos la cámara.")
                    }
                    if (s.lookingUp) LinearProgressIndicator(Modifier.fillMaxWidth())
                    ManualCode(onSubmit = vm::onCode)
                }
                else -> {
                    ElevatedCard(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp)) {
                            Text(tool.name, style = MaterialTheme.typography.titleLarge)
                            Text("Disponible · ${tool.code}", color = MaterialTheme.colorScheme.secondary)
                        }
                    }
                    Picker("Obra", s.projects, s.project, { it.name }, vm::selectProject)
                    Text("Fecha límite", style = MaterialTheme.typography.titleSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        s.dueOptions.forEach { o -> FilterChip(selected = o == s.due, onClick = { vm.selectDue(o) }, label = { Text(o.label) }) }
                    }
                    if (location.status != PermissionStatus.Granted) {
                        PermissionCard(location, "Opcional: guarda la ubicación para que el dueño sepa dónde está la herramienta.")
                    } else Text("Se guardará la ubicación GPS del préstamo.", style = MaterialTheme.typography.bodySmall)
                    Button(
                        onClick = { vm.confirm(useLocation = location.status == PermissionStatus.Granted) },
                        enabled = !s.isSubmitting, modifier = Modifier.fillMaxWidth().height(48.dp),
                    ) { Text(if (s.isSubmitting) "Guardando…" else "Tomar herramienta") }
                    TextButton(onClick = vm::rescan) { Text("Escanear otra") }
                }
            }
            s.error?.let {
                Text(it, color = MaterialTheme.colorScheme.error)
                if (s.tool == null) TextButton(onClick = vm::rescan) { Text("Escanear de nuevo") }
            }
        }
    }
}

@Composable
fun ManualCode(onSubmit: (String) -> Unit) {
    var code by remember { mutableStateOf("") }
    Row(verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(code, { code = it.uppercase() }, label = { Text("o escribe el código") }, singleLine = true, modifier = Modifier.weight(1f))
        TextButton(enabled = code.isNotBlank(), onClick = { onSubmit(code) }) { Text("Buscar") }
    }
}

@Composable
private fun Done(result: TakeToolUseCase.Result, onBack: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(Icons.Default.CheckCircle, null, Modifier.size(64.dp), tint = MaterialTheme.colorScheme.secondary)
        Text("¡Listo! Tienes ${result.loan.toolName}", style = MaterialTheme.typography.titleMedium)
        Text("Devuélvela antes de ${result.loan.dueAt.short()}")
        if (!result.savedLocation) Text("Se guardó sin ubicación.", style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(16.dp))
        Button(onClick = onBack) { Text("Volver al inicio") }
    }
}
