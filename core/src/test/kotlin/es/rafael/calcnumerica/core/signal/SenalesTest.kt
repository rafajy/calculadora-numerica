package es.rafael.calcnumerica.core.signal

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Rng
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** Fourier y señales (fase 17F): FFT (base 2 y Bluestein), espectro con ventanas y filtros. */
class SenalesTest {
    /** DFT directa O(n²), la referencia. */
    private fun dft(re: DoubleArray, im: DoubleArray): Pair<DoubleArray, DoubleArray> {
        val n = re.size
        val r = DoubleArray(n)
        val i = DoubleArray(n)
        for (k in 0 until n) for (j in 0 until n) {
            val a = -2 * PI * ((k.toLong() * j) % n) / n
            r[k] += re[j] * cos(a) - im[j] * sin(a)
            i[k] += re[j] * sin(a) + im[j] * cos(a)
        }
        return r to i
    }

    @Test
    fun `la fft coincide con la dft directa para cualquier n, tambien primos`() {
        val rng = Rng(17)
        for (n in listOf(1, 2, 3, 5, 8, 12, 16, 31, 64, 97, 100, 128, 255, 1000)) {
            val re = DoubleArray(n) { rng.siguienteDouble() * 2 - 1 }
            val im = DoubleArray(n) { rng.siguienteDouble() * 2 - 1 }
            val (fr, fi) = Fft.transformar(re, im)
            val (dr, di) = dft(re, im)
            val escala = sqrt(n.toDouble())
            for (k in 0 until n) {
                assertTrue(hypot(fr[k] - dr[k], fi[k] - di[k]) <= 1e-12 * n * escala, "n = $n, k = $k")
            }
            // la inversa devuelve la señal
            val (ir, ii) = Fft.transformar(fr, fi, inversa = true)
            for (k in 0 until n) assertTrue(hypot(ir[k] - re[k], ii[k] - im[k]) <= 1e-13 * n, "inversa, n = $n")
        }
    }

    private fun muestreo(f: (Double) -> Double, fs: Double, n: Int) = DoubleArray(n) { f(it / fs) }

    @Test
    fun `el pico de un seno de 5 hz esta en 5 hz con su amplitud`() {
        val y = muestreo({ t -> sin(2 * PI * 5 * t) }, 100.0, 100)
        for (v in Ventana.entries) {
            val e = assertIs<Resultado.Exito<Espectro>>(Espectros.calcular(y, 100.0, v)).valor
            assertEquals(5.0, e.frecuenciaDominante, 1e-9, "$v")
            assertEquals(1.0, e.amplitudDominante, if (v == Ventana.RECTANGULAR) 1e-12 else 0.02, "$v")
        }
        // Parseval: la comprobación se cumple
        val r = assertIs<Resultado.Exito<Espectro>>(Espectros.calcular(y, 100.0, Ventana.RECTANGULAR))
        assertTrue(r.comprobacion!!.superada)
        // frecuencia que no cae en un punto de la malla: la interpolación parabólica la afina
        val z = muestreo({ t -> 2 * cos(2 * PI * 7.3 * t) }, 64.0, 256)
        val ez = (Espectros.calcular(z, 64.0, Ventana.HANN) as Resultado.Exito).valor
        assertEquals(7.3, ez.frecuenciaDominante, 0.02)
        assertEquals(2.0, ez.amplitudDominante, 0.05)
        // con la rectangular, el estimador de Jacobsen también afina una frecuencia fuera de la malla
        val er = (Espectros.calcular(z, 64.0, Ventana.RECTANGULAR) as Resultado.Exito).valor
        assertEquals(7.3, er.frecuenciaDominante, 0.02)
        assertEquals(2.0, er.amplitudDominante, 0.05)
        // una continua grande no se esparce con la ventana y no roba el pico: 10 + 0,1·sin(2π·1·t) da 1 Hz, no 0,5 Hz
        val dc = (Espectros.calcular(muestreo({ t -> 10 + 0.1 * sin(2 * PI * t) }, 20.0, 40), 20.0, Ventana.HANN) as Resultado.Exito).valor
        assertEquals(1.0, dc.frecuenciaDominante, 1e-9)
        assertEquals(0.1, dc.amplitudDominante, 1e-9)
        assertEquals(10.0, dc.media, 1e-12)
        // la componente continua
        val c = (Espectros.calcular(DoubleArray(50) { 3.0 }, 10.0, Ventana.RECTANGULAR) as Resultado.Exito).valor
        assertEquals(3.0, c.amplitud[0], 1e-14)
    }

