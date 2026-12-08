package com.tallerpro.app.presentation

import com.tallerpro.app.domain.model.DataError
import com.tallerpro.app.domain.model.Outcome
import com.tallerpro.app.domain.usecase.LoginUseCase
import com.tallerpro.app.fakes.FakeAuthRepository
import com.tallerpro.app.fakes.FakeDeviceRepository
import com.tallerpro.app.fakes.FakeSessionRepository
import com.tallerpro.app.presentation.auth.EmailValidator
import com.tallerpro.app.presentation.auth.LoginViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LoginViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val emailValidator = EmailValidator { it.contains("@") && it.contains(".") }

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    private fun vm(auth: FakeAuthRepository = FakeAuthRepository(), sessions: FakeSessionRepository = FakeSessionRepository()) =
        LoginViewModel(LoginUseCase(auth, sessions, FakeDeviceRepository()), emailValidator)

    @Test fun `campos invalidos muestran errores y no llaman a la API`() {
        val auth = FakeAuthRepository()
        val vm = vm(auth)
        vm.onEmail("no-es-correo")
        vm.submit()
        val s = vm.state.value
        assertEquals("Correo inválido", s.emailError)
        assertEquals("Escribe tu contraseña", s.passwordError)
        assertNull(auth.lastEmail)
    }

    @Test fun `credenciales malas muestran el error del servidor`() {
        val vm = vm(FakeAuthRepository(Outcome.Failure(DataError.Unauthorized)))
        vm.onEmail("juan@test.mx"); vm.onPassword("mala")
        vm.submit()
        assertEquals("Correo o contraseña incorrectos", vm.state.value.serverError)
        assertFalse(vm.state.value.isLoading)
    }

    @Test fun `sin red se muestra el mensaje de conexion`() {
        val vm = vm(FakeAuthRepository(Outcome.Failure(DataError.Network)))
        vm.onEmail("juan@test.mx"); vm.onPassword("Secreta123")
        vm.submit()
        assertTrue(vm.state.value.serverError!!.startsWith("Sin conexión"))
    }

    @Test fun `login correcto guarda la sesion`() {
        val sessions = FakeSessionRepository()
        val vm = vm(sessions = sessions)
        vm.onEmail("juan@test.mx"); vm.onPassword("Secreta123")
        vm.submit()
        assertNotNull(sessions.stored.value)
        assertNull(vm.state.value.serverError)
    }
}
