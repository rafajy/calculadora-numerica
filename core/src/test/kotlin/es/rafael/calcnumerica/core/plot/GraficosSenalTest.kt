package es.rafael.calcnumerica.core.plot

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.signal.Espectros
import es.rafael.calcnumerica.core.signal.Ventana
import kotlin.math.PI
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class GraficosSenalTest {
    @Test
    fun `reducir conserva los picos y acota los puntos`() {
        val n = 1_000_000
        val xs = DoubleArray(n) { it.toDouble() }
        val ys = DoubleArray(n) { if (it == 777_777) 50.0 else if (it == 123_456) -40.0 else sin(it * 1e-3) }
        val (rx, ry) = GraficosSenal.reducir(xs, ys)
        assertTrue(rx.size <= GraficosSenal.MAX_PUNTOS + 2, "${rx.size}")
        assertEquals(50.0, ry.max()); assertEquals(-40.0, ry.min())
        assertTrue((1 until rx.size).all { rx[it] > rx[it - 1] }, "en orden")
    }

    @Test
    fun `escenas de la senal y del espectro`() {
        val y = DoubleArray(200) { sin(2 * PI * 5 * it / 100.0) }
        assertNotNull(GraficosSenal.senal(0.0, 100.0, y, DoubleArray(200)))
        val e = (Espectros.calcular(y, 100.0, Ventana.HANN) as Resultado.Exito).valor
        val esc = GraficosSenal.espectro(e)
        assertTrue(esc.primitivas.any { it is LineaVertical && it.x == e.frecuenciaDominante })
        assertNotNull(GraficosSenal.moduloDft(doubleArrayOf(1.0, 2.0), doubleArrayOf(0.0, 0.0)))
    }
}
