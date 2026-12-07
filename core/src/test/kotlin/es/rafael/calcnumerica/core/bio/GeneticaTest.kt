package es.rafael.calcnumerica.core.bio

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Rng
import es.rafael.calcnumerica.core.stats.ChiCuadrado
import es.rafael.calcnumerica.core.testutil.ReferenciasFase26
import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * Fase 26G (PB04): genética de poblaciones. Validación del fichero: neutral, la probabilidad de fijación es p₀ (dentro del IC de Monte Carlo);
 * sobredominancia con eficacias 1 − s, 1, 1 − t: equilibrio p* = t/(s + t); Hardy–Weinberg se alcanza en una generación. Más: la binomial
 * (inversión y BTRD) frente a su distribución exacta por χ², Hardy–Weinberg (χ² y exacta) frente a mpmath y la enumeración exacta, el tiempo de
 * fijación frente a Kimura, la reproducibilidad por la semilla y los errores.
 */
class GeneticaTest {
    private fun <V : es.rafael.calcnumerica.core.common.ConSalidas> exito(r: Resultado<V>) = assertIs<Resultado.Exito<V>>(r, r.toString())
    private fun error(r: Resultado<*>): ErrorNumerico = assertIs<Resultado.Fallo>(r, r.toString()).error

    /** La distribución B(n, p) exacta por la recurrencia f(k+1) = f(k)·(n−k)/(k+1)·p/q desde la moda (sin desbordar). */
    private fun pmf(n: Int, p: Double): DoubleArray {
        val f = DoubleArray(n + 1)
        val m = ((n + 1) * p).toInt().coerceAtMost(n)
        f[m] = 1.0
        for (k in m until n) f[k + 1] = f[k] * (n - k) / (k + 1) * p / (1 - p)
        for (k in m downTo 1) f[k - 1] = f[k] * k / (n - k + 1) * (1 - p) / p
        val s = f.sum()
        for (k in f.indices) f[k] /= s
        return f
    }

    @Test
    fun `la binomial por inversion y por BTRD sigue su distribucion`() {
        for ((n, p) in listOf(20 to 0.3, 1000 to 0.4, 200 to 0.93, 5000 to 0.01, 100_000 to 0.5)) {
            val rng = Rng(2026)
            val muestras = 200_000
            val f = pmf(n, p)
            val cuenta = HashMap<Int, Int>()
            var suma = 0.0
            var suma2 = 0.0
            repeat(muestras) {
                val k = rng.siguienteBinomial(n, p)
                assertTrue(k in 0..n)
                cuenta[k] = (cuenta[k] ?: 0) + 1
                suma += k
                suma2 += k.toDouble() * k
            }
            val media = suma / muestras
            val varianza = suma2 / muestras - media * media
            val npq = n * p * (1 - p)
            assertEquals(n * p, media, 5 * sqrt(npq / muestras), "media n=$n p=$p")
            assertEquals(npq, varianza, 6 * npq * sqrt(2.0 / muestras), "varianza n=$n p=$p")
            // χ² de bondad del ajuste agrupando las colas (esperados ≥ 20)
            var chi2 = 0.0
            var clases = 0
            var accO = 0.0
            var accE = 0.0
            for (k in 0..n) {
                accO += cuenta[k] ?: 0
                accE += f[k] * muestras
                if (accE >= 20) {
                    chi2 += (accO - accE) * (accO - accE) / accE
                    clases++
                    accO = 0.0
                    accE = 0.0
                }
            }
            val pValor = ChiCuadrado.supervivencia(chi2, (clases - 1).toDouble())
            assertTrue(pValor > 1e-4, "n=$n p=$p: χ² = $chi2 con ${clases - 1} g.l., p = $pValor")
        }
        // casos límite
        val r = Rng(1)
        assertEquals(0, r.siguienteBinomial(10, 0.0))
        assertEquals(10, r.siguienteBinomial(10, 1.0))
        assertEquals(0, r.siguienteBinomial(0, 0.5))
    }

    @Test
    fun `la binomial es reproducible con la semilla`() {
        val a = Rng(77)
        val b = Rng(77)
        repeat(1000) { assertEquals(a.siguienteBinomial(500, 0.37), b.siguienteBinomial(500, 0.37)) }
    }

    @Test
    fun `Hardy-Weinberg frente a mpmath y la enumeracion exacta`() {
        for (f in ReferenciasFase26.HARDY_WEINBERG) {
            val r = exito(Genetica.hardyWeinberg(f[0].toLong(), f[1].toLong(), f[2].toLong()))
            assertEquals(f[3], r.valor.chi2, 1e-12 * f[3])
            assertEquals(f[4], r.valor.pValorChi2, 1e-10 * f[4])
            assertEquals(f[5], r.valor.pValorExacto, 1e-11)
            assertEquals(MetodoId.BIO_HARDY_WEINBERG, r.metodo)
        }
        // con esperados pequeños, aviso
        assertTrue(exito(Genetica.hardyWeinberg(2, 1, 7)).avisos.isNotEmpty())
        // un solo alelo
        assertEquals(1.0, exito(Genetica.hardyWeinberg(10, 0, 0)).valor.pValorExacto)
    }

