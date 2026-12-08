package com.tallerpro.app.presentation.loans

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.tallerpro.app.domain.model.Loan
import com.tallerpro.app.domain.model.Outcome
import com.tallerpro.app.domain.usecase.GetLoanUseCase
import com.tallerpro.app.domain.usecase.GetWorkshopLoansUseCase
import com.tallerpro.app.presentation.common.*
import com.tallerpro.app.presentation.navigation.LoanDetailRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class OwnerLoansUiState(val onlyOverdue: Boolean = false, val loans: LoadState<List<Loan>> = LoadState.Loading)

@HiltViewModel
class OwnerLoansViewModel @Inject constructor(private val getLoans: GetWorkshopLoansUseCase) : ViewModel() {
    private val _state = MutableStateFlow(OwnerLoansUiState())
    val state: StateFlow<OwnerLoansUiState> = _state.asStateFlow()

    fun setOverdue(only: Boolean) { _state.update { it.copy(onlyOverdue = only) }; load() }

    fun load() {
        _state.update { it.copy(loans = if (it.loans is LoadState.Ready) it.loans else LoadState.Loading) }
        viewModelScope.launch {
            val r = getLoans(_state.value.onlyOverdue)
            _state.update { it.copy(loans = if (r is Outcome.Success) LoadState.Ready(r.data) else LoadState.Error((r as Outcome.Failure).error.toMessage())) }
        }
    }
}

@Composable
fun OwnerLoansScreen(onOpen: (Int) -> Unit, vm: OwnerLoansViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    LifecycleResumeEffect(Unit) { vm.load(); onPauseOrDispose { } }
    Column(Modifier.fillMaxSize()) {
        Text("Préstamos", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(16.dp))
        Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = !s.onlyOverdue, onClick = { vm.setOverdue(false) }, label = { Text("Activos") })
            FilterChip(selected = s.onlyOverdue, onClick = { vm.setOverdue(true) }, label = { Text("Vencidos") })
        }
        LoadStateContent(s.loans, vm::load) { loans ->
            if (loans.isEmpty()) EmptyView(if (s.onlyOverdue) "No hay préstamos vencidos." else "No hay herramientas prestadas.")
            else LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(loans, key = { it.id }) { loan ->
                    val colors = if (loan.overdue) CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer) else CardDefaults.cardColors()
                    Card(Modifier.fillMaxWidth().clickable { onOpen(loan.id) }, colors = colors) {
                        Column(Modifier.padding(16.dp)) {
                            Text("${loan.toolName} · ${loan.workerName}", style = MaterialTheme.typography.titleSmall)
                            Text("${loan.projectName ?: "Sin obra"} · ${if (loan.overdue) "venció" else "vence"} ${loan.dueAt.short()}",
                                style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }
}

@HiltViewModel
class LoanDetailViewModel @Inject constructor(savedState: SavedStateHandle, private val getLoan: GetLoanUseCase) : ViewModel() {
    private val id = savedState.toRoute<LoanDetailRoute>().id
    private val _state = MutableStateFlow<LoadState<Loan>>(LoadState.Loading)
    val state: StateFlow<LoadState<Loan>> = _state.asStateFlow()

    init { load() }

    fun load() {
        _state.value = LoadState.Loading
        viewModelScope.launch {
            _state.value = when (val r = getLoan(id)) {
                is Outcome.Success -> LoadState.Ready(r.data)
                is Outcome.Failure -> LoadState.Error(r.error.toMessage())
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LoanDetailScreen(@Suppress("UNUSED_PARAMETER") id: Int, onBack: () -> Unit, vm: LoanDetailViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    Scaffold(topBar = {
        TopAppBar(title = { Text("Préstamo") }, navigationIcon = {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Atrás") }
        })
    }) { padding ->
        Box(Modifier.padding(padding)) {
            LoadStateContent(s, vm::load) { loan ->
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(loan.toolName, style = MaterialTheme.typography.headlineSmall)
                    if (loan.overdue) Text("VENCIDO", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelLarge)
                    Text("Trabajador: ${loan.workerName}")
                    Text("Obra: ${loan.projectName ?: "Sin obra"}")
                    Text("Salió: ${loan.takenAt.short()}")
                    Text("Fecha límite: ${loan.dueAt.short()}")
                    Text(loan.returnedAt?.let { "Devuelta: ${it.short()}${if (loan.hasPhoto) " (con foto)" else ""}" } ?: "Aún no se devuelve")
                    loan.location?.let { p ->
                        OutlinedButton(onClick = {
                            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("geo:${p.latitude},${p.longitude}?q=${p.latitude},${p.longitude}(${loan.toolName})"))) }
                        }) { Text("Ver ubicación en el mapa") }
                    }
                }
            }
        }
    }
}
