package com.tallerpro.app.presentation.auth

import android.util.Patterns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tallerpro.app.domain.model.DataError
import com.tallerpro.app.domain.model.Outcome
import com.tallerpro.app.domain.usecase.LoginUseCase
import com.tallerpro.app.domain.usecase.RegisterUseCase
import com.tallerpro.app.presentation.common.toMessage
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Validación de correo inyectable para poder probar el ViewModel sin Android. */
fun interface EmailValidator { fun isValid(email: String): Boolean }
class AndroidEmailValidator @Inject constructor() : EmailValidator {
    override fun isValid(email: String) = Patterns.EMAIL_ADDRESS.matcher(email.trim()).matches()
}

data class LoginUiState(
    val email: String = "",
    val password: String = "",
    val emailError: String? = null,
    val passwordError: String? = null,
    val isLoading: Boolean = false,
    val serverError: String? = null,
)

@HiltViewModel
class LoginViewModel @Inject constructor(
    private val login: LoginUseCase,
    private val emailValidator: EmailValidator,
) : ViewModel() {
    private val _state = MutableStateFlow(LoginUiState())
    val state: StateFlow<LoginUiState> = _state.asStateFlow()

    fun onEmail(v: String) = _state.update { it.copy(email = v, emailError = null, serverError = null) }
    fun onPassword(v: String) = _state.update { it.copy(password = v, passwordError = null, serverError = null) }

    /** Valida en el ViewModel; solo si todo está bien llama a la API. Al tener éxito, la raíz cambia de grafo sola. */
    fun submit() {
        val s = _state.value
        val emailError = if (!emailValidator.isValid(s.email)) "Correo inválido" else null
        val passwordError = if (s.password.isBlank()) "Escribe tu contraseña" else null
        if (emailError != null || passwordError != null) {
            _state.update { it.copy(emailError = emailError, passwordError = passwordError) }
            return
        }
        _state.update { it.copy(isLoading = true, serverError = null) }
        viewModelScope.launch {
            when (val r = login(s.email, s.password)) {
                is Outcome.Success -> _state.update { it.copy(isLoading = false) }
                is Outcome.Failure -> _state.update {
                    it.copy(isLoading = false, serverError = if (r.error == DataError.Unauthorized) "Correo o contraseña incorrectos" else r.error.toMessage())
                }
            }
        }
    }
}

data class RegisterUiState(
    val name: String = "",
    val email: String = "",
    val phone: String = "",
    val password: String = "",
    val confirm: String = "",
    val errors: Map<String, String> = emptyMap(),
    val isLoading: Boolean = false,
    val serverError: String? = null,
)

@HiltViewModel
class RegisterViewModel @Inject constructor(
    private val register: RegisterUseCase,
    private val emailValidator: EmailValidator,
) : ViewModel() {
    private val _state = MutableStateFlow(RegisterUiState())
    val state: StateFlow<RegisterUiState> = _state.asStateFlow()

    fun onChange(field: String, value: String) = _state.update {
        when (field) {
            "name" -> it.copy(name = value)
            "email" -> it.copy(email = value)
            "phone" -> it.copy(phone = value.filter(Char::isDigit).take(10))
            "password" -> it.copy(password = value)
            else -> it.copy(confirm = value)
        }.copy(errors = it.errors - field, serverError = null)
    }

    fun submit() {
        val s = _state.value
        val errors = buildMap {
            if (s.name.trim().length < 2) put("name", "Escribe tu nombre")
            if (!emailValidator.isValid(s.email)) put("email", "Correo inválido")
            if (s.phone.isNotEmpty() && s.phone.length != 10) put("phone", "El teléfono debe tener 10 dígitos")
            if (s.password.length < 8) put("password", "Mínimo 8 caracteres")
            if (s.confirm != s.password) put("confirm", "Las contraseñas no coinciden")
        }
        if (errors.isNotEmpty()) { _state.update { it.copy(errors = errors) }; return }
        _state.update { it.copy(isLoading = true) }
        viewModelScope.launch {
            when (val r = register(s.name, s.email, s.phone, s.password)) {
                is Outcome.Success -> _state.update { it.copy(isLoading = false) }
                is Outcome.Failure -> {
                    // Los errores por campo que manda el servidor (400) se muestran bajo cada campo
                    val fields = (r.error as? DataError.Server)?.fields.orEmpty()
                    _state.update { it.copy(isLoading = false, errors = fields, serverError = r.error.toMessage()) }
                }
            }
        }
    }
}
