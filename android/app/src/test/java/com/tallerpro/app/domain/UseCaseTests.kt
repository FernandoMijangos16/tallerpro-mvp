package com.tallerpro.app.domain

import com.tallerpro.app.domain.model.DataError
import com.tallerpro.app.domain.model.MovementType
import com.tallerpro.app.domain.model.Outcome
import com.tallerpro.app.domain.usecase.*
import com.tallerpro.app.fakes.*
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

class LoginUseCaseTest {
    @Test fun `login exitoso guarda la sesion y registra el celular`() = runTest {
        val auth = FakeAuthRepository(); val sessions = FakeSessionRepository(); val devices = FakeDeviceRepository()
        val r = LoginUseCase(auth, sessions, devices)("  JUAN@Test.mx ", "Secreta123")
        assertTrue(r is Outcome.Success)
        assertEquals("juan@test.mx", auth.lastEmail)            // normaliza el correo
        assertEquals("token-123", sessions.stored.value?.token)
        assertEquals(1, devices.registered)
    }

    @Test fun `login fallido no guarda nada`() = runTest {
        val sessions = FakeSessionRepository(); val devices = FakeDeviceRepository()
        val r = LoginUseCase(FakeAuthRepository(Outcome.Failure(DataError.Unauthorized)), sessions, devices)("a@b.mx", "x")
        assertEquals(Outcome.Failure(DataError.Unauthorized), r)
        assertNull(sessions.stored.value)
        assertEquals(0, devices.registered)
    }

    @Test fun `logout desasocia el celular y borra la sesion`() = runTest {
        val sessions = FakeSessionRepository().apply { stored.value = com.tallerpro.app.domain.model.Session("t", sampleUser) }
        val devices = FakeDeviceRepository()
        LogoutUseCase(sessions, devices)()
        assertNull(sessions.stored.value)
        assertEquals(1, devices.unregistered)
    }
}

class TakeToolUseCaseTest {
    private val now = Instant.parse("2026-11-27T15:00:00Z")
    private val clock = Clock.fixed(now, ZoneOffset.UTC)

    @Test fun `fecha limite en el pasado se rechaza sin llamar a la API`() = runTest {
        val loans = FakeLoanRepository()
        val r = TakeToolUseCase(loans, FakeLocationRepository(), clock)("TP-0001", null, now.minusSeconds(60), true)
        assertTrue((r as Outcome.Failure).error is DataError.Validation)
    }

    @Test fun `con permiso guarda la ubicacion`() = runTest {
        val loans = FakeLoanRepository()
        val r = TakeToolUseCase(loans, FakeLocationRepository(), clock)("TP-0001", 1, now.plusSeconds(3600), true)
        assertTrue((r as Outcome.Success).data.savedLocation)
        assertNotNull(loans.lastLocation)
    }

    @Test fun `si el GPS falla el prestamo se guarda sin ubicacion`() = runTest {
        val loans = FakeLoanRepository()
        val gps = FakeLocationRepository(Outcome.Failure(DataError.Hardware("sin señal")))
        val r = TakeToolUseCase(loans, gps, clock)("TP-0001", 1, now.plusSeconds(3600), true)
        assertFalse((r as Outcome.Success).data.savedLocation)
        assertNull(loans.lastLocation)
    }

    @Test fun `sin permiso no intenta leer el GPS`() = runTest {
        val gps = FakeLocationRepository()
        TakeToolUseCase(FakeLoanRepository(), gps, clock)("TP-0001", 1, now.plusSeconds(3600), false)
        assertEquals(0, gps.calls)
    }

    @Test fun `el conflicto del servidor llega a la UI`() = runTest {
        val loans = FakeLoanRepository().apply { takeResult = Outcome.Failure(DataError.Server(409, "La herramienta ya está prestada")) }
        val r = TakeToolUseCase(loans, FakeLocationRepository(), clock)("TP-0001", 1, now.plusSeconds(3600), false)
        assertEquals("La herramienta ya está prestada", ((r as Outcome.Failure).error as DataError.Server).message)
    }
}

class RegisterMovementUseCaseTest {
    private val repo = FakeMaterialRepository()
    private val useCase = RegisterMovementUseCase(repo)

    @Test fun `salida sin obra no se permite`() = runTest {
        val r = useCase(tornillo, MovementType.OUT, 10.0, null, null)
        assertEquals("Elige la obra", ((r as Outcome.Failure).error as DataError.Validation).message)
    }

    @Test fun `no se puede sacar mas de lo que hay`() = runTest {
        val r = useCase(tornillo, MovementType.OUT, 500.0, 1, null)
        assertTrue((r as Outcome.Failure).error is DataError.Validation)
        assertNull(repo.lastQuantity)
    }

    @Test fun `salida valida llega al repositorio`() = runTest {
        val r = useCase(tornillo, MovementType.OUT, 20.0, 1, "20 tornillos")
        assertTrue(r is Outcome.Success)
        assertEquals(20.0, repo.lastQuantity!!, 0.0)
    }

    @Test fun `una entrada no necesita obra`() = runTest {
        assertTrue(useCase(tornillo, MovementType.IN, 50.0, null, null) is Outcome.Success)
    }
}

class RequestUseCasesTest {
    @Test fun `rechazar sin motivo no llama a la API`() = runTest {
        val repo = FakeRequestRepository()
        val r = RejectRequestUseCase(repo)(3, "  ")
        assertTrue((r as Outcome.Failure).error is DataError.Validation)
        assertNull(repo.rejectedWith)
    }

    @Test fun `rechazar con motivo lo envia limpio`() = runTest {
        val repo = FakeRequestRepository()
        RejectRequestUseCase(repo)(3, "  Hay en bodega ")
        assertEquals("Hay en bodega", repo.rejectedWith)
    }

    @Test fun `una solicitud necesita cantidad positiva`() = runTest {
        val r = CreateRequestUseCase(FakeRequestRepository())("Hoja MDF", 0.0, null, null, null)
        assertTrue((r as Outcome.Failure).error is DataError.Validation)
    }
}

class ParseDictationUseCaseTest {
    private val parse = ParseDictationUseCase()
    private val materials = listOf(tornillo, mdf)
    private val projects = listOf(cocina, closet)

    @Test fun `entiende numero, material y obra`() {
        val d = parse("20 tornillos para la obra cocina centro", materials, projects)
        assertEquals(20.0, d.quantity!!, 0.0)
        assertEquals(tornillo, d.material)
        assertEquals(cocina, d.project)
    }

    @Test fun `entiende numeros escritos con palabras y acentos`() {
        val d = parse("Tres hojas de MDF para Clóset Norte", materials, projects)
        assertEquals(3.0, d.quantity!!, 0.0)
        assertEquals(mdf, d.material)
        assertEquals(closet, d.project)
    }

    @Test fun `si no reconoce algo lo deja vacio`() {
        val d = parse("pásame el martillo", materials, projects)
        assertNull(d.quantity); assertNull(d.material); assertNull(d.project)
    }
}
