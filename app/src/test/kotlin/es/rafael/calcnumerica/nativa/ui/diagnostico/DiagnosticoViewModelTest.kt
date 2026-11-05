package es.rafael.calcnumerica.nativa.ui.diagnostico

import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.testutil.assertCercano
import es.rafael.calcnumerica.nativa.ejecucion.EstadoTrabajo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import kotlin.test.assertIs

@OptIn(ExperimentalCoroutinesApi::class)
class DiagnosticoViewModelTest {
    @Before
    fun antes() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun despues() = Dispatchers.resetMain()

    private suspend fun DiagnosticoViewModel.esperarFin(): Resultado<Valor.Escalar> =
        withTimeout(10_000) { estado.first { it.trabajo is EstadoTrabajo.Terminado } }
            .let { (it.trabajo as EstadoTrabajo.Terminado<Valor.Escalar>).resultado }

    @Test
    fun `una suma pequena termina con exito, tiempo medido y sin referencia conocida`() = runBlocking {
        val vm = DiagnosticoViewModel()
        vm.sumar(1_000_000L)
        val r = assertIs<Resultado.Exito<Valor.Escalar>>(vm.esperarFin())
        assertCercano(1.6449330668487265, r.valor.valor, tolRel = 4e-16)
        assertNotNull(vm.estado.value.duracionMs)
        assertNull(vm.estado.value.referencia)
    }

    @Test
    fun `un limite de tiempo muy pequeno corta una suma gigantesca`() = runBlocking {
        val vm = DiagnosticoViewModel()
        vm.sumar(1_000_000_000_000L, maxTiempoMs = 100L)
        assertEquals(ErrorNumerico.LimiteTiempo(100L), assertIs<Resultado.Fallo>(vm.esperarFin()).error)
    }

    @Test
    fun `cancelar detiene la suma`() = runBlocking {
        val vm = DiagnosticoViewModel()
        vm.sumar(1_000_000_000_000L)
        vm.cancelar()
        assertEquals(ErrorNumerico.Cancelado, assertIs<Resultado.Fallo>(vm.esperarFin()).error)
    }

    @Test
    fun `los terminos de referencia conocidos traen su valor de mpmath`() = runBlocking {
        val vm = DiagnosticoViewModel()
        vm.sumar(DiagnosticoViewModel.DIEZ_A_LA_7)
        assertEquals(1.6449339668482315, vm.estado.value.referencia)
        val r = assertIs<Resultado.Exito<Valor.Escalar>>(vm.esperarFin())
        assertCercano(1.6449339668482315, r.valor.valor, tolRel = 4e-16)
    }
}