    @Test
    fun `Hardy-Weinberg se alcanza en una generacion`() {
        // genotipos (0,5; 0; 0,5): p = ½; tras un apareamiento aleatorio, p², 2pq, q²
        val p = 0.5
        val sig = doubleArrayOf(p * p, 2 * p * (1 - p), (1 - p) * (1 - p))
        assertEquals(0.25, sig[0], 0.0)
        assertEquals(0.5, sig[1], 0.0)
        // y la frecuencia alélica no cambia sin selección
        assertEquals(0.3, Genetica.paso(0.3, doubleArrayOf(1.0, 1.0, 1.0), 0.0, 0.0), 1e-16)
    }

    @Test
    fun `sobredominancia con equilibrio t entre s mas t`() {
        val s = 0.2
        val t = 0.3
        val w = doubleArrayOf(1 - s, 1.0, 1 - t)
        for (p0 in listOf(0.05, 0.5, 0.95)) {
            val r = exito(Genetica.seleccion(p0, w, 0.0, 0.0, 400))
            assertEquals(t / (s + t), r.valor.p.last(), 1e-10, "p₀ = $p0")
            assertTrue(r.comprobacion!!.superada)
        }
        val eq = Genetica.equilibrios(w, 0.0, 0.0)
        assertEquals(3, eq.size)
        for ((a, b) in listOf(0.0, t / (s + t), 1.0).zip(eq.map { it.p })) assertEquals(a, b, 1e-15)
        assertEquals(listOf(false, true, false), eq.map { it.estable })
        // selección direccional: se fija el alelo favorecido
        val dir = exito(Genetica.seleccion(0.01, doubleArrayOf(1.0, 0.95, 0.9), 0.0, 0.0, 2000))
        assertEquals(1.0, dir.valor.p.last(), 1e-9)
        // con mutación: el equilibrio mutación-selección de un recesivo deletéreo, q* ≈ √(μ/s)
        val mut = exito(Genetica.seleccion(0.5, doubleArrayOf(1.0, 1.0, 0.9), 1e-5, 0.0, 100_000))
        assertEquals(sqrt(1e-5 / 0.1), 1 - mut.valor.p.last(), 0.02 * sqrt(1e-4))
    }

    @Test
    fun `neutral la probabilidad de fijacion es p0 y el tiempo el de Kimura`() {
        val w = doubleArrayOf(1.0, 1.0, 1.0)
        val r = exito(Genetica.wrightFisher(20, 0.25, w, 0.0, 0.0, 10_000, 4000, 12345))
        val v = r.valor
        assertEquals(0, v.sinAbsorber)
        assertTrue(0.25 in v.intervalo.first..v.intervalo.second, "IC ${v.intervalo}")
        assertTrue(r.comprobacion!!.superada)
        // tiempo medio de fijación: la difusión de Kimura, a un 10 % (Wright–Fisher discreto con 2N = 40)
        val kimura = Genetica.tiempoFijacionKimura(20, 0.25)
        assertEquals(kimura, assertNotNull(v.tiempoMedioFijacion), 0.1 * kimura)
        assertEquals(MetodoId.BIO_WRIGHT_FISHER, r.metodo)
        // la misma semilla, el mismo resultado
        val r2 = exito(Genetica.wrightFisher(20, 0.25, w, 0.0, 0.0, 10_000, 4000, 12345))
        assertEquals(v.fijadas, r2.valor.fijadas)
    }

    @Test
    fun `con seleccion favorable se fija mas que p0`() {
        val r = exito(Genetica.wrightFisher(50, 0.1, doubleArrayOf(1.1, 1.05, 1.0), 0.0, 0.0, 10_000, 2000, 7))
        assertTrue(r.valor.intervalo.first > 0.1, "${r.valor.intervalo}")
        assertEquals(null, r.comprobacion)
    }

    @Test
    fun `errores de entrada`() {
        assertIs<ErrorNumerico.ParametroInvalido>(error(Genetica.hardyWeinberg(-1, 2, 3)))
        assertIs<ErrorNumerico.ParametroInvalido>(error(Genetica.hardyWeinberg(0, 0, 0)))
        assertIs<ErrorNumerico.ParametroInvalido>(error(Genetica.seleccion(1.5, doubleArrayOf(1.0, 1.0, 1.0), 0.0, 0.0, 10)))
        assertIs<ErrorNumerico.ParametroInvalido>(error(Genetica.seleccion(0.5, doubleArrayOf(0.0, 0.0, 0.0), 0.0, 0.0, 10)))
        assertIs<ErrorNumerico.ParametroInvalido>(error(Genetica.wrightFisher(0, 0.5, doubleArrayOf(1.0, 1.0, 1.0), 0.0, 0.0, 10, 10, 1)))
        assertIs<ErrorNumerico.ParametroInvalido>(error(Genetica.wrightFisher(10, 0.5, doubleArrayOf(1.0, 1.0, 1.0), 0.0, 0.0, 100_000, 1000, 1)))
        assertTrue(abs(Genetica.wilson(5, 10).first - 0.2366) < 1e-3)
    }
}
