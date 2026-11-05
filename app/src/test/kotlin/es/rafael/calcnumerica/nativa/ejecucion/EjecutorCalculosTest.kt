package es.rafael.calcnumerica.nativa.ejecucion

import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Trabajo
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.testutil.RelojFalso
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.test.assertIs

@OptIn(ExperimentalCoroutinesApi::class)
class EjecutorCalculosTest {
    private fun ok(x: Double = 1.0): Resultado<Valor.Escalar> =
        Resultado.exito(Valor.Escalar(x), CriterioParada.Exacto, MetodoId.SUMA_COMPENSADA)

    /** Bucle que solo termina por cancelación o límite: `punto()` siempre lanza al final. */
    private fun bucleInfinito(ctx: ContextoCalculo): Nothing {
        while (true) ctx.punto()
    }

    /** Cuenta una evaluación por vuelta, sin fin. */
    private fun contandoSinFin(ctx: ContextoCalculo): Nothing {
        while (true) {
            ctx.contarEvaluaciones()
            ctx.punto()
        }
    }

    private suspend fun <V : es.rafael.calcnumerica.core.common.ConSalidas> StateFlow<EstadoTrabajo<V>>.esperarFin(): Resultado<V> =
        withTimeout(5_000) { first { it is EstadoTrabajo.Terminado } }.let { (it as EstadoTrabajo.Terminado<V>).resultado }

    // ---------- con el planificador de pruebas (tiempo virtual, determinista) ----------

    @Test
    fun `un trabajo correcto pasa de EnCurso a Terminado con Exito`() = runTest {
        val ejecutor = EjecutorCalculos(this, StandardTestDispatcher(testScheduler), RelojFalso())
        val estado = ejecutor.lanzar(Trabajo { ok(42.0) }, Limites.Predeterminados, largo = false)
        assertEquals(EstadoTrabajo.EnCurso(null, null), estado.value)
        advanceUntilIdle()
        val fin = assertIs<EstadoTrabajo.Terminado<Valor.Escalar>>(estado.value)
        assertEquals(Valor.Escalar(42.0), assertIs<Resultado.Exito<Valor.Escalar>>(fin.resultado).valor)
    }

    @Test
    fun `el progreso del trabajo llega al estado y el ultimo estado es Terminado`() = runTest {
        // Reloj que avanza 1 s por lectura: el limitador (100 ms) deja pasar todos los avisos.
        val ejecutor = EjecutorCalculos(this, StandardTestDispatcher(testScheduler), RelojFalso(pasoMs = 1_000L))
        val estado = ejecutor.lanzar(
            Trabajo { ctx ->
                for (i in 1..5) ctx.progreso(i / 5.0, "etapa")
                ok()
            },
            Limites.Predeterminados,
            largo = false,
        )
        val vistos = mutableListOf<EstadoTrabajo<Valor.Escalar>>()
        val recolector = launch(UnconfinedTestDispatcher(testScheduler)) { estado.toList(vistos) }
        advanceUntilIdle()
        recolector.cancel()
        val fracciones = vistos.filterIsInstance<EstadoTrabajo.EnCurso>().mapNotNull { it.fraccion }
        assertTrue("se esperaban avisos de progreso: $vistos", fracciones.isNotEmpty())
        assertEquals(fracciones.sorted(), fracciones)
        assertEquals("etapa", vistos.filterIsInstance<EstadoTrabajo.EnCurso>().last().etapa)
        assertIs<EstadoTrabajo.Terminado<Valor.Escalar>>(vistos.last())
    }

    @Test
    fun `largo avisa antes de empezar y no largo no avisa`() = runTest {
        var avisos = 0
        val ejecutor = EjecutorCalculos(this, StandardTestDispatcher(testScheduler), RelojFalso(), alIniciarLargo = { avisos++ })
        ejecutor.lanzar(Trabajo { ok() }, Limites.Predeterminados, largo = false)
        advanceUntilIdle()
        assertEquals(0, avisos)
        ejecutor.lanzar(Trabajo { ok() }, Limites.Predeterminados, largo = true)
        advanceUntilIdle()
        assertEquals(1, avisos)
    }

    @Test
    fun `limite de evaluaciones y de tiempo con reloj falso`() = runTest {
        val ejecutor = EjecutorCalculos(this, StandardTestDispatcher(testScheduler), RelojFalso(pasoMs = 5L))
        val porEvaluaciones = ejecutor.lanzar(
            Trabajo<Valor.Escalar> { ctx -> contandoSinFin(ctx) },
            Limites(100L, 60_000L, 10L),
            largo = false,
        )
        advanceUntilIdle()
        val f1 = assertIs<Resultado.Fallo>(assertIs<EstadoTrabajo.Terminado<Valor.Escalar>>(porEvaluaciones.value).resultado)
        assertEquals(ErrorNumerico.LimiteEvaluaciones(100L), f1.error)

        val porTiempo = ejecutor.lanzar(Trabajo { ctx -> bucleInfinito(ctx) }, Limites(Long.MAX_VALUE, 200L, 10L), largo = false)
        advanceUntilIdle()
        val f2 = assertIs<Resultado.Fallo>(assertIs<EstadoTrabajo.Terminado<Valor.Escalar>>(porTiempo.value).resultado)
        assertEquals(ErrorNumerico.LimiteTiempo(200L), f2.error)
    }