    @Test
    fun `un paso bajo quita el seno de 20 hz y deja el de 5`() {
        val fs = 200.0
        val n = 400
        val y = muestreo({ t -> sin(2 * PI * 5 * t) + 0.5 * sin(2 * PI * 20 * t) }, fs, n)
        val f = assertIs<Resultado.Exito<SenalFiltrada>>(Filtros.filtrar(y, fs, TipoFiltro.PASO_BAJO, 10.0, null)).valor
        for (k in 0 until n) assertEquals(sin(2 * PI * 5 * k / fs), f.filtrada[k], 1e-10, "k = $k")
        val alto = (Filtros.filtrar(y, fs, TipoFiltro.PASO_ALTO, 10.0, null) as Resultado.Exito).valor
        for (k in 0 until n) assertEquals(0.5 * sin(2 * PI * 20 * k / fs), alto.filtrada[k], 1e-10)
        val banda = (Filtros.filtrar(y, fs, TipoFiltro.PASO_BANDA, 15.0, 25.0) as Resultado.Exito).valor
        for (k in 0 until n) assertEquals(0.5 * sin(2 * PI * 20 * k / fs), banda.filtrada[k], 1e-10)
        // frecuencias imposibles: error tipado
        assertIs<Resultado.Fallo>(Filtros.filtrar(y, fs, TipoFiltro.PASO_BAJO, 150.0, null))
        assertIs<Resultado.Fallo>(Filtros.filtrar(y, fs, TipoFiltro.PASO_BANDA, 25.0, 15.0))
    }

    @Test
    fun `escala y errores`() {
        for (s in listOf(1e-8, 1e8)) {
            val y = muestreo({ t -> s * sin(2 * PI * 5 * t) }, 100.0, 100)
            val e = (Espectros.calcular(y, 100.0, Ventana.RECTANGULAR) as Resultado.Exito).valor
            assertEquals(s, e.amplitudDominante, 1e-12 * s)
        }
        assertIs<Resultado.Fallo>(Espectros.calcular(doubleArrayOf(1.0), 10.0, Ventana.HANN))
        assertIs<Resultado.Fallo>(Espectros.calcular(doubleArrayOf(1.0, 2.0, Double.NaN), 10.0, Ventana.HANN))
        assertIs<Resultado.Fallo>(Espectros.calcular(doubleArrayOf(1.0, 2.0, 3.0), -1.0, Ventana.HANN))
        assertTrue(abs(Ventana.HANN.peso(0, 8)) < 1e-15)
    }

    @Test
    fun `muestreo, tiempos y dft completa`() {
        // función muestreada: n puntos desde t0 con frecuencia fs; un punto no definido es un error con su instante
        val m = assertIs<Resultado.Exito<SenalMuestreada>>(Muestreo.funcion({ t -> 2 * t }, 1.0, 4.0, 5)).valor
        assertEquals(listOf(2.0, 2.5, 3.0, 3.5, 4.0), m.y.toList())
        assertEquals(1.0 + 4 * 0.25, m.tiempos.last(), 1e-15)
        val nd = assertIs<Resultado.Fallo>(Muestreo.funcion({ t -> if (t > 1.6) Double.NaN else t }, 1.0, 4.0, 5))
        assertTrue("1.75" in nd.error.mensaje, nd.error.mensaje)
        // tiempos uniformes: fs = 1/paso; no uniformes: error con la fila
        assertEquals(50.0, (Muestreo.frecuenciaDeTiempos(DoubleArray(11) { 3.0 + it * 0.02 }) as Resultado.Exito).valor.valor, 1e-9)
        val nu = assertIs<Resultado.Fallo>(Muestreo.frecuenciaDeTiempos(doubleArrayOf(0.0, 0.1, 0.2, 0.35, 0.4)))
        assertTrue("4" in nu.error.mensaje)
        // DFT completa: los n valores complejos; X₀ = suma
        val rd = assertIs<Resultado.Exito<TransformadaDiscreta>>(Espectros.dft(doubleArrayOf(1.0, 2.0, 3.0, 4.0)))
        val d = rd.valor
        assertEquals(10.0, d.re[0], 1e-15); assertEquals(-2.0, d.re[1], 1e-15); assertEquals(2.0, d.im[1], 1e-15); assertEquals(-2.0, d.re[2], 1e-15)
        assertTrue(rd.comprobacion!!.superada)
    }
}
