package es.rafael.calcnumerica.nativa.ui.cuaderno

import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.notebook.Cuaderno
import es.rafael.calcnumerica.core.notebook.EstadoCelda
import es.rafael.calcnumerica.core.notebook.TipoCelda
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.datos.AlmacenEnMemoria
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
import org.junit.Before
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class CuadernoViewModelTest {
    @Before
    fun antes() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun despues() = Dispatchers.resetMain()

    private suspend fun CuadernoViewModel.listo(condicion: (EstadoCuaderno) -> Boolean = { true }): EstadoCuaderno =
        withTimeout(30_000) { estado.first { !it.enCurso && it.celdas.none { c -> c.estado == EstadoCelda.Pendiente } && condicion(it) } }

    private suspend fun CuadernoViewModel.escribir(texto: String, tipo: TipoCelda = TipoCelda.EXPRESION) {
        anadir(tipo)
        cambiarBorrador(texto)
        aplicar()
        listo()
    }

    private fun EstadoCuaderno.valor(k: Int): Double = ((celdas[k].estado as EstadoCelda.Calculada).valor as Valor.Escalar).valor

    @Test
    fun `escribir, cambiar y recalcular solo lo afectado`() = runBlocking<Unit> {
        val sesion = SesionCalculo()
        val vm = CuadernoViewModel(sesion)
        vm.escribir("a = 2")
        vm.escribir("b = 10")
        vm.escribir("a * 3")
        var e = vm.listo { it.celdas.size == 3 && it.celdas[2].estado is EstadoCelda.Calculada }
        assertEquals(6.0, e.valor(2))
        // cambiar «a» recalcula «a» y «a * 3», no «b»
        vm.editar(e.celdas[0].id)
        assertEquals("a = 2", vm.estado.value.borrador)
        vm.cambiarBorrador("a = 5")
        vm.aplicar()
        e = vm.listo { it.recalculadas == 2 }
        assertEquals(15.0, e.valor(2))
        assertNull(e.editando)
        // se guarda con el proyecto
        assertEquals(listOf("a = 5", "b = 10", "a * 3"), sesion.cuaderno.value.map { it.texto })
        // mover no recalcula nada
        vm.mover(e.celdas[2].id, -2)
        e = vm.listo { it.celdas[0].texto == "a * 3" }
        assertEquals(0, e.recalculadas)
        assertEquals(15.0, e.valor(0))
        // nota y eliminación
        vm.cambiarTipo(e.celdas[2].id)
        e = vm.listo { it.celdas[2].tipo == TipoCelda.NOTA }
        assertEquals(EstadoCelda.Nota, e.celdas[2].estado)
        vm.eliminar(e.celdas[1].id) // «a = 5»
        e = vm.listo { it.celdas.size == 2 }
        assertTrue("a" in (e.celdas[0].estado as EstadoCelda.Fallida).error.mensaje)
    }

    @Test
    fun `usa las variables del proyecto y se recalcula si cambian`() = runBlocking<Unit> {
        val sesion = SesionCalculo()
        sesion.definir("k = 10")
        val vm = CuadernoViewModel(sesion)
        vm.escribir("k + 1")
        assertEquals(11.0, vm.listo { it.celdas.firstOrNull()?.estado is EstadoCelda.Calculada }.valor(0))
        sesion.definir("k = 20")
        sesion.sincronizar()
        assertEquals(21.0, vm.listo { ((it.celdas[0].estado as? EstadoCelda.Calculada)?.valor as? Valor.Escalar)?.valor == 21.0 }.valor(0))
    }

    @Test
    fun `cada proyecto tiene su cuaderno y se conserva al cambiar`() = runBlocking<Unit> {
        val sesion = SesionCalculo(almacen = AlmacenEnMemoria())
        sesion.cargar()
        val vm = CuadernoViewModel(sesion)
        vm.escribir("x = 4")
        val otro = sesion.crearProyecto("Otro", activar = true)
        assertEquals(0, vm.listo { it.celdas.isEmpty() }.celdas.size)
        vm.escribir("y = 1")
        sesion.cambiarProyecto(1L)
        val e = vm.listo { it.celdas.singleOrNull()?.texto == "x = 4" && it.celdas[0].estado is EstadoCelda.Calculada }
        assertEquals(4.0, e.valor(0))
        sesion.cambiarProyecto(otro.id)
        assertEquals("y = 1", vm.listo { it.celdas.singleOrNull()?.texto == "y = 1" }.celdas[0].texto)
    }

    @Test
    fun `no pasa de 250 celdas`() = runBlocking<Unit> {
        val vm = CuadernoViewModel(SesionCalculo())
        repeat(Cuaderno.MAX_CELDAS) { vm.anadir(TipoCelda.NOTA); vm.descartarEdicion() }
        vm.listo { it.celdas.size == Cuaderno.MAX_CELDAS }
        vm.anadir(TipoCelda.EXPRESION)
        val e = vm.estado.value
        assertEquals(Cuaderno.MAX_CELDAS, e.celdas.size)
        assertEquals(R.string.cu_limite, e.aviso)
    }

    @Test
    fun `recalcular todo vuelve a calcular cada celda`() = runBlocking<Unit> {
        val vm = CuadernoViewModel(SesionCalculo())
        vm.escribir("1 + 1")
        vm.escribir("n = 3")
        vm.escribir("una nota", TipoCelda.NOTA)
        vm.recalcularTodo()
        assertEquals(2, vm.listo { it.recalculadas == 2 }.recalculadas)
        assertIs<EstadoCelda.Calculada>(vm.estado.value.celdas[1].estado)
    }

    @Test
    fun `fase 27I celdas de grafica y de metodo y su informe PDF`() = runBlocking<Unit> {
        val sesion = SesionCalculo()
        val vm = CuadernoViewModel(sesion)
        vm.escribir("a = 2")
        vm.escribir("a*sin(x); [0, 2*pi]", TipoCelda.GRAFICA)
        vm.escribir("r = raiz(x^2 - a, 0, 2)", TipoCelda.METODO)
        vm.escribir("Una nota", TipoCelda.NOTA)
        var e = vm.listo { it.celdas.size == 4 && it.celdas[2].estado is EstadoCelda.Metodo }
        assertTrue(e.celdas[1].estado is EstadoCelda.Grafica)
        assertEquals(Math.sqrt(2.0), (e.celdas[2].estado as EstadoCelda.Metodo).valor, 1e-12)
        // se guardan con su tipo
        assertEquals(listOf(TipoCelda.EXPRESION, TipoCelda.GRAFICA, TipoCelda.METODO, TipoCelda.NOTA), sesion.cuaderno.value.map { it.tipo })
        // cambiar a: se recalculan a, la gráfica y la raíz (3 celdas)
        vm.editar(e.celdas[0].id); vm.cambiarBorrador("a = 3"); vm.aplicar()
        e = vm.listo { it.recalculadas == 3 }
        assertEquals(Math.sqrt(3.0), (e.celdas[2].estado as EstadoCelda.Metodo).valor, 1e-12)
        // el modelo del PDF: todas las celdas, la gráfica como gráfico (vectorial) y la nota como párrafo
        val m = es.rafael.calcnumerica.nativa.informes.InformeCuaderno.modelo(e.celdas, es.rafael.calcnumerica.nativa.informes.TextosInforme { _, args -> args.joinToString(" ") }, "hoy")
        assertEquals(1, m.bloques.count { it is es.rafael.calcnumerica.nativa.informes.BloqueInforme.Grafico })
        val textos = m.bloques.filterIsInstance<es.rafael.calcnumerica.nativa.informes.BloqueInforme.Parrafo>().map { it.texto }
        assertTrue(textos.any { "a = 3" in it } && textos.any { "raiz" in it } && textos.any { it == "Una nota" }, textos.toString())
    }
}
