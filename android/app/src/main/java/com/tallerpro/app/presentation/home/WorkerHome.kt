package com.tallerpro.app.presentation.home

import android.Manifest
import android.os.Build
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.tallerpro.app.domain.model.Loan
import com.tallerpro.app.domain.model.Outcome
import com.tallerpro.app.domain.usecase.GetMyLoansUseCase
import com.tallerpro.app.domain.usecase.ObserveSessionUseCase
import com.tallerpro.app.presentation.common.*
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

data class WorkerHomeUiState(val name: String = "", val loans: LoadState<List<Loan>> = LoadState.Loading)

@HiltViewModel
class WorkerHomeViewModel @Inject constructor(
    observeSession: ObserveSessionUseCase,
    private val getMyLoans: GetMyLoansUseCase,
) : ViewModel() {
    private val loans = MutableStateFlow<LoadState<List<Loan>>>(LoadState.Loading)

    val state: StateFlow<WorkerHomeUiState> = combine(observeSession(), loans) { s, l ->
        WorkerHomeUiState(s?.user?.name?.substringBefore(' ').orEmpty(), l)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), WorkerHomeUiState())

    fun load() {
        if (loans.value !is LoadState.Ready) loans.value = LoadState.Loading
        viewModelScope.launch {
            loans.value = when (val r = getMyLoans()) {
                is Outcome.Success -> LoadState.Ready(r.data)
                is Outcome.Failure -> LoadState.Error(r.error.toMessage())
            }
        }
    }
}

@Composable
fun WorkerHomeScreen(
    onTake: () -> Unit,
    onReturn: (Loan) -> Unit,
    onMovement: () -> Unit,
    onNewRequest: () -> Unit,
    vm: WorkerHomeViewModel = hiltViewModel(),
) {
    val s by vm.state.collectAsStateWithLifecycle()
    LifecycleResumeEffect(Unit) { vm.load(); onPauseOrDispose { } } // recarga al volver a la pantalla

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Text("Hola, ${s.name}", style = MaterialTheme.typography.headlineSmall) }
        item { NotificationPermissionPrompt() }
        item {
            Button(onClick = onTake, modifier = Modifier.fillMaxWidth().height(64.dp)) {
                Icon(Icons.Default.QrCodeScanner, null); Spacer(Modifier.width(8.dp)); Text("Escanear herramienta")
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onMovement, modifier = Modifier.weight(1f)) { Text("Salida de material") }
                OutlinedButton(onClick = onNewRequest, modifier = Modifier.weight(1f)) { Text("Pedir material") }
            }
        }
        item { Text("Mis préstamos", style = MaterialTheme.typography.titleMedium) }
        when (val l = s.loans) {
            LoadState.Loading -> item { Box(Modifier.fillMaxWidth().padding(24.dp), Alignment.Center) { CircularProgressIndicator() } }
            is LoadState.Error -> item { ErrorView(l.message, vm::load, Modifier.height(220.dp)) }
            is LoadState.Ready -> if (l.data.isEmpty()) {
                item { Text("No tienes herramientas prestadas.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
            } else items(l.data, key = { it.id }) { loan -> LoanCard(loan) { onReturn(loan) } }
        }
    }
}

@Composable
private fun LoanCard(loan: Loan, onReturn: () -> Unit) {
    val color = if (loan.overdue) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceVariant
    Card(colors = CardDefaults.cardColors(containerColor = color)) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(loan.toolName, style = MaterialTheme.typography.titleSmall)
                Text("${loan.projectName ?: "Sin obra"} · ${if (loan.overdue) "venció" else "vence"} ${loan.dueAt.short()}",
                    style = MaterialTheme.typography.bodySmall)
            }
            TextButton(onClick = onReturn) { Text("Devolver") }
        }
    }
}

/** Pide POST_NOTIFICATIONS en contexto (Android 13+), explicando para qué sirve. */
@Composable
fun NotificationPermissionPrompt() {
    if (Build.VERSION.SDK_INT < 33) return
    val handle = rememberPermission(Manifest.permission.POST_NOTIFICATIONS)
    if (handle.status == PermissionStatus.Granted) return
    PermissionCard(handle, "Activa los avisos para saber cuándo vence un préstamo y cuándo responden tus solicitudes.")
}
