package es.rafael.calcnumerica.core.signal

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Rng
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * Fase 25H (PM11): señales ampliado. Validación del fichero: Butterworth con −3 dB exacto en el corte; convolución por FFT = directa; Parseval
 * en la DWT ortogonal; Haar de una constante sin detalles; polos del IIR dentro del círculo unidad. Más: FIR por ventana, Chebyshev I con su
 * rizado, correlación, espectrograma de un tono y de un chirp, eliminación de ruido por umbral y los errores.
 */
class SenalesAmpliadoTest {
    private fun <V : ConSalidas> exito(r: Resultado<V>) = assertIs<Resultado.Exito<V>>(r, r.toString())

    private fun db(f: FiltroDigital, frec: Double, fs: Double): Double {
        val h = f.respuesta(frec, fs)
        return 20 * log10(hypot(h[0], h[1]))
    }

    @Test
    fun `Butterworth con menos 3 dB exacto en el corte y polos dentro del circulo`() {
        for (orden in 1..8) for (tipo in listOf(TipoFiltroDigital.PASO_BAJO, TipoFiltroDigital.PASO_ALTO)) {
            val r = exito(DisenoFiltros.iir(FamiliaIir.BUTTERWORTH, tipo, orden, 100.0, 1000.0))
            assertEquals(MetodoId.SENAL_IIR, r.metodo)
            val f = r.valor
            assertEquals(-10 * log10(2.0), db(f, 100.0, 1000.0), 1e-9, "orden $orden, $tipo")
            assertTrue(f.polosRe.indices.all { hypot(f.polosRe[it], f.polosIm[it]) < 1 }, "polos fuera en orden $orden")
            assertEquals(orden, f.polosRe.size)
            // ganancia 1 en la banda de paso
            val paso = if (tipo == TipoFiltroDigital.PASO_BAJO) 0.0 else 500.0
            assertEquals(0.0, db(f, paso, 1000.0), 1e-9)
        }
        // monótono: −3 dB en fc y mucho menos dos octavas más allá (orden 4: unos −48 dB)
        val f4 = exito(DisenoFiltros.iir(FamiliaIir.BUTTERWORTH, TipoFiltroDigital.PASO_BAJO, 4, 50.0, 1000.0)).valor
        assertTrue(db(f4, 200.0, 1000.0) < -45)
    }

    @Test
    fun `Chebyshev I con su rizado`() {
        val f = exito(DisenoFiltros.iir(FamiliaIir.CHEBYSHEV_I, TipoFiltroDigital.PASO_BAJO, 5, 100.0, 1000.0, rizadoDb = 1.0)).valor
        // en la banda de paso oscila entre 0 y −1 dB; en el corte vale −1 dB
        val banda = (0..100).map { db(f, it * 1.0, 1000.0) }
        assertTrue(banda.all { it <= 1e-9 && it >= -1.0 - 1e-9 }, "${banda.minOrNull()}")
        assertEquals(-1.0, db(f, 100.0, 1000.0), 1e-9)
        assertTrue(f.polosRe.indices.all { hypot(f.polosRe[it], f.polosIm[it]) < 1 })
        // de orden par, la ganancia en continua es −rizado
        val p = exito(DisenoFiltros.iir(FamiliaIir.CHEBYSHEV_I, TipoFiltroDigital.PASO_BAJO, 4, 100.0, 1000.0, rizadoDb = 0.5)).valor
        assertEquals(-0.5, db(p, 0.0, 1000.0), 1e-9)
    }

    @Test
    fun `FIR por ventana`() {
        val r = exito(DisenoFiltros.fir(TipoFiltroDigital.PASO_BAJO, 64, 100.0, null, 1000.0, Ventana.HAMMING))
        assertEquals(MetodoId.SENAL_FIR, r.metodo)
        val f = r.valor
        assertEquals(65, f.b.size)
        assertEquals(1.0, f.b.sum(), 1e-12) // ganancia 1 en continua
        for (k in f.b.indices) assertEquals(f.b[k], f.b[f.b.size - 1 - k], 1e-15) // fase lineal
        assertTrue(db(f, 250.0, 1000.0) < -50) // Hamming: atenuación ≥ 53 dB lejos del corte
        assertEquals(-6.02, db(f, 100.0, 1000.0), 0.3) // en fc la ventana da la mitad de amplitud
        // paso banda: 0 dB en el centro
        val pb = exito(DisenoFiltros.fir(TipoFiltroDigital.PASO_BANDA, 100, 100.0, 200.0, 1000.0, Ventana.BLACKMAN)).valor
        assertEquals(0.0, db(pb, 150.0, 1000.0), 0.05)
        assertTrue(db(pb, 400.0, 1000.0) < -60)
        // un paso alto necesita orden par (número impar de coeficientes)
        assertIs<ErrorNumerico.ParametroInvalido>(assertIs<Resultado.Fallo>(DisenoFiltros.fir(TipoFiltroDigital.PASO_ALTO, 63, 100.0, null, 1000.0, Ventana.HANN)).error)
        // aplicar el filtro a dos tonos deja pasar el lento
        val fs = 1000.0
        val x = DoubleArray(2000) { sin(2 * PI * 20 * it / fs) + sin(2 * PI * 300 * it / fs) }
        val y = f.aplicar(x)
        val retraso = 32 // (N − 1)/2 muestras
        for (k in 500 until 1500) assertEquals(sin(2 * PI * 20 * (k - retraso) / fs), y[k], 0.01)
    }

