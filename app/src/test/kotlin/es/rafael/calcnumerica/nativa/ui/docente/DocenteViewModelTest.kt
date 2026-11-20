package es.rafael.calcnumerica.nativa.ui.docente

import es.rafael.calcnumerica.core.common.Area
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.nativa.dominio.Fichas
import es.rafael.calcnumerica.nativa.sesion.SesionCalculo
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
import kotlin.test.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import kotlin.test.assertIs

@OptIn(ExperimentalCoroutinesApi::class)
class DocenteViewModelTest {
    @Before
    fun antes() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun despues() = Dispatchers.resetMain()

    private val fichas by lazy { Fichas.leer(File("src/main/res/raw/fichas.json").readText()).associateBy { it.metodo } }

    private fun vm(sesion: SesionCalculo = SesionCalculo()) = DocenteViewModel(sesion) { fichas }

    private suspend fun DocenteViewModel.esperarCarga() = withTimeout(10_000) { estado.first { !it.cargando } }

    private suspend fun DocenteViewModel.esperarEjemplo() =
        withTimeout(20_000) { estado.first { it.ejecucion is EjecucionEjemplo.Terminado } }.ejecucion as EjecucionEjemplo.Terminado

    /** Fase 20D: los módulos (áreas) empiezan cerrados y se abren y cierran; volver de una ficha los deja como estaban. */
    @Test
    fun lasAreasSeAbrenYSeCierran() = runBlocking<Unit> {
        val v = vm()
        v.esperarCarga()
        assertTrue(v.estado.value.abiertas.isEmpty())
        v.alternarArea(Area.ROOTS)
        v.alternarArea(Area.QUAD)
        assertEquals(setOf(Area.ROOTS, Area.QUAD), v.estado.value.abiertas)
        v.alternarArea(Area.QUAD)
        assertEquals(setOf(Area.ROOTS), v.estado.value.abiertas)
        v.abrir(MetodoId.BISECCION)
        v.cerrar()
        assertEquals(setOf(Area.ROOTS), v.estado.value.abiertas)
    }

    @Test
    fun laBusquedaFiltraSinDistinguirTildesNiMayusculasYAgrupaPorArea() {
        val nombres = mapOf(MetodoId.BISECCION to "Bisección", MetodoId.NEWTON to "Newton-Raphson", MetodoId.NOLINEAL_NEWTON to "Newton para sistemas")
        val nombre: (MetodoId) -> String = { nombres[it] ?: it.name }
        assertEquals(listOf(Area.ROOTS to listOf(MetodoId.BISECCION)), fichasFiltradas(fichas, "BISECCION", nombre))
        val newton = fichasFiltradas(fichas, "newton", nombre)
        assertEquals(listOf(Area.ROOTS, Area.NONLINEAR, Area.OPT, Area.INTERP, Area.CHAOS), newton.map { it.first }) // también la interpolación de Newton y sus cuencas (25G)
        assertTrue(MetodoId.NEWTON in newton[0].second && MetodoId.NOLINEAL_NEWTON in newton[1].second)
        assertTrue(fichasFiltradas(fichas, "nada que coincida", nombre).isEmpty())
        // sin búsqueda están todas, cada una en su área y en el orden del catálogo
        assertEquals(MetodoId.entries.size, fichasFiltradas(fichas, "", nombre).sumOf { it.second.size })
    }

    @Test
    fun abrirUnaFichaYEjecutarSuEjemploDaElResultadoYElPasoAPaso() = runBlocking<Unit> {
        val vm = vm()
        vm.esperarCarga()
        vm.abrir(MetodoId.BISECCION)
        vm.ejecutarEjemplo()
        val t = vm.esperarEjemplo()
        val r = assertIs<Resultado.Exito<*>>(t.resultado)
        assertEquals(2.0945514815423265, (r.valor.salidas()[0].valor as Valor.Escalar).valor, 1e-11)
        val pasos = assertNotNull(t.pasos)
        assertTrue(pasos.total > 30)
        assertTrue(pasos.paso(1).explicacion!!.startsWith("Paso 1: el encierro va de a = 2 a b = 3"))
        // los pasos no se salen de la tabla
        vm.irAPaso(1000)
        assertEquals(pasos.total - 1, vm.estado.value.paso)
        vm.irAPaso(-5)
        assertEquals(0, vm.estado.value.paso)
        // cerrar vuelve a la lista y olvida el ejemplo
        vm.cerrar()
        assertEquals(null, vm.estado.value.abierta)
        assertIs<EjecucionEjemplo.Nada>(vm.estado.value.ejecucion)
    }

    @Test
    fun elEjemploNoUsaLasVariablesDelUsuarioNiLasCambia() = runBlocking<Unit> {
        val sesion = SesionCalculo()
        // el ejemplo de la derivada de datos define su tabla «d»; el usuario tiene otra «d» que no es una tabla
        assertEquals(null, sesion.definir("d = 5"))
        val vm = vm(sesion)
        vm.esperarCarga()
        vm.abrir(MetodoId.DERIV_DATOS)
        vm.ejecutarEjemplo()
        val r = assertIs<Resultado.Exito<*>>(vm.esperarEjemplo().resultado)
        assertIs<Valor.Tabla>(r.valor.salidas()[0].valor)
        assertEquals(5.0, (sesion.interprete.valorDe("d") as Valor.Escalar).valor, 0.0)
    }

    @Test
    fun unaFichaSinTablaDeIteracionesNoTienePasoAPaso() = runBlocking<Unit> {
        val vm = vm()
        vm.esperarCarga()
        vm.abrir(MetodoId.MATRICES_DET)
        vm.ejecutarEjemplo()
        assertEquals(null, vm.esperarEjemplo().pasos)
    }
}
