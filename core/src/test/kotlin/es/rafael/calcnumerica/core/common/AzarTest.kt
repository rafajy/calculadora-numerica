package es.rafael.calcnumerica.core.common

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.stats.ChiCuadrado
import es.rafael.calcnumerica.core.stats.Normal
import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/** Fase 19F: el generador SplitMix64 de la 14B con la normal (Marsaglia) y los enteros sin sesgo; pruebas estadísticas con semilla fija. */
class AzarTest {
    @Test
    fun `la misma semilla da la misma secuencia y otra semilla otra`() {
        val a = Rng(42)
        val b = Rng(42)
        repeat(1000) {
            assertEquals(a.siguienteDouble().toRawBits(), b.siguienteDouble().toRawBits())
            assertEquals(a.siguienteNormal().toRawBits(), b.siguienteNormal().toRawBits())
            assertEquals(a.siguienteEntre(-3, 9), b.siguienteEntre(-3, 9))
        }
        val c = Rng(43)
        val d = Rng(42)
        assertTrue((0 until 100).count { c.siguienteDouble() != d.siguienteDouble() } > 95)
        // las secuencias de antes no cambian (prácticas y matrices aleatorias de las fases 6A y 14B)
        assertEquals(-7995527694508729151L, Rng(1).siguienteLong())
    }

    @Test
    fun `uniformidad con chi cuadrado en 100 casillas`() {
        val r = Rng(19_061L)
        val n = 200_000
        val casillas = IntArray(100)
        repeat(n) {
            val u = r.siguienteDouble()
            assertTrue(u >= 0.0 && u < 1.0)
            casillas[(u * 100).toInt()]++
        }
        val esperado = n / 100.0
        val chi2 = casillas.sumOf { (it - esperado) * (it - esperado) / esperado }
        // 99 grados de libertad: ni demasiado grande (no uniforme) ni demasiado pequeño (demasiado regular)
        assertTrue(chi2 < ChiCuadrado.cuantil(0.999, 99.0), "χ² = $chi2")
        assertTrue(chi2 > ChiCuadrado.cuantil(0.001, 99.0), "χ² = $chi2")
    }

    @Test
    fun `normalidad con Kolmogorov-Smirnov, media y varianza`() {
        val r = Rng(19_062L)
        val n = 50_000
        val x = DoubleArray(n) { r.siguienteNormal() }
        val m = x.average()
        val v = x.sumOf { (it - m) * (it - m) } / (n - 1)
        assertTrue(abs(m) < 4 / sqrt(n.toDouble()), "media $m")
        assertTrue(abs(v - 1) < 0.03, "varianza $v")
        x.sort()
        var d = 0.0
        for (i in x.indices) {
            val f = Normal.cdf(x[i])
            d = maxOf(d, abs(f - i.toDouble() / n), abs((i + 1).toDouble() / n - f))
        }
        // valor crítico de KS al 1 %: 1,628/√n
        assertTrue(d < 1.628 / sqrt(n.toDouble()), "D = $d")
        // las colas: P(|Z| > 3) ≈ 0,0027
        val colas = x.count { abs(it) > 3 }
        assertTrue(colas in 85..190, "colas: $colas")
    }

    @Test
    fun `enteros uniformes y sin salirse de los extremos`() {
        val r = Rng(19_063L)
        val cuenta = IntArray(7)
        repeat(70_000) {
            val k = r.siguienteEntre(-3, 3)
            assertTrue(k in -3L..3L)
            cuenta[(k + 3).toInt()]++
        }
        val chi2 = cuenta.sumOf { (it - 10_000.0) * (it - 10_000.0) / 10_000.0 }
        assertTrue(chi2 < ChiCuadrado.cuantil(0.999, 6.0), "χ² = $chi2 con ${cuenta.toList()}")
        assertEquals(5L, r.siguienteEntre(5, 5))
        // un intervalo enorme (2⁵³) sin sesgo de módulo apreciable: la media cae en el centro
        val grande = 1L shl 53
        val media = (0 until 20_000).sumOf { r.siguienteEntre(-grande, grande).toDouble() / grande } / 20_000
        assertTrue(abs(media) < 0.03, "media $media")
        assertFailsWith<IllegalArgumentException> { r.siguienteEntre(2, 1) }
    }

    @Test
    fun `uniforme abierta nunca da 0 ni 1`() {
        val r = Rng(7)
        repeat(100_000) {
            val u = r.siguienteAbierto()
            assertTrue(u > 0.0 && u < 1.0)
        }
    }
}