    @Test
    fun `una excepcion del trabajo no tumba la aplicacion`() = runTest {
        val ejecutor = EjecutorCalculos(this, StandardTestDispatcher(testScheduler), RelojFalso())
        val estado = ejecutor.lanzar(Trabajo<Valor.Escalar> { error("fallo simulado") }, Limites.Predeterminados, largo = false)
        advanceUntilIdle()
        val f = assertIs<Resultado.Fallo>(assertIs<EstadoTrabajo.Terminado<Valor.Escalar>>(estado.value).resultado)
        assertIs<ErrorNumerico.ErrorInterno>(f.error)
    }

    // ---------- con hilos reales (la cancelación es cooperativa y concurrente) ----------

    @Test
    fun `cancelar detiene un calculo sin fin en menos de 500 ms`() = runBlocking {
        val ejecutor = EjecutorCalculos(this, Dispatchers.Default)
        val arrancado = CountDownLatch(1)
        val estado = ejecutor.lanzar(
            Trabajo { ctx -> arrancado.countDown(); bucleInfinito(ctx) },
            Limites.Predeterminados,
            largo = false,
        )
        assertTrue(arrancado.await(5, TimeUnit.SECONDS))
        val t0 = System.nanoTime()
        ejecutor.cancelar()
        val resultado = estado.esperarFin()
        val ms = (System.nanoTime() - t0) / 1e6
        assertEquals(ErrorNumerico.Cancelado, assertIs<Resultado.Fallo>(resultado).error)
        assertTrue("tardó $ms ms en cancelarse", ms < 500)
    }

    @Test
    fun `lanzar otro trabajo cancela el anterior sin mezclar sus estados`() = runBlocking {
        val ejecutor = EjecutorCalculos(this, Dispatchers.Default)
        val arrancado = CountDownLatch(1)
        val primero = ejecutor.lanzar(Trabajo { ctx -> arrancado.countDown(); bucleInfinito(ctx) }, Limites.Predeterminados, largo = false)
        assertTrue(arrancado.await(5, TimeUnit.SECONDS))
        val segundo = ejecutor.lanzar(Trabajo { ok(7.0) }, Limites.Predeterminados, largo = false)
        assertEquals(ErrorNumerico.Cancelado, assertIs<Resultado.Fallo>(primero.esperarFin()).error)
        assertEquals(Valor.Escalar(7.0), assertIs<Resultado.Exito<Valor.Escalar>>(segundo.esperarFin()).valor)
    }

    @Test
    fun `cancelar el alcance (ViewModel destruido) detiene el calculo`() = runBlocking {
        val alcance = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val ejecutor = EjecutorCalculos(alcance, Dispatchers.Default)
        val arrancado = CountDownLatch(1)
        val estado = ejecutor.lanzar(Trabajo { ctx -> arrancado.countDown(); bucleInfinito(ctx) }, Limites.Predeterminados, largo = false)
        assertTrue(arrancado.await(5, TimeUnit.SECONDS))
        alcance.cancel()
        assertEquals(ErrorNumerico.Cancelado, assertIs<Resultado.Fallo>(estado.esperarFin()).error)
    }

    @Test
    fun `un alcance ya cancelado no deja el estado colgado en EnCurso`() = runBlocking {
        val alcance = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        alcance.cancel()
        val estado = EjecutorCalculos(alcance, Dispatchers.Default).lanzar(Trabajo { ok() }, Limites.Predeterminados, largo = false)
        assertEquals(ErrorNumerico.Cancelado, assertIs<Resultado.Fallo>(estado.esperarFin()).error)
    }

    @Test
    fun `el limite de tiempo real corta un bucle sin fin`() = runBlocking {
        val ejecutor = EjecutorCalculos(this, Dispatchers.Default)
        val estado = ejecutor.lanzar(Trabajo { ctx -> bucleInfinito(ctx) }, Limites(Long.MAX_VALUE, 100L, 10L), largo = false)
        assertEquals(ErrorNumerico.LimiteTiempo(100L), assertIs<Resultado.Fallo>(estado.esperarFin()).error)
    }

    @Test
    fun `un calculo que termina no queda marcado como cancelado`() = runBlocking {
        val ejecutor = EjecutorCalculos(this, Dispatchers.Default)
        val estado = ejecutor.lanzar(Trabajo { ok(3.0) }, Limites.Predeterminados, largo = false)
        val r = estado.esperarFin()
        ejecutor.cancelar() // cancelar con el trabajo ya terminado es inocuo
        assertFalse(r is Resultado.Fallo)
    }
}
