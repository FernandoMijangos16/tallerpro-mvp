package com.tallerpro.app.presentation.tools

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.tallerpro.app.domain.model.DataError
import com.tallerpro.app.domain.model.Outcome
import com.tallerpro.app.domain.model.Tool
import com.tallerpro.app.domain.model.ToolStatus
import com.tallerpro.app.domain.repository.NetworkMonitor
import com.tallerpro.app.domain.usecase.*
import com.tallerpro.app.presentation.common.*
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ToolsUiState(
    val items: List<Tool> = emptyList(),
    val isRefreshing: Boolean = true,
    val offline: Boolean = false,
    val error: String? = null,     // solo se muestra en pantalla completa si no hay nada en caché
    val message: String? = null,   // avisos cortos (snackbar)
)

/** Catálogo de herramientas: lee de Room (funciona sin red) y se refresca al abrir y al volver la conexión. */
@HiltViewModel
class ToolsViewModel @Inject constructor(
    observeTools: ObserveToolsUseCase,
    private val refreshTools: RefreshToolsUseCase,
    private val saveTool: SaveToolUseCase,
    private val setMaintenance: SetToolMaintenanceUseCase,
    private val deleteTool: DeleteToolUseCase,
    network: NetworkMonitor,
) : ViewModel() {
    private val _state = MutableStateFlow(ToolsUiState())
    val state: StateFlow<ToolsUiState> = _state.asStateFlow()

    init {
        observeTools().onEach { list -> _state.update { it.copy(items = list) } }.launchIn(viewModelScope)
        network.isOnline.filter { it }.onEach { refresh() }.launchIn(viewModelScope)
    }

    fun refresh() {
        _state.update { it.copy(isRefreshing = true) }
        viewModelScope.launch {
            val r = refreshTools()
            _state.update {
                when (r) {
                    is Outcome.Success -> it.copy(isRefreshing = false, offline = false, error = null)
                    is Outcome.Failure -> it.copy(isRefreshing = false, offline = r.error == DataError.Network, error = r.error.toMessage())
                }
            }
        }
    }

    fun save(id: Int?, name: String, description: String) = run { saveTool(id, name, description) }
    fun toggleMaintenance(tool: Tool) = run { setMaintenance(tool.id, tool.status != ToolStatus.MAINTENANCE) }
    fun delete(tool: Tool) = run { deleteTool(tool.id) }
    fun messageShown() = _state.update { it.copy(message = null) }

    private fun run(block: suspend () -> Outcome<*>) {
        viewModelScope.launch {
            val msg = when (val r = block()) {
                is Outcome.Success -> "Listo"
                is Outcome.Failure -> r.error.toMessage()
            }
            _state.update { it.copy(message = msg) }
        }
    }
}

@Composable
fun ToolsScreen(isOwner: Boolean, vm: ToolsViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<Tool?>(null) }
    var creating by remember { mutableStateOf(false) }
    var detail by remember { mutableStateOf<Tool?>(null) }
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(s.message) { s.message?.let { snackbar.showSnackbar(it); vm.messageShown() } }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        floatingActionButton = { if (isOwner) FloatingActionButton(onClick = { creating = true }) { Icon(Icons.Default.Add, "Nueva herramienta") } },
    ) { padding ->
        Column(Modifier.padding(padding)) {
            if (s.offline && s.items.isNotEmpty()) OfflineBanner()
            when {
                s.items.isEmpty() && s.isRefreshing -> LoadingView()
                s.items.isEmpty() && s.error != null -> ErrorView(s.error!!, vm::refresh)
                s.items.isEmpty() -> EmptyView("Aún no hay herramientas registradas.")
                else -> LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    item { Text("Herramientas", style = MaterialTheme.typography.headlineSmall) }
                    items(s.items, key = { it.id }) { tool ->
                        ToolRow(tool, Modifier.clickable(enabled = isOwner) { detail = tool })
                    }
                }
            }
        }
    }

    if (creating || editing != null) ToolFormDialog(
        initial = editing,
        onDismiss = { creating = false; editing = null },
        onSave = { name, desc -> vm.save(editing?.id, name, desc); creating = false; editing = null },
    )
    detail?.let { tool ->
        AlertDialog(
            onDismissRequest = { detail = null },
            title = { Text(tool.name) },
            text = {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    QrImage(tool.code)
                    Text(tool.code, style = MaterialTheme.typography.titleMedium)
                    Text("Imprime este QR y pégalo en la herramienta.", style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(8.dp))
                    Row {
                        TextButton(onClick = { editing = tool; detail = null }) { Text("Editar") }
                        TextButton(enabled = tool.status != ToolStatus.LOANED, onClick = { vm.toggleMaintenance(tool); detail = null }) {
                            Text(if (tool.status == ToolStatus.MAINTENANCE) "Disponible" else "Mantenimiento")
                        }
                        TextButton(enabled = tool.status != ToolStatus.LOANED, onClick = { vm.delete(tool); detail = null }) { Text("Baja") }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { detail = null }) { Text("Cerrar") } },
        )
    }
}

@Composable
fun ToolRow(tool: Tool, modifier: Modifier = Modifier) {
    val (label, color) = when (tool.status) {
        ToolStatus.AVAILABLE -> "Disponible" to MaterialTheme.colorScheme.secondary
        ToolStatus.LOANED -> "Prestada" to MaterialTheme.colorScheme.primary
        ToolStatus.MAINTENANCE -> "Mantenimiento" to MaterialTheme.colorScheme.outline
    }
    ElevatedCard(modifier.fillMaxWidth()) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(tool.name, style = MaterialTheme.typography.titleSmall)
                Text(
                    if (tool.status == ToolStatus.LOANED) "La tiene ${tool.holderName} · vence ${tool.dueAt?.short()}" else tool.code,
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(label, color = color, style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
private fun ToolFormDialog(initial: Tool?, onDismiss: () -> Unit, onSave: (String, String) -> Unit) {
    var name by remember { mutableStateOf(initial?.name.orEmpty()) }
    var desc by remember { mutableStateOf(initial?.description.orEmpty()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Nueva herramienta" else "Editar herramienta") },
        text = {
            Column {
                OutlinedTextField(name, { name = it }, label = { Text("Nombre") }, singleLine = true)
                OutlinedTextField(desc, { desc = it }, label = { Text("Descripción (opcional)") })
                if (initial == null) Text("El código del QR se genera solo.", style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = { TextButton(enabled = name.trim().length >= 2, onClick = { onSave(name, desc) }) { Text("Guardar") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}
