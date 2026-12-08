package com.tallerpro.app.presentation.requests

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.tallerpro.app.domain.model.*
import com.tallerpro.app.domain.usecase.*
import com.tallerpro.app.presentation.common.*
import com.tallerpro.app.presentation.materials.NumberField
import com.tallerpro.app.presentation.navigation.RequestDetailRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

// ------------------------- Nueva solicitud (trabajador) -------------------------

data class NewRequestUiState(
    val materials: List<Material> = emptyList(),
    val projects: List<Project> = emptyList(),
    val material: Material? = null,
    val project: Project? = null,
    val description: String = "",
    val quantity: String = "",
    val reason: String = "",
    val isSubmitting: Boolean = false,
    val error: String? = null,
    val done: Boolean = false,
)

@HiltViewModel
class NewRequestViewModel @Inject constructor(
    observeMaterials: ObserveMaterialsUseCase,
    private val getProjects: GetProjectsUseCase,
    private val createRequest: CreateRequestUseCase,
) : ViewModel() {
    private val _state = MutableStateFlow(NewRequestUiState())
    val state: StateFlow<NewRequestUiState> = _state.asStateFlow()

    init {
        observeMaterials().onEach { l -> _state.update { it.copy(materials = l) } }.launchIn(viewModelScope)
        viewModelScope.launch { getProjects().getOrNull()?.let { p -> _state.update { it.copy(projects = p) } } }
    }

    fun selectMaterial(m: Material) = _state.update { it.copy(material = m, description = if (it.description.isBlank()) m.name else it.description) }
    fun selectProject(p: Project) = _state.update { it.copy(project = p) }
    fun onDescription(v: String) = _state.update { it.copy(description = v, error = null) }
    fun onQuantity(v: String) = _state.update { it.copy(quantity = v, error = null) }
    fun onReason(v: String) = _state.update { it.copy(reason = v) }

    fun submit() {
        val s = _state.value
        _state.update { it.copy(isSubmitting = true, error = null) }
        viewModelScope.launch {
            when (val r = createRequest(s.description, s.quantity.toDoubleOrNull(), s.material?.id, s.project?.id, s.reason)) {
                is Outcome.Success -> _state.update { it.copy(isSubmitting = false, done = true) }
                is Outcome.Failure -> _state.update { it.copy(isSubmitting = false, error = r.error.toMessage()) }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewRequestScreen(onBack: () -> Unit, vm: NewRequestViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    LaunchedEffect(s.done) { if (s.done) onBack() }
    Scaffold(topBar = {
        TopAppBar(title = { Text("Pedir material") }, navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Atrás") } })
    }) { padding ->
        Column(Modifier.padding(padding).padding(16.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Picker("Material del catálogo (opcional)", s.materials, s.material, { it.name }, vm::selectMaterial)
            OutlinedTextField(s.description, vm::onDescription, label = { Text("¿Qué se necesita?") }, modifier = Modifier.fillMaxWidth())
            NumberField("Cantidad", s.quantity, vm::onQuantity)
            Picker("Obra (opcional)", s.projects, s.project, { it.name }, vm::selectProject)
            OutlinedTextField(s.reason, vm::onReason, label = { Text("Motivo (opcional)") }, modifier = Modifier.fillMaxWidth())
            s.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Button(onClick = vm::submit, enabled = !s.isSubmitting, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                Text(if (s.isSubmitting) "Enviando…" else "Enviar solicitud")
            }
        }
    }
}

// ------------------------- Listas -------------------------

/** Una sola clase para "mis solicitudes" (trabajador) y "pendientes" (dueño): cambia el caso de uso. */
abstract class RequestListViewModel : ViewModel() {
    private val _state = MutableStateFlow<LoadState<List<PurchaseRequest>>>(LoadState.Loading)
    val state: StateFlow<LoadState<List<PurchaseRequest>>> = _state.asStateFlow()
    protected abstract suspend fun fetch(): Outcome<List<PurchaseRequest>>

    fun load() {
        if (_state.value !is LoadState.Ready) _state.value = LoadState.Loading
        viewModelScope.launch {
            _state.value = when (val r = fetch()) {
                is Outcome.Success -> LoadState.Ready(r.data)
                is Outcome.Failure -> LoadState.Error(r.error.toMessage())
            }
        }
    }
}

@HiltViewModel
class MyRequestsViewModel @Inject constructor(private val mine: GetMyRequestsUseCase) : RequestListViewModel() {
    override suspend fun fetch() = mine()
}

@HiltViewModel
class OwnerRequestsViewModel @Inject constructor(private val pending: GetPendingRequestsUseCase) : RequestListViewModel() {
    override suspend fun fetch() = pending()
}

@Composable
fun MyRequestsScreen(onNew: () -> Unit, onOpen: (Int) -> Unit, vm: MyRequestsViewModel = hiltViewModel()) {
    RequestList("Mis solicitudes", "Aún no has pedido material.", vm, onOpen, onNew)
}

@Composable
fun OwnerRequestsScreen(onOpen: (Int) -> Unit, vm: OwnerRequestsViewModel = hiltViewModel()) {
    RequestList("Solicitudes pendientes", "No hay solicitudes por revisar.", vm, onOpen, null)
}

@Composable
private fun RequestList(title: String, empty: String, vm: RequestListViewModel, onOpen: (Int) -> Unit, onNew: (() -> Unit)?) {
    val s by vm.state.collectAsStateWithLifecycle()
    LifecycleResumeEffect(Unit) { vm.load(); onPauseOrDispose { } }
    Scaffold(floatingActionButton = { onNew?.let { FloatingActionButton(onClick = it) { Icon(Icons.Default.Add, "Nueva solicitud") } } }) { padding ->
        Column(Modifier.padding(padding)) {
            Text(title, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(16.dp))
            LoadStateContent(s, vm::load) { list ->
                if (list.isEmpty()) EmptyView(empty)
                else LazyColumn(contentPadding = PaddingValues(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(list, key = { it.id }) { r ->
                        ElevatedCard(Modifier.fillMaxWidth().clickable { onOpen(r.id) }) {
                            Column(Modifier.padding(16.dp)) {
                                Text("${r.quantity.clean()} × ${r.description}", style = MaterialTheme.typography.titleSmall)
                                Text("${r.requesterName} · ${r.createdAt.short()}", style = MaterialTheme.typography.bodySmall)
                                StatusLabel(r.status)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusLabel(status: RequestStatus) {
    val (text, color) = when (status) {
        RequestStatus.PENDING -> "Pendiente" to MaterialTheme.colorScheme.tertiary
        RequestStatus.APPROVED -> "Aprobada" to MaterialTheme.colorScheme.secondary
        RequestStatus.REJECTED -> "Rechazada" to MaterialTheme.colorScheme.error
    }
    Text(text, color = color, style = MaterialTheme.typography.labelLarge)
}

// ------------------------- Detalle (lo abre también la notificación) -------------------------

data class RequestDetailUiState(
    val request: LoadState<PurchaseRequest> = LoadState.Loading,
    val rejectReason: String = "",
    val isSubmitting: Boolean = false,
    val error: String? = null,
)

@HiltViewModel
class RequestDetailViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val getRequest: GetRequestUseCase,
    private val approve: ApproveRequestUseCase,
    private val reject: RejectRequestUseCase,
) : ViewModel() {
    private val id = savedState.toRoute<RequestDetailRoute>().id
    private val _state = MutableStateFlow(RequestDetailUiState())
    val state: StateFlow<RequestDetailUiState> = _state.asStateFlow()

    init { load() }

    fun load() {
        viewModelScope.launch {
            val r = getRequest(id)
            _state.update { it.copy(request = if (r is Outcome.Success) LoadState.Ready(r.data) else LoadState.Error((r as Outcome.Failure).error.toMessage())) }
        }
    }

    fun onReason(v: String) = _state.update { it.copy(rejectReason = v, error = null) }
    fun approve() = resolve { approve(id) }
    fun reject() = resolve { reject(id, _state.value.rejectReason) }

    private fun resolve(block: suspend () -> Outcome<PurchaseRequest>) {
        _state.update { it.copy(isSubmitting = true, error = null) }
        viewModelScope.launch {
            when (val r = block()) {
                is Outcome.Success -> _state.update { it.copy(isSubmitting = false, request = LoadState.Ready(r.data)) }
                is Outcome.Failure -> _state.update { it.copy(isSubmitting = false, error = r.error.toMessage()) }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RequestDetailScreen(@Suppress("UNUSED_PARAMETER") id: Int, isOwner: Boolean, onBack: () -> Unit, vm: RequestDetailViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    Scaffold(topBar = {
        TopAppBar(title = { Text("Solicitud") }, navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Atrás") } })
    }) { padding ->
        Box(Modifier.padding(padding)) {
            LoadStateContent(s.request, vm::load) { r ->
                Column(Modifier.padding(16.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatusLabel(r.status)
                    Text("${r.requesterName} pide ${r.quantity.clean()} × ${r.description}", style = MaterialTheme.typography.titleLarge)
                    r.projectName?.let { Text("Obra: $it") }
                    r.reason?.let { Text("Motivo: $it") }
                    Text("Fecha: ${r.createdAt.short()}", style = MaterialTheme.typography.bodySmall)
                    r.rejectReason?.let { Text("Motivo del rechazo: $it", color = MaterialTheme.colorScheme.error) }
                    if (isOwner && r.status == RequestStatus.PENDING) {
                        OutlinedTextField(s.rejectReason, vm::onReason, label = { Text("Motivo si rechazas") }, modifier = Modifier.fillMaxWidth())
                        s.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = vm::reject, enabled = !s.isSubmitting, modifier = Modifier.weight(1f)) { Text("Rechazar") }
                            Button(onClick = vm::approve, enabled = !s.isSubmitting, modifier = Modifier.weight(1f)) { Text("Aprobar") }
                        }
                    }
                }
            }
        }
    }
}
