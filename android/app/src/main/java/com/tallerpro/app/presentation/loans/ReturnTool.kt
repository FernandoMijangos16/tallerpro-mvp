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
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.tallerpro.app.domain.model.Outcome
import com.tallerpro.app.domain.repository.PreviewTarget
import com.tallerpro.app.domain.usecase.ReturnToolUseCase
import com.tallerpro.app.domain.usecase.ScanToolCodeUseCase
import com.tallerpro.app.domain.usecase.TakePhotoUseCase
import com.tallerpro.app.presentation.common.*
import com.tallerpro.app.presentation.navigation.ReturnToolRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ReturnToolUiState(
    val toolName: String,
    val verified: Boolean = false,  // el QR leído coincide con la herramienta del préstamo
    val note: String = "",
    val isSubmitting: Boolean = false,
    val error: String? = null,
    val done: Boolean = false,
)

/** Proceso 1 · paso 5: verificar con el QR, tomar foto del estado y devolver. */
@HiltViewModel
class ReturnToolViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val scanToolCode: ScanToolCodeUseCase,
    private val takePhoto: TakePhotoUseCase,
    private val returnTool: ReturnToolUseCase,
) : ViewModel() {
    private val route = savedState.toRoute<ReturnToolRoute>()
    private val _state = MutableStateFlow(ReturnToolUiState(route.toolName))
    val state: StateFlow<ReturnToolUiState> = _state.asStateFlow()
    private var scanJob: Job? = null

    fun startCamera(target: PreviewTarget) {
        scanJob?.cancel()
        // La cámara sigue abierta después de verificar porque se usa para la foto
        scanJob = scanToolCode(target)
            .onEach { code ->
                if (code == route.toolCode) _state.update { it.copy(verified = true, error = null) }
                else if (!_state.value.verified) _state.update { it.copy(error = "Ese QR no es de ${route.toolName}") }
            }
            .catch { _state.update { it.copy(error = "No se pudo abrir la cámara") } }
            .launchIn(viewModelScope)
    }

    fun stopCamera() { scanJob?.cancel(); scanJob = null }
    fun onNote(v: String) = _state.update { it.copy(note = v) }
    fun verifyManually(code: String) = _state.update {
        if (code.trim() == route.toolCode) it.copy(verified = true, error = null) else it.copy(error = "Ese código no es de ${route.toolName}")
    }

    fun submit(withPhoto: Boolean) {
        _state.update { it.copy(isSubmitting = true, error = null) }
        viewModelScope.launch {
            val photo = if (withPhoto) {
                when (val p = takePhoto()) {
                    is Outcome.Success -> p.data
                    is Outcome.Failure -> { _state.update { it.copy(isSubmitting = false, error = p.error.toMessage()) }; return@launch }
                }
            } else null
            when (val r = returnTool(route.loanId, photo, _state.value.note)) {
                is Outcome.Success -> { stopCamera(); _state.update { it.copy(isSubmitting = false, done = true) } }
                is Outcome.Failure -> _state.update { it.copy(isSubmitting = false, error = r.error.toMessage()) }
            }
        }
    }

    override fun onCleared() { stopCamera() }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReturnToolScreen(@Suppress("UNUSED_PARAMETER") route: ReturnToolRoute, onBack: () -> Unit, vm: ReturnToolViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    val camera = rememberPermission(Manifest.permission.CAMERA)
    Scaffold(topBar = {
        TopAppBar(title = { Text("Devolver ${s.toolName}") }, navigationIcon = {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Atrás") }
        })
    }) { padding ->
        Column(Modifier.padding(padding).padding(16.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (s.done) {
                Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Default.CheckCircle, null, Modifier.size(64.dp), tint = MaterialTheme.colorScheme.secondary)
                    Text("Herramienta devuelta. ¡Gracias!", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(16.dp))
                    Button(onClick = onBack) { Text("Volver") }
                }
                return@Column
            }
            if (camera.status == PermissionStatus.Granted) {
                Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(MaterialTheme.shapes.large)) {
                    CameraPreview(Modifier.fillMaxSize(), onTargetReady = vm::startCamera)
                }
                DisposableEffect(Unit) { onDispose { vm.stopCamera() } }
                Text(
                    if (s.verified) "Código verificado. Encuadra la herramienta y toma la foto." else "1. Escanea el QR de la herramienta",
                    color = if (s.verified) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurface,
                )
            } else {
                PermissionCard(camera, "La cámara sirve para verificar el QR y tomar la foto de evidencia.")
            }
            if (!s.verified) ManualCode(onSubmit = vm::verifyManually)
            OutlinedTextField(s.note, vm::onNote, label = { Text("Nota (opcional): estado, daños…") }, modifier = Modifier.fillMaxWidth())
            s.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Button(
                onClick = { vm.submit(withPhoto = camera.status == PermissionStatus.Granted) },
                enabled = s.verified && !s.isSubmitting, modifier = Modifier.fillMaxWidth().height(48.dp),
            ) {
                Text(when {
                    s.isSubmitting -> "Enviando…"
                    camera.status == PermissionStatus.Granted -> "Tomar foto y devolver"
                    else -> "Devolver sin foto"
                })
            }
        }
    }
}