    @Test
    fun `convolucion por FFT igual a la directa y correlacion`() {
        val rng = Rng(5)
        val x = DoubleArray(137) { rng.siguienteNormal() }
        val h = DoubleArray(29) { rng.siguienteNormal() }
        val r = exito(Convolucion.convolucion(x, h))
        assertEquals(MetodoId.SENAL_CONVOLUCION, r.metodo)
        val c = r.valor.valores
        assertEquals(137 + 29 - 1, c.size)
        for (k in c.indices) {
            var s = 0.0
            for (j in h.indices) if (k - j in x.indices) s += x[k - j] * h[j]
            assertEquals(s, c[k], 1e-12)
        }
        // la correlación de una señal consigo misma tiene el máximo en el retardo 0 (= energía)
        val a = exito(Convolucion.correlacion(x, x)).valor
        val k0 = a.retardos.indexOfFirst { it == 0 }
        assertEquals(x.sumOf { it * it }, a.valores[k0], 1e-10)
        assertTrue(a.valores.indices.all { a.valores[it] <= a.valores[k0] + 1e-12 })
        // una señal retrasada 7 muestras: el máximo de la correlación cruzada está en 7
        val y = DoubleArray(137) { if (it >= 7) x[it - 7] else 0.0 }
        val cc = exito(Convolucion.correlacion(y, x)).valor
        assertEquals(7, cc.retardos[cc.valores.indices.maxBy { cc.valores[it] }])
    }

    @Test
    fun `espectrograma de un tono y de un chirp`() {
        val fs = 1000.0
        val tono = DoubleArray(4000) { sin(2 * PI * 125 * it / fs) }
        val e = exito(Espectrograma.calcular(tono, fs, longitud = 256, salto = 128))
        assertEquals(MetodoId.SENAL_ESPECTROGRAMA, e.metodo)
        for (fila in e.valor.db) assertEquals(125.0, e.valor.frecuencias[fila.indices.maxBy { fila[it] }], fs / 256)
        // chirp lineal de 50 a 450 Hz: el pico crece con el tiempo
        val chirp = DoubleArray(8000) { val t = it / fs; sin(2 * PI * (50 * t + 25 * t * t)) }
        val c = exito(Espectrograma.calcular(chirp, fs, 256, 128)).valor
        val picos = c.db.map { fila -> c.frecuencias[fila.indices.maxBy { fila[it] }] }
        assertTrue(picos.zipWithNext().all { (a, b) -> b >= a - fs / 256 }, "$picos")
        assertTrue(picos.last() - picos.first() > 300)
    }

    @Test
    fun `Parseval en la DWT y Haar de una constante`() {
        val rng = Rng(9)
        val x = DoubleArray(256) { rng.siguienteNormal() }
        for (fam in FamiliaOndicula.entries) {
            val r = exito(Ondiculas.transformar(x, fam, niveles = 5))
            assertEquals(MetodoId.SENAL_ONDICULAS, r.metodo)
            val energia = r.valor.aproximacion.sumOf { it * it } + r.valor.detalles.sumOf { d -> d.sumOf { it * it } }
            assertEquals(x.sumOf { it * it }, energia, 1e-10, "$fam")
            // reconstrucción perfecta
            val y = Ondiculas.inversa(r.valor)
            for (k in x.indices) assertEquals(x[k], y[k], 1e-12)
        }
        val constante = exito(Ondiculas.transformar(DoubleArray(64) { 3.0 }, FamiliaOndicula.HAAR, 6)).valor
        assertTrue(constante.detalles.all { d -> d.all { abs(it) < 1e-14 } })
        assertEquals(3.0 * sqrt(64.0), constante.aproximacion.single(), 1e-12)
        // D4 también anula una rampa en los detalles interiores (2 momentos nulos)
        val rampa = exito(Ondiculas.transformar(DoubleArray(64) { it.toDouble() }, FamiliaOndicula.DAUBECHIES4, 1)).valor
        assertTrue(rampa.detalles[0].dropLast(1).all { abs(it) < 1e-12 })
    }

    @Test
    fun `eliminacion de ruido por umbral`() {
        val rng = Rng(21)
        val n = 1024
        val limpia = DoubleArray(n) { sin(2 * PI * 3 * it / n) + 0.5 * sin(2 * PI * 7 * it / n) }
        val ruidosa = DoubleArray(n) { limpia[it] + 0.2 * rng.siguienteNormal() }
        val r = exito(Ondiculas.eliminarRuido(ruidosa, FamiliaOndicula.DAUBECHIES4, niveles = 5)).valor
        val errAntes = sqrt(ruidosa.indices.sumOf { (ruidosa[it] - limpia[it]).let { d -> d * d } } / n)
        val errDespues = sqrt(r.reconstruida.indices.sumOf { (r.reconstruida[it] - limpia[it]).let { d -> d * d } } / n)
        assertTrue(errDespues < 0.5 * errAntes, "$errAntes → $errDespues")
        assertEquals(0.2, r.sigma!!, 0.03) // σ estimada por la mediana de los detalles finos
    }

    @Test
    fun `errores`() {
        assertIs<ErrorNumerico.ParametroInvalido>(assertIs<Resultado.Fallo>(DisenoFiltros.iir(FamiliaIir.BUTTERWORTH, TipoFiltroDigital.PASO_BAJO, 4, 600.0, 1000.0)).error)
        assertIs<ErrorNumerico.ParametroInvalido>(assertIs<Resultado.Fallo>(DisenoFiltros.iir(FamiliaIir.BUTTERWORTH, TipoFiltroDigital.PASO_BAJO, 0, 100.0, 1000.0)).error)
        assertIs<ErrorNumerico.ParametroInvalido>(assertIs<Resultado.Fallo>(Ondiculas.transformar(DoubleArray(10), FamiliaOndicula.HAAR, 5)).error)
        assertIs<ErrorNumerico.ParametroInvalido>(assertIs<Resultado.Fallo>(Convolucion.convolucion(DoubleArray(0), doubleArrayOf(1.0))).error)
    }
}
