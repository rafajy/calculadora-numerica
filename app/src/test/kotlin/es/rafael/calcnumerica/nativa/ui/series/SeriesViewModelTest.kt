package es.rafael.calcnumerica.nativa.ui.series

import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.expr.Contexto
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
import kotlin.math.PI
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

/** Módulo Series y límites (fase 17D). */
@OptIn(ExperimentalCoroutinesApi::class)
class SeriesViewModelTest {
    @Before
    fun antes() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun despues() = Dispatchers.resetMain()

    private fun fallo(e: EntradaSeries) = InterpreteSeries.planear(e, Contexto()).second!!

    @Test
    fun `cada campo con error se senala`() {
        assertEquals(CampoSeries.TERMINO, fallo(EntradaSeries(termino = "")).campo)
        assertEquals(Motivo.Falta, fallo(EntradaSeries(termino = "")).motivo)
        assertEquals(CampoSeries.TERMINO, fallo(EntradaSeries(termino = "1/q")).campo)
        assertEquals(CampoSeries.INDICE, fallo(EntradaSeries(termino = "1", indice = "2x")).campo)
        assertEquals(CampoSeries.INDICE, fallo(EntradaSeries(termino = "1", indice = "pi")).campo)
        assertEquals(CampoSeries.DESDE, fallo(EntradaSeries(termino = "1/k", desde = "1.5")).campo)
        assertEquals(CampoSeries.HASTA, fallo(EntradaSeries(OperacionSeries.SUMA, termino = "1/k", hasta = "")).campo)
        assertEquals(CampoSeries.PUNTO, fallo(EntradaSeries(OperacionSeries.LIMITE, funcion = "x", punto = "infinito")).campo)
        assertEquals(CampoSeries.TOLERANCIA, fallo(EntradaSeries(termino = "1/k^2", tolerancia = "2")).campo)
        // el índice puede tener otro nombre, y el punto inf
        assertNull(InterpreteSeries.planear(EntradaSeries(termino = "1/n^2", indice = "n"), Contexto()).second)
        assertNull(InterpreteSeries.planear(EntradaSeries(OperacionSeries.LIMITE, funcion = "1/x", punto = "-inf"), Contexto()).second)
        assertEquals(Double.NEGATIVE_INFINITY, InterpreteSeries.infinito("−∞"))
    }

    @Test
    fun `los ejemplos de cada operacion se calculan`() = runBlocking {
        val vm = SeriesViewModel(SesionCalculo())
        val esperado = mapOf(OperacionSeries.SERIE to PI * PI / 6, OperacionSeries.LIMITE to 1.0, OperacionSeries.PRODUCTO to 1001.0 / 2000)
        for (op in OperacionSeries.entries) {
            vm.cambiar(EntradaSeries(operacion = op))
            vm.ejemplo()
            vm.calcular()
            val s = withTimeout(30_000) { vm.estado.first { !it.enCurso && it.salida != SalidaSeries.Nada }.salida }
            val t = assertIs<SalidaSeries.Terminada>(s, "$op")
            val r = assertIs<Resultado.Exito<*>>(t.resultado, "$op: ${t.resultado}")
            esperado[op]?.let { v -> assertEquals(v, (r.valor.salidas()[0].valor as Valor.Escalar).valor, 1e-9 * v, "$op") }
        }
    }
}
