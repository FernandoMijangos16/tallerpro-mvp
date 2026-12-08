package com.tallerpro.app.presentation.common

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Inbox
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import android.app.Activity
import android.content.pm.PackageManager
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.tallerpro.app.domain.model.DataError
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Estado de una pantalla que carga datos: cargando, error con mensaje o lista/datos listos. */
sealed interface LoadState<out T> {
    data object Loading : LoadState<Nothing>
    data class Error(val message: String) : LoadState<Nothing>
    data class Ready<T>(val data: T) : LoadState<T>
}

/** Traduce los errores del dominio a mensajes para el usuario. */
fun DataError.toMessage(): String = when (this) {
    DataError.Network -> "Sin conexión. Revisa tu internet e intenta de nuevo."
    DataError.Unauthorized -> "Tu sesión expiró. Vuelve a iniciar sesión."
    DataError.Forbidden -> "Tu rol no tiene permiso para esto."
    is DataError.Validation -> message
    is DataError.Server -> message
    is DataError.Hardware -> message
    DataError.Unknown -> "Ocurrió un error inesperado."
}

private val dateFmt = DateTimeFormatter.ofPattern("d MMM, HH:mm", Locale("es", "MX"))
fun Instant.short(): String = dateFmt.format(atZone(ZoneId.systemDefault()))

@Composable
fun LoadingView(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
}

@Composable
fun ErrorView(message: String, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxSize().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Icon(Icons.Default.ErrorOutline, null, Modifier.size(48.dp), tint = MaterialTheme.colorScheme.error)
        Spacer(Modifier.height(12.dp))
        Text(message, textAlign = TextAlign.Center)
        Spacer(Modifier.height(16.dp))
        Button(onClick = onRetry) { Text("Reintentar") }
    }
}

@Composable
fun EmptyView(message: String, modifier: Modifier = Modifier, action: (@Composable () -> Unit)? = null) {
    Column(modifier.fillMaxSize().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Icon(Icons.Default.Inbox, null, Modifier.size(48.dp), tint = MaterialTheme.colorScheme.outline)
        Spacer(Modifier.height(12.dp))
        Text(message, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
        action?.let { Spacer(Modifier.height(16.dp)); it() }
    }
}

@Composable
fun OfflineBanner() {
    Surface(color = MaterialTheme.colorScheme.secondaryContainer, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.CloudOff, null, Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Sin conexión: mostrando datos guardados", style = MaterialTheme.typography.bodySmall)
        }
    }
}

/** Genérico para cualquier pantalla con LoadState. */
@Composable
fun <T> LoadStateContent(state: LoadState<T>, onRetry: () -> Unit, content: @Composable (T) -> Unit) {
    when (state) {
        LoadState.Loading -> LoadingView()
        is LoadState.Error -> ErrorView(state.message, onRetry)
        is LoadState.Ready -> content(state.data)
    }
}

// ------------------------- Permisos en tiempo de ejecución -------------------------

enum class PermissionStatus { Granted, NotAsked, Denied, PermanentlyDenied }

class PermissionHandle(val status: PermissionStatus, val request: () -> Unit)

/**
 * Pide un permiso en contexto y distingue el rechazo normal del permanente
 * (cuando Android ya no muestra el diálogo: hay que mandar a Ajustes).
 */
@Composable
fun rememberPermission(permission: String): PermissionHandle {
    val context = LocalContext.current
    val activity = context as? Activity
    fun granted() = ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
    var status by remember { mutableStateOf(if (granted()) PermissionStatus.Granted else PermissionStatus.NotAsked) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        status = when {
            ok -> PermissionStatus.Granted
            activity != null && ActivityCompat.shouldShowRequestPermissionRationale(activity, permission) -> PermissionStatus.Denied
            else -> PermissionStatus.PermanentlyDenied
        }
    }
    // Si el usuario lo activó en Ajustes y regresa, se detecta al volver a la pantalla
    LifecycleResumeEffect(permission) {
        if (granted()) status = PermissionStatus.Granted
        onPauseOrDispose { }
    }
    return PermissionHandle(status) { launcher.launch(permission) }
}

/** Tarjeta que explica para qué es el permiso y ofrece pedirlo o ir a Ajustes. */
@Composable
fun PermissionCard(handle: PermissionHandle, why: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    Card(modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text(why)
            Spacer(Modifier.height(12.dp))
            if (handle.status == PermissionStatus.PermanentlyDenied) {
                Text("Lo negaste de forma permanente. Actívalo en Ajustes › Permisos.", style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = {
                    context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
                }) { Text("Abrir Ajustes") }
            } else {
                Button(onClick = handle.request) { Text(if (handle.status == PermissionStatus.Denied) "Intentar de nuevo" else "Permitir") }
            }
        }
    }
}

/** Selector simple (botón + menú) para obra, material, etc. */
@Composable
fun <T> Picker(label: String, items: List<T>, selected: T?, itemLabel: (T) -> String, onSelect: (T) -> Unit, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) {
            Text(selected?.let { "$label: ${itemLabel(it)}" } ?: "Elegir $label", Modifier.weight(1f))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            if (items.isEmpty()) DropdownMenuItem(text = { Text("No hay opciones") }, onClick = { open = false })
            items.forEach { item ->
                DropdownMenuItem(text = { Text(itemLabel(item)) }, onClick = { onSelect(item); open = false })
            }
        }
    }
}
