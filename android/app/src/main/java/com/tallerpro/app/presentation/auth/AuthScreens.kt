package com.tallerpro.app.presentation.auth

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Handyman
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle

// Los Composables no tienen lógica: pintan el UiState y avisan eventos al ViewModel.

@Composable
fun LoginScreen(onRegister: () -> Unit, vm: LoginViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    Column(
        Modifier.fillMaxSize().padding(24.dp).verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        Icon(Icons.Default.Handyman, null, Modifier.size(56.dp), tint = MaterialTheme.colorScheme.primary)
        Text("TallerPro", style = MaterialTheme.typography.headlineMedium)
        Text("Herramientas y material", color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(32.dp))
        OutlinedTextField(
            s.email, vm::onEmail, label = { Text("Correo") }, singleLine = true,
            isError = s.emailError != null, supportingText = s.emailError?.let { { Text(it) } },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email), modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            s.password, vm::onPassword, label = { Text("Contraseña") }, singleLine = true,
            isError = s.passwordError != null, supportingText = s.passwordError?.let { { Text(it) } },
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), modifier = Modifier.fillMaxWidth(),
        )
        s.serverError?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 8.dp)) }
        Spacer(Modifier.height(16.dp))
        Button(onClick = vm::submit, enabled = !s.isLoading, modifier = Modifier.fillMaxWidth().height(48.dp)) {
            if (s.isLoading) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp) else Text("Iniciar sesión")
        }
        TextButton(onClick = onRegister) { Text("¿Sin cuenta? Regístrate") }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RegisterScreen(onBack: () -> Unit, vm: RegisterViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    Scaffold(topBar = {
        TopAppBar(title = { Text("Crear cuenta") }, navigationIcon = {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Atrás") }
        })
    }) { padding ->
        Column(Modifier.padding(padding).padding(horizontal = 24.dp).verticalScroll(rememberScrollState())) {
            Text("Te registras como trabajador del taller.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(16.dp))
            Field("Nombre completo", s.name, s.errors["name"]) { vm.onChange("name", it) }
            Field("Correo", s.email, s.errors["email"], KeyboardType.Email) { vm.onChange("email", it) }
            Field("Teléfono (opcional)", s.phone, s.errors["phone"], KeyboardType.Phone) { vm.onChange("phone", it) }
            Field("Contraseña", s.password, s.errors["password"], KeyboardType.Password, secret = true) { vm.onChange("password", it) }
            Field("Confirmar contraseña", s.confirm, s.errors["confirm"], KeyboardType.Password, secret = true) { vm.onChange("confirm", it) }
            s.serverError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Spacer(Modifier.height(16.dp))
            Button(onClick = vm::submit, enabled = !s.isLoading, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                if (s.isLoading) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp) else Text("Registrarme")
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun Field(
    label: String, value: String, error: String?, type: KeyboardType = KeyboardType.Text,
    secret: Boolean = false, onChange: (String) -> Unit,
) {
    OutlinedTextField(
        value, onChange, label = { Text(label) }, singleLine = true, isError = error != null,
        supportingText = error?.let { { Text(it) } },
        visualTransformation = if (secret) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
        keyboardOptions = KeyboardOptions(keyboardType = type), modifier = Modifier.fillMaxWidth(),
    )
}
