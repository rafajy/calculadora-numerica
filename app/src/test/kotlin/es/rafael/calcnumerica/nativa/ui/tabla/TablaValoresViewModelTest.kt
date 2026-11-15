package es.rafael.calcnumerica.nativa.ui.tabla

import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.core.plot.TablaDeValores
import es.rafael.calcnumerica.nativa.sesion.SesionCalculo
import es.rafael.calcnumerica.nativa.ui.raices.Motivo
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
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Módulo Tabla de valores (fase 19C). */
@OptIn(ExperimentalCoroutinesApi::class)
class TablaValoresViewModelTest {
    @Before
    fun antes() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun despues() = Dispatchers.resetMain()

    private fun fallo(e: EntradaTabla) = InterpreteTabla.planear(e, Contexto()).second!!

    @Test
    fun `cada campo con error se senala`() {
        assertEquals(CampoTabla.FUNCION, fallo(EntradaTabla(funciones = listOf(""))).campo)
        assertEquals(Motivo.Falta, fallo(EntradaTabla(funciones = listOf("", " "))).motivo)
        val segunda = fallo(EntradaTabla(funciones = listOf("x", "1/q")))
        assertEquals(CampoTabla.FUNCION, segunda.campo)
        assertEquals(1, segunda.indice)
        assertEquals(CampoTabla.DESDE, fallo(EntradaTabla(funciones = listOf("x"), desde = "")).campo)
        assertEquals(CampoTabla.HASTA, fallo(EntradaTabla(funciones = listOf("x"), hasta = "uno")).campo)
        assertEquals(CampoTabla.PASO, fallo(EntradaTabla(funciones = listOf("x"), paso = "0")).campo)
        assertEquals(CampoTabla.PASO, fallo(EntradaTabla(funciones = listOf("x"), paso = "1e-6")).campo) // 10⁶ + 1 filas
        assertEquals(CampoTabla.PUNTOS, fallo(EntradaTabla(funciones = listOf("x"), modo = ModoPaso.PUNTOS, puntos = "2.5")).campo)
        assertEquals(CampoTabla.PUNTOS, fallo(EntradaTabla(funciones = listOf("x"), modo = ModoPaso.PUNTOS, puntos = "1")).campo)
        // los extremos y el paso admiten expresiones; las funciones vacías de más se ignoran
        val (plan, sinError) = InterpreteTabla.planear(EntradaTabla(funciones = listOf("sin(x)", ""), desde = "0", hasta = "pi", paso = "pi/4"), Contexto())
        assertNull(sinError)
        assertEquals(listOf("sin(x)"), assertNotNull(plan).funciones)
        assertEquals(5, plan.xs.size)
    }

    @Test
    fun `el ejemplo da la tabla con su hueco y se guarda solo lo completo`(): Unit = runBlocking {
        val sesion = SesionCalculo()
        val vm = TablaValoresViewModel(sesion)
        vm.ejemplo()
        vm.calcular()
        val s = withTimeout(30_000) { vm.estado.first { !it.enCurso && it.salida != SalidaTabla.Nada }.salida }
        val t = assertIs<SalidaTabla.Terminada>(s)
        val r = assertIs<Resultado.Exito<*>>(t.resultado, t.resultado.toString())
        val tabla = r.valor as TablaDeValores
        assertTrue(tabla.huecos.isNotEmpty(), "el ejemplo enseña un punto no definido")
        assertNotNull(t.escena)
        val guardada = r.valor.salidas().first().valor as Valor.Tabla
        assertEquals(tabla.numFilas - tabla.filasConHuecos, guardada.numFilas)
        // «Abrir en Gráficos» pasa las funciones y el intervalo de la tabla
        vm.abrirEnGraficos()
        val pedida = assertNotNull(sesion.tomarSolicitudGrafica())
        assertEquals(vm.estado.value.entrada.funciones.filter { it.isNotBlank() }, listOf(pedida.expresion) + pedida.otras)
        assertNotNull(pedida.intervalo)
    }

    @Test
    fun `como mucho cuatro funciones`() {
        val vm = TablaValoresViewModel(SesionCalculo())
        repeat(6) { vm.anadirFuncion() }
        assertEquals(4, vm.estado.value.entrada.funciones.size)
        vm.quitarFuncion(0)
        assertEquals(3, vm.estado.value.entrada.funciones.size)
        repeat(5) { vm.quitarFuncion(0) }
        assertEquals(1, vm.estado.value.entrada.funciones.size)
    }
}
