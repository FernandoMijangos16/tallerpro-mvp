package com.tallerpro.app.presentation.navigation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tallerpro.app.domain.model.Role
import com.tallerpro.app.domain.model.User
import com.tallerpro.app.domain.usecase.ObserveSessionUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import javax.inject.Inject

sealed interface RootState {
    data object Loading : RootState
    data object LoggedOut : RootState
    data class LoggedIn(val user: User) : RootState
}

/**
 * Decide qué grafo se muestra según la sesión guardada.
 * Si la sesión se borra (logout o 401), el estado pasa a LoggedOut y la app vuelve al Login sola.
 */
@HiltViewModel
class RootViewModel @Inject constructor(observeSession: ObserveSessionUseCase) : ViewModel() {

    val state: StateFlow<RootState> = observeSession()
        .map { s -> if (s == null) RootState.LoggedOut else RootState.LoggedIn(s.user) }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, RootState.Loading)

    private val _pendingRoute = MutableStateFlow<String?>(null)
    val pendingRoute: StateFlow<String?> = _pendingRoute.asStateFlow()

    fun onNotificationRoute(route: String?) { if (!route.isNullOrBlank()) _pendingRoute.value = route }
    fun consumeRoute() { _pendingRoute.value = null }
}

val RootState.LoggedIn.role: Role get() = user.role
