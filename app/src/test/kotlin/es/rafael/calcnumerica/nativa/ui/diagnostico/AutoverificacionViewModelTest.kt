package es.rafael.calcnumerica.nativa.ui.diagnostico

import es.rafael.calcnumerica.core.common.AreaReferencia
import es.rafael.calcnumerica.core.common.Calculado
import es.rafael.calcnumerica.core.common.CasoReferencia
import es.rafael.calcnumerica.core.common.ToleranciaCaso
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Before
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** El ViewModel de «Comprobar este móvil»: avance, informe, cancelación en menos de 500 ms y un fallo al cargar los casos. */
@OptIn(ExperimentalCoroutinesApi::class)
class AutoverificacionViewModelTest {
    @Before
    fun antes() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun despues() = Dispatchers.resetMain()

    /** Un caso que tarda [ms] (comprobando la cancelación cada milisegundo, como los métodos) y da 1. */
    private fun lento(i: Int, ms: Long) = CasoReferencia(AreaReferencia.EXACTOS, "caso $i", listOf(1.0), ToleranciaCaso.Ulps(0)) { ctx ->
        val fin = System.nanoTime() + ms * 1_000_000
        while (System.nanoTime() < fin) { ctx.punto(); Thread.sleep(1) }
        Calculado.Numeros(listOf(1.0))
    }

    @Test
    fun `comprueba, avisa del avance y deja el informe`() = runBlocking {
        val malo = CasoReferencia(AreaReferencia.FUNCIONES, "malo", listOf(2.0), ToleranciaCaso.Ulps(0)) { Calculado.Numeros(listOf(1.0)) }
        val vm = AutoverificacionViewModel({ List(5) { lento(it, 60) } + malo })
        vm.comprobar()
        assertTrue(vm.estado.value.enCurso)
        withTimeout(10_000) { vm.estado.first { it.enCurso && it.fraccion > 0.0 } }
        val fin = withTimeout(10_000) { vm.estado.first { !it.enCurso } }
        val i = assertNotNull(fin.informe)
        assertFalse(i.cancelada)
        assertEquals(5, i.correctas)
        assertEquals(6, i.total)
        assertEquals(listOf("malo"), i.discrepancias.map { it.caso.descripcion })
    }

    @Test
    fun `cancelar para en menos de 500 ms y conserva lo hecho`() = runBlocking {
        val vm = AutoverificacionViewModel({ List(100) { lento(it, 50) } })
        vm.comprobar()
        withTimeout(10_000) { vm.estado.first { it.fraccion > 0.03 } }
        val t0 = System.nanoTime()
        vm.cancelar()
        val fin = withTimeout(5_000) { vm.estado.first { !it.enCurso } }
        val ms = (System.nanoTime() - t0) / 1_000_000
        assertTrue(ms < 500, "tardó $ms ms")
        val i = assertNotNull(fin.informe)
        assertTrue(i.cancelada)
        assertTrue(i.resultados.size in 1..99 && i.discrepancias.isEmpty())
    }

    @Test
    fun `un fallo al cargar los casos se dice, sin informe`() = runBlocking {
        val vm = AutoverificacionViewModel({ throw IllegalStateException("fichas.json roto") })
        vm.comprobar()
        val fin = withTimeout(5_000) { vm.estado.first { !it.enCurso } }
        assertEquals("fichas.json roto", fin.error)
        assertEquals(null, fin.informe)
    }
}
