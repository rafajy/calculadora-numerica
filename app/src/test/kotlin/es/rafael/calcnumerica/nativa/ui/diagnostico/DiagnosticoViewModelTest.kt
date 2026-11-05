package es.rafael.calcnumerica.nativa.ui.diagnostico

import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.expr.ModoAngulo
import es.rafael.calcnumerica.nativa.ui.comoTexto
import es.rafael.calcnumerica.nativa.ui.exactoComoTexto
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

    // ---------- campo de expresión (fase 1A) ----------

    private suspend fun DiagnosticoViewModel.esperarSalida(texto: String): SalidaExpresion =
        withTimeout(10_000) { estado.first { it.salidaExpresion?.texto == texto } }.salidaExpresion!!

    @Test
    fun `calcular una expresion devuelve su resultado`() = runBlocking {
        val vm = DiagnosticoViewModel()
        vm.calcular("2^3^2")
        val r = assertIs<Resultado.Exito<Valor>>(vm.esperarSalida("2^3^2").resultado)
        assertEquals(512.0, (r.valor as Valor.Escalar).valor, 0.0)
    }

    @Test
    fun `un error de sintaxis conserva el texto y senala el caracter`() = runBlocking {
        val vm = DiagnosticoViewModel()
        vm.calcular("2+*3")
        val salida = vm.esperarSalida("2+*3")
        val f = assertIs<Resultado.Fallo>(salida.resultado)
        assertEquals(2, posicionDelError(f.error))
    }

    @Test
    fun `las variables y funciones persisten entre calculos y se listan en la sesion`() = runBlocking {
        val vm = DiagnosticoViewModel()
        vm.calcular("a=3; b=a^2+1")
        vm.esperarSalida("a=3; b=a^2+1")
        vm.calcular("f(x)=x^2+1")
        vm.esperarSalida("f(x)=x^2+1")
        vm.calcular("b*f(2)")
        val r = assertIs<Resultado.Exito<Valor>>(vm.esperarSalida("b*f(2)").resultado)
        assertEquals(50.0, (r.valor as Valor.Escalar).valor, 0.0)
        val e = vm.estado.value
        assertEquals(50.0, (e.ans as Valor.Escalar).valor, 0.0)
        assertEquals(listOf("a", "b"), e.variables.map { it.nombre })
        assertEquals("3", e.variables[0].fuente) // a=3 se guarda como expresión viva "3" (no depende de nada)
        assertEquals("a^2+1", e.variables[1].fuente)
        assertEquals(10.0, (e.variables[1].valor as Valor.Escalar).valor, 0.0)
        assertEquals(listOf("f(x) = x^2+1"), e.funciones)
    }

    @Test
    fun `un nombre desconocido se senala con su posicion`() = runBlocking {
        val vm = DiagnosticoViewModel()
        vm.calcular("2xy")
        val f = assertIs<Resultado.Fallo>(vm.esperarSalida("2xy").resultado)
        assertEquals(1, posicionDelError(f.error))
    }

    // ---------- fase 1B: complejos, exactos y modo de ángulo ----------

    @Test
    fun `un complejo y un exacto llegan como resultado`() = runBlocking {
        val vm = DiagnosticoViewModel()
        vm.calcular("sqrt(-4)")
        val c = assertIs<Resultado.Exito<Valor>>(vm.esperarSalida("sqrt(-4)").resultado).valor
        assertEquals("0 + 2i", c.comoTexto())
        vm.calcular("sin(pi)")
        val e = assertIs<Resultado.Exito<Valor>>(vm.esperarSalida("sin(pi)").resultado).valor
        assertEquals(0.0, (e as Valor.Escalar).valor, 0.0)
    }

    @Test
    fun `cambiar el modo de angulo afecta a lo que se calcula despues`() = runBlocking {
        val vm = DiagnosticoViewModel()
        assertEquals(ModoAngulo.RADIANES, vm.estado.value.modoAngulo)
        vm.cambiarModoAngulo(ModoAngulo.GRADOS)
        assertEquals(ModoAngulo.GRADOS, vm.estado.value.modoAngulo)
        vm.calcular("sin(30)")
        val r = assertIs<Resultado.Exito<Valor>>(vm.esperarSalida("sin(30)").resultado).valor
        assertEquals(0.5, (r as Valor.Escalar).valor, 0.0)
        assertEquals("1/2", r.exactoComoTexto())
    }
}
