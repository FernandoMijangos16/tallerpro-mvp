package com.tallerpro.app.presentation.contact

import com.tallerpro.app.domain.model.getOrNull
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.tallerpro.app.domain.model.ContactInfo
import com.tallerpro.app.domain.model.Outcome
import com.tallerpro.app.domain.usecase.GetContactInfoUseCase
import com.tallerpro.app.domain.usecase.SendContactUseCase
import com.tallerpro.app.presentation.common.toMessage
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ContactUiState(
    val info: ContactInfo? = null,
    val subject: String = "",
    val message: String = "",
    val isSending: Boolean = false,
    val error: String? = null,
    val sent: Boolean = false,
)

@HiltViewModel
class ContactViewModel @Inject constructor(
    private val getInfo: GetContactInfoUseCase,
    private val send: SendContactUseCase,
) : ViewModel() {
    private val _state = MutableStateFlow(ContactUiState())
    val state: StateFlow<ContactUiState> = _state.asStateFlow()

    init { viewModelScope.launch { getInfo().getOrNull()?.let { info -> _state.update { it.copy(info = info) } } } }

    fun onSubject(v: String) = _state.update { it.copy(subject = v, error = null, sent = false) }
    fun onMessage(v: String) = _state.update { it.copy(message = v, error = null, sent = false) }

    fun submit() {
        val s = _state.value
        _state.update { it.copy(isSending = true, error = null) }
        viewModelScope.launch {
            when (val r = send(s.subject, s.message)) {
                is Outcome.Success -> _state.update { it.copy(isSending = false, sent = true, subject = "", message = "") }
                is Outcome.Failure -> _state.update { it.copy(isSending = false, error = r.error.toMessage()) }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ContactScreen(onBack: () -> Unit, vm: ContactViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    fun open(intent: Intent) = runCatching { context.startActivity(intent) }

    Scaffold(topBar = {
        TopAppBar(title = { Text("Contáctame") }, navigationIcon = {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Atrás") }
        })
    }) { padding ->
        Column(Modifier.padding(padding).padding(16.dp).verticalScroll(rememberScrollState())) {
            Text("Escríbenos o llámanos", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(12.dp))
            // Intents: el sistema abre la app de teléfono, correo o WhatsApp
            val info = s.info
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AssistChip(enabled = info != null, onClick = { open(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${info!!.phone}"))) },
                    label = { Text("Llamar") }, leadingIcon = { Icon(Icons.Default.Phone, null) })
                AssistChip(enabled = info != null, onClick = {
                    open(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:${info!!.email}")).putExtra(Intent.EXTRA_SUBJECT, "TallerPro"))
                }, label = { Text("Correo") }, leadingIcon = { Icon(Icons.Default.Email, null) })
                AssistChip(enabled = info != null, onClick = {
                    open(Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/${info!!.whatsapp}?text=Hola,%20escribo%20desde%20TallerPro")))
                }, label = { Text("WhatsApp") }, leadingIcon = { Icon(Icons.AutoMirrored.Filled.Chat, null) })
            }
            Spacer(Modifier.height(24.dp))
            Text("O deja un mensaje", style = MaterialTheme.typography.titleMedium)
            OutlinedTextField(s.subject, vm::onSubject, label = { Text("Asunto") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(s.message, vm::onMessage, label = { Text("Mensaje") }, minLines = 4, modifier = Modifier.fillMaxWidth())
            s.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            if (s.sent) Text("¡Mensaje enviado! Te responderemos pronto.", color = MaterialTheme.colorScheme.secondary)
            Spacer(Modifier.height(12.dp))
            Button(onClick = vm::submit, enabled = !s.isSending, modifier = Modifier.fillMaxWidth()) {
                Text(if (s.isSending) "Enviando…" else "Enviar")
            }
        }
    }
}
