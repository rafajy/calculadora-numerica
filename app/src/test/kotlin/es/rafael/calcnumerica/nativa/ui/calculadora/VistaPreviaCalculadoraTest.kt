package es.rafael.calcnumerica.nativa.ui.calculadora

import es.rafael.calcnumerica.nativa.sesion.SesionCalculo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Before
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Fase 30A (decisión 1): con su ajuste activado (por omisión, apagada), la vista previa en vivo llega poco después de escribir, sin efectos en la sesión, y desaparece al borrar o calcular. */
@OptIn(ExperimentalCoroutinesApi::class)
class VistaPreviaCalculadoraTest {
    private val reloj = TestCoroutineScheduler()

    @Before
    fun antes() = Dispatchers.setMain(UnconfinedTestDispatcher(reloj))

    @After
    fun despues() = Dispatchers.resetMain()

    @Test
    fun `apagada por omision no calcula nada`() = runBlocking {
        val vm = CalculadoraViewModel(SesionCalculo())
        vm.reemplazarTexto("3+4", 3)
        reloj.advanceTimeBy(600)
        reloj.runCurrent()
        assertNull(vm.estado.value.vistaPrevia, "pedido al probar la 30A: solo si se activa en Ajustes")
    }

    @Test
    fun `al escribir llega el valor y al borrar se va`() = runBlocking {
        val sesion = SesionCalculo()
        sesion.cambiarAjustes { it.copy(vistaPrevia = true) }
        val vm = CalculadoraViewModel(sesion)
        vm.reemplazarTexto("3+4", 3)
        assertNull(vm.estado.value.vistaPrevia, "no antes de los 200 ms")
        reloj.advanceTimeBy(250)
        reloj.runCurrent()
        val v = withTimeout(5_000) { vm.estado.first { it.vistaPrevia != null } }.vistaPrevia
        assertEquals(7.0, v)
        assertEquals(0, vm.estado.value.historial.size, "sin efectos en la sesión")
        vm.reemplazarTexto("", 0)
        assertNull(vm.estado.value.vistaPrevia)
    }
}
