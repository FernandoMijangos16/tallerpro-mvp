package com.tallerpro.app.presentation.materials

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.tallerpro.app.domain.model.*
import com.tallerpro.app.domain.repository.NetworkMonitor
import com.tallerpro.app.domain.usecase.*
import com.tallerpro.app.presentation.common.*
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

data class MaterialsUiState(
    val items: List<Material> = emptyList(),
    val isRefreshing: Boolean = true,
    val offline: Boolean = false,
    val error: String? = null,
    val message: String? = null,
)

/** Inventario de material: caché en Room + refresco al volver la red. El dueño crea, edita y registra entradas. */
@HiltViewModel
class MaterialsViewModel @Inject constructor(
    observeMaterials: ObserveMaterialsUseCase,
    private val refreshMaterials: RefreshMaterialsUseCase,
    private val saveMaterial: SaveMaterialUseCase,
    private val registerMovement: RegisterMovementUseCase,
    network: NetworkMonitor,
) : ViewModel() {
    private val _state = MutableStateFlow(MaterialsUiState())
    val state: StateFlow<MaterialsUiState> = _state.asStateFlow()

    init {
        observeMaterials().onEach { list -> _state.update { it.copy(items = list) } }.launchIn(viewModelScope)
        network.isOnline.filter { it }.onEach { refresh() }.launchIn(viewModelScope)
    }

    fun refresh() {
        _state.update { it.copy(isRefreshing = true) }
        viewModelScope.launch {
            val r = refreshMaterials()
            _state.update {
                if (r is Outcome.Failure) it.copy(isRefreshing = false, offline = r.error == DataError.Network, error = r.error.toMessage())
                else it.copy(isRefreshing = false, offline = false, error = null)
            }
        }
    }

    fun save(id: Int?, name: String, unit: String, stock: Double, min: Double, cost: Double) = run { saveMaterial(id, name, unit, stock, min, cost) }

    /** Proceso 2: el dueño registra la compra recibida (entrada). */
    fun registerIn(material: Material, quantity: Double?) = run { registerMovement(material, MovementType.IN, quantity, null, "Compra recibida") }

    fun messageShown() = _state.update { it.copy(message = null) }

    private fun run(block: suspend () -> Outcome<*>) {
        viewModelScope.launch {
            val r = block()
            _state.update { it.copy(message = if (r is Outcome.Failure) r.error.toMessage() else "Guardado") }
        }
    }
}

@Composable
fun MaterialsScreen(isOwner: Boolean, onRegisterOut: () -> Unit, vm: MaterialsViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var form by remember { mutableStateOf<Material?>(null) }
    var creating by remember { mutableStateOf(false) }
    var entryFor by remember { mutableStateOf<Material?>(null) }
    LaunchedEffect(s.message) { s.message?.let { snackbar.showSnackbar(it); vm.messageShown() } }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        floatingActionButton = { if (isOwner) FloatingActionButton(onClick = { creating = true }) { Icon(Icons.Default.Add, "Nuevo material") } },
    ) { padding ->
        Column(Modifier.padding(padding)) {
            if (s.offline && s.items.isNotEmpty()) OfflineBanner()
            when {
                s.items.isEmpty() && s.isRefreshing -> LoadingView()
                s.items.isEmpty() && s.error != null -> ErrorView(s.error!!, vm::refresh)
                s.items.isEmpty() -> EmptyView("Aún no hay materiales.")
                else -> LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Material", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
                            Button(onClick = onRegisterOut) { Text("Registrar salida") }
                        }
                    }
                    items(s.items, key = { it.id }) { m ->
                        ElevatedCard(Modifier.fillMaxWidth().clickable(enabled = isOwner) { form = m }) {
                            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(m.name, style = MaterialTheme.typography.titleSmall)
                                    Text("${m.stock.clean()} ${m.unit} · mínimo ${m.minStock.clean()} · \$${m.unitCost.clean()} c/u",
                                        style = MaterialTheme.typography.bodySmall)
                                }
                                if (m.lowStock) Icon(Icons.Default.Warning, "Stock bajo", tint = MaterialTheme.colorScheme.error)
                                if (isOwner) TextButton(onClick = { entryFor = m }) { Text("Entrada") }
                            }
                        }
                    }
                }
            }
        }
    }

    if (creating || form != null) MaterialFormDialog(form, onDismiss = { creating = false; form = null }) { name, unit, stock, min, cost ->
        vm.save(form?.id, name, unit, stock, min, cost); creating = false; form = null
    }
    entryFor?.let { m ->
        var qty by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { entryFor = null },
            title = { Text("Entrada de ${m.name}") },
            text = { NumberField("Cantidad (${m.unit})", qty) { qty = it } },
            confirmButton = { TextButton(onClick = { vm.registerIn(m, qty.toDoubleOrNull()); entryFor = null }) { Text("Registrar") } },
            dismissButton = { TextButton(onClick = { entryFor = null }) { Text("Cancelar") } },
        )
    }
}

@Composable
private fun MaterialFormDialog(initial: Material?, onDismiss: () -> Unit, onSave: (String, String, Double, Double, Double) -> Unit) {
    var name by remember { mutableStateOf(initial?.name.orEmpty()) }
    var unit by remember { mutableStateOf(initial?.unit ?: "pieza") }
    var stock by remember { mutableStateOf(initial?.stock?.clean() ?: "0") }
    var min by remember { mutableStateOf(initial?.minStock?.clean() ?: "0") }
    var cost by remember { mutableStateOf(initial?.unitCost?.clean() ?: "0") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Nuevo material" else "Editar material") },
        text = {
            Column {
                OutlinedTextField(name, { name = it }, label = { Text("Nombre") }, singleLine = true)
                OutlinedTextField(unit, { unit = it }, label = { Text("Unidad (pieza, hoja, litro…)") }, singleLine = true)
                if (initial == null) NumberField("Stock inicial", stock) { stock = it }
                NumberField("Stock mínimo", min) { min = it }
                NumberField("Costo unitario (\$)", cost) { cost = it }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(name, unit, stock.toDoubleOrNull() ?: 0.0, min.toDoubleOrNull() ?: 0.0, cost.toDoubleOrNull() ?: 0.0) }) { Text("Guardar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}

@Composable
fun NumberField(label: String, value: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value, { v -> onChange(v.filter { it.isDigit() || it == '.' }) }, label = { Text(label) }, singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
    )
}
