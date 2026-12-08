package com.tallerpro.app.presentation.profile

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Construction
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.tallerpro.app.domain.model.Role
import com.tallerpro.app.domain.model.User
import com.tallerpro.app.domain.usecase.LogoutUseCase
import com.tallerpro.app.domain.usecase.ObserveSessionUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ProfileViewModel @Inject constructor(
    observeSession: ObserveSessionUseCase,
    private val logout: LogoutUseCase,
) : ViewModel() {
    val user: StateFlow<User?> = observeSession().map { it?.user }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Al borrar la sesión, la raíz cambia al grafo de Login y se descarta todo el back stack. */
    fun signOut() { viewModelScope.launch { logout() } }
}

@Composable
fun ProfileScreen(onContact: () -> Unit, onProjects: (() -> Unit)?, vm: ProfileViewModel = hiltViewModel()) {
    val user by vm.user.collectAsStateWithLifecycle()
    var confirm by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Text(user?.name.orEmpty(), style = MaterialTheme.typography.headlineSmall)
        Text(user?.email.orEmpty(), color = MaterialTheme.colorScheme.onSurfaceVariant)
        AssistChip(onClick = {}, label = { Text(if (user?.role == Role.OWNER) "Dueño" else "Trabajador") })
        Spacer(Modifier.height(16.dp))
        onProjects?.let { Item(Icons.Default.Construction, "Obras y costo por obra", it) }
        Item(Icons.Default.SupportAgent, "Contáctame", onContact)
        Item(Icons.AutoMirrored.Filled.Logout, "Cerrar sesión") { confirm = true }
    }
    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text("¿Cerrar sesión?") },
        text = { Text("Dejarás de recibir avisos en este celular.") },
        confirmButton = { TextButton(onClick = { confirm = false; vm.signOut() }) { Text("Cerrar sesión") } },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancelar") } },
    )
}

@Composable
private fun Item(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String, onClick: () -> Unit) {
    ListItem(headlineContent = { Text(text) }, leadingContent = { Icon(icon, null) }, modifier = Modifier.clickable(onClick = onClick))
    HorizontalDivider()
}
