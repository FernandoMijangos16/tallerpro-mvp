package com.tallerpro.app.presentation.projects

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.tallerpro.app.domain.model.Outcome
import com.tallerpro.app.domain.model.Project
import com.tallerpro.app.domain.model.ProjectCost
import com.tallerpro.app.domain.usecase.*
import com.tallerpro.app.presentation.common.*
import com.tallerpro.app.presentation.navigation.ProjectCostRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ProjectsUiState(val projects: LoadState<List<Project>> = LoadState.Loading, val message: String? = null)

@HiltViewModel
class ProjectsViewModel @Inject constructor(
    private val getProjects: GetProjectsUseCase,
    private val saveProject: SaveProjectUseCase,
    private val closeProject: CloseProjectUseCase,
) : ViewModel() {
    private val _state = MutableStateFlow(ProjectsUiState())
    val state: StateFlow<ProjectsUiState> = _state.asStateFlow()

    init { load() }

    fun load() {
        viewModelScope.launch {
            val r = getProjects()
            _state.update { it.copy(projects = if (r is Outcome.Success) LoadState.Ready(r.data) else LoadState.Error((r as Outcome.Failure).error.toMessage())) }
        }
    }

    fun save(id: Int?, name: String, client: String, address: String) = after { saveProject(id, name, client, address) }
    fun close(p: Project) = after { closeProject(p.id) }
    fun messageShown() = _state.update { it.copy(message = null) }

    private fun after(block: suspend () -> Outcome<*>) {
        viewModelScope.launch {
            val r = block()
            _state.update { it.copy(message = if (r is Outcome.Failure) r.error.toMessage() else "Guardado") }
            load()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProjectsScreen(onBack: () -> Unit, onCost: (Int) -> Unit, vm: ProjectsViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var editing by remember { mutableStateOf<Project?>(null) }
    var creating by remember { mutableStateOf(false) }
    LaunchedEffect(s.message) { s.message?.let { snackbar.showSnackbar(it); vm.messageShown() } }

    Scaffold(
        topBar = { TopAppBar(title = { Text("Obras") }, navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Atrás") } }) },
        snackbarHost = { SnackbarHost(snackbar) },
        floatingActionButton = { FloatingActionButton(onClick = { creating = true }) { Icon(Icons.Default.Add, "Nueva obra") } },
    ) { padding ->
        Box(Modifier.padding(padding)) {
            LoadStateContent(s.projects, vm::load) { list ->
                if (list.isEmpty()) EmptyView("No hay obras activas.")
                else LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(list, key = { it.id }) { p ->
                        ElevatedCard(Modifier.fillMaxWidth().clickable { onCost(p.id) }) {
                            Column(Modifier.padding(16.dp)) {
                                Text(p.name, style = MaterialTheme.typography.titleSmall)
                                Text(listOfNotNull(p.client, p.address).joinToString(" · ").ifBlank { "Sin datos del cliente" }, style = MaterialTheme.typography.bodySmall)
                                Row {
                                    TextButton(onClick = { onCost(p.id) }) { Text("Costo") }
                                    TextButton(onClick = { editing = p }) { Text("Editar") }
                                    TextButton(onClick = { vm.close(p) }) { Text("Cerrar obra") }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (creating || editing != null) {
        var name by remember { mutableStateOf(editing?.name.orEmpty()) }
        var client by remember { mutableStateOf(editing?.client.orEmpty()) }
        var address by remember { mutableStateOf(editing?.address.orEmpty()) }
        AlertDialog(
            onDismissRequest = { creating = false; editing = null },
            title = { Text(if (editing == null) "Nueva obra" else "Editar obra") },
            text = {
                Column {
                    OutlinedTextField(name, { name = it }, label = { Text("Nombre") }, singleLine = true)
                    OutlinedTextField(client, { client = it }, label = { Text("Cliente") }, singleLine = true)
                    OutlinedTextField(address, { address = it }, label = { Text("Dirección") }, singleLine = true)
                }
            },
            confirmButton = { TextButton(onClick = { vm.save(editing?.id, name, client, address); creating = false; editing = null }) { Text("Guardar") } },
            dismissButton = { TextButton(onClick = { creating = false; editing = null }) { Text("Cancelar") } },
        )
    }
}

@HiltViewModel
class ProjectCostViewModel @Inject constructor(savedState: SavedStateHandle, private val getCost: GetProjectCostUseCase) : ViewModel() {
    private val id = savedState.toRoute<ProjectCostRoute>().id
    private val _state = MutableStateFlow<LoadState<ProjectCost>>(LoadState.Loading)
    val state: StateFlow<LoadState<ProjectCost>> = _state.asStateFlow()

    init { load() }

    fun load() {
        _state.value = LoadState.Loading
        viewModelScope.launch {
            _state.value = when (val r = getCost(id)) {
                is Outcome.Success -> LoadState.Ready(r.data)
                is Outcome.Failure -> LoadState.Error(r.error.toMessage())
            }
        }
    }
}

/** HU-16: cuánto material (en pesos) se ha cargado a la obra. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProjectCostScreen(@Suppress("UNUSED_PARAMETER") id: Int, onBack: () -> Unit, vm: ProjectCostViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    Scaffold(topBar = {
        TopAppBar(title = { Text("Costo de material") }, navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Atrás") } })
    }) { padding ->
        Box(Modifier.padding(padding)) {
            LoadStateContent(s, vm::load) { cost ->
                LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    item {
                        Text(cost.project.name, style = MaterialTheme.typography.headlineSmall)
                        Text("Total: \$${cost.total.clean()}", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.height(8.dp))
                        if (cost.items.isEmpty()) Text("Aún no sale material para esta obra.")
                    }
                    items(cost.items) { item ->
                        ListItem(
                            headlineContent = { Text(item.materialName) },
                            supportingContent = { Text("${item.quantity.clean()} ${item.unit}") },
                            trailingContent = { Text("\$${item.cost.clean()}") },
                        )
                    }
                }
            }
        }
    }
}
