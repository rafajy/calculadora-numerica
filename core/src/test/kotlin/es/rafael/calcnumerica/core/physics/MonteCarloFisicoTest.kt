package es.rafael.calcnumerica.core.physics

import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sinh
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * Fase 26M (PF06): física estadística por Monte Carlo. Validación del fichero: el pico del calor específico se acerca a T_c = 2/ln(1 + √2) al
 * pasar de L = 8 a L = 32; por debajo de T_c, la M media coincide con la de Onsager–Yang dentro del error; ⟨x²⟩ = n dentro del IC; el umbral
 * de percolación de la red cuadrada es 0,5927 ± el error con L = 64; misma semilla, mismo resultado (también en ART, en CoreEnDispositivoTest).
 * Más: Wolff frente a Metropolis, las caminatas en 2D y 3D, Hoshen–Kopelman en casos conocidos y los errores.
 */
class MonteCarloFisicoTest {
    private fun <V : ConSalidas> exito(r: Resultado<V>) = assertIs<Resultado.Exito<V>>(r, r.toString())
    private fun error(r: Resultado<*>): ErrorNumerico = assertIs<Resultado.Fallo>(r, r.toString()).error
    private val tc = 2 / ln(1 + sqrt(2.0))

    private fun onsager(t: Double) = (1 - sinh(2 / t).pow(-4)).pow(1.0 / 8)

    @Test
    fun `el pico del calor especifico se acerca a Tc al crecer L`() {
        val t = DoubleArray(25) { 2.0 + 0.025 * it }
        val b8 = exito(MonteCarloFisico.barridoIsing(8, t, 0.0, 2000, 20000, DinamicaIsing.METROPOLIS, 1))
        assertEquals(MetodoId.FIS_ISING_BARRIDO, b8.metodo)
        val b32 = exito(MonteCarloFisico.barridoIsing(32, t, 0.0, 2000, 8000, DinamicaIsing.WOLFF, 1)).valor
        val p8 = b8.valor.tPico
        val p32 = b32.tPico
        assertTrue(abs(p32 - tc) < abs(p8 - tc), "pico L=8 en $p8, L=32 en $p32 (T_c = $tc)")
        assertTrue(abs(p32 - tc) < 0.08, "pico L=32 en $p32")
    }

    @Test
    fun `por debajo de Tc la M media coincide con Onsager-Yang`() {
        for (t in doubleArrayOf(1.8, 2.0, 2.1)) {
            val b = exito(MonteCarloFisico.barridoIsing(32, doubleArrayOf(t), 0.0, 1000, 10000, DinamicaIsing.METROPOLIS, 5)).valor
            val m = b.m[0]
            val e = b.mError[0]
            assertTrue(abs(m - onsager(t)) <= 4 * e + 0.002, "T = $t: M = $m ± $e, Onsager–Yang ${onsager(t)}")
            assertEquals(onsager(t), b.onsager[0]!!, 1e-15)
        }
    }

    @Test
    fun `Metropolis y Wolff frente a la enumeracion exacta de 4x4`() {
        // los 2¹⁶ estados de una red de 4 × 4: la energía media exacta por espín
        for (t in doubleArrayOf(1.5, 2.5, 4.0)) {
            var z = 0.0
            var se = 0.0
            for (c in 0 until (1 shl 16)) {
                val s = ByteArray(16) { if ((c shr it) and 1 == 1) 1 else -1 }
                val e = MonteCarloFisico.energia(s, 4, 0.0)
                val w = kotlin.math.exp(-e / t)
                z += w
                se += w * e
            }
            val exacta = se / z / 16
            for (d in DinamicaIsing.entries) {
                val b = exito(MonteCarloFisico.barridoIsing(4, doubleArrayOf(t), 0.0, 1000, 100000, d, 1)).valor
                assertTrue(abs(b.e[0] - exacta) <= 4 * b.eError[0], "$d, T = $t: ${b.e[0]} ± ${b.eError[0]}, exacta $exacta")
            }
        }
    }

    @Test
    fun `Wolff y Metropolis dan la misma energia`() {
        val t = doubleArrayOf(2.5)
        val m = exito(MonteCarloFisico.barridoIsing(16, t, 0.0, 1000, 10000, DinamicaIsing.METROPOLIS, 2)).valor
        val w = exito(MonteCarloFisico.barridoIsing(16, t, 0.0, 1000, 10000, DinamicaIsing.WOLFF, 3)).valor
        assertTrue(abs(m.e[0] - w.e[0]) <= 4 * sqrt(m.eError[0] * m.eError[0] + w.eError[0] * w.eError[0]), "${m.e[0]} ± ${m.eError[0]} y ${w.e[0]} ± ${w.eError[0]}")
    }

    @Test
    fun `una simulacion a una temperatura con su animacion y la misma semilla`() {
        val r = exito(MonteCarloFisico.ising(24, 1.5, 0.0, 300, DinamicaIsing.METROPOLIS, 41, 9))
        assertEquals(MetodoId.FIS_ISING, r.metodo)
        val s = r.valor
        assertEquals(41, s.fotogramas.size)
        assertEquals(24 * 24, s.fotogramas[0].size)
        assertEquals(301, s.m.size)
        // a T = 1,5 se ordena: |m| final grande
        assertTrue(abs(s.m.last()) > 0.8, "m final ${s.m.last()}")
        val otra = exito(MonteCarloFisico.ising(24, 1.5, 0.0, 300, DinamicaIsing.METROPOLIS, 41, 9)).valor
        assertContentEquals(s.m, otra.m)
        // la energía por espín guardada coincide con la recalculada de la configuración final
        assertEquals(MonteCarloFisico.energia(s.fotogramas.last(), 24, 0.0) / (24 * 24), s.e.last(), 1e-12)
        assertTrue(r.comprobacion!!.superada)
    }

    @Test
    fun `caminatas aleatorias con x cuadrado igual a n dentro del IC`() {
        for (d in 1..3) {
            val c = exito(MonteCarloFisico.caminatas(d, 1000, 4000, 11))
            assertEquals(MetodoId.FIS_CAMINATA, c.metodo)
            val v = c.valor
            assertTrue(1000.0 in v.intervalo.first..v.intervalo.second, "d = $d: ⟨r²⟩ = ${v.r2.last()} IC ${v.intervalo}")
            assertEquals(0.0, v.r2[0], 0.0)
            // en cada paso ⟨r²⟩ ≈ k (dentro de 5 errores)
            for (k in intArrayOf(10, 100, 500)) assertTrue(abs(v.r2[k] - k) <= 5 * v.errores[k] + 1e-9, "d = $d, paso $k: ${v.r2[k]} ± ${v.errores[k]}")
        }
    }

    @Test
    fun `Hoshen-Kopelman en casos conocidos`() {
        // p = 1: un solo racimo que atraviesa; p = 0: ninguno
        val lleno = exito(MonteCarloFisico.percolacion(20, 1.0, 1, 0.0, 1.0, 3, 1)).valor
        assertEquals(1, lleno.racimos)
        assertTrue(lleno.atraviesa)
        assertEquals(400, lleno.mayor)
        val vacio = exito(MonteCarloFisico.percolacion(20, 0.0, 1, 0.0, 1.0, 3, 1)).valor
        assertEquals(0, vacio.racimos)
        // los racimos etiquetados forman componentes conexas (cada par de vecinas ocupadas tiene la misma etiqueta)
        val m = exito(MonteCarloFisico.percolacion(40, 0.55, 1, 0.0, 1.0, 3, 4)).valor
        val l = 40
        for (i in 0 until l) for (j in 0 until l) {
            val a = m.etiquetas[i * l + j]
            if (a == 0) continue
            if (i + 1 < l && m.etiquetas[(i + 1) * l + j] != 0) assertEquals(a, m.etiquetas[(i + 1) * l + j])
            if (j + 1 < l && m.etiquetas[i * l + j + 1] != 0) assertEquals(a, m.etiquetas[i * l + j + 1])
        }
        assertEquals(m.etiquetas.count { it != 0 }, m.tamanos.sum())
    }

    @Test
    fun `umbral de percolacion de la red cuadrada con L 64`() {
        val r = exito(MonteCarloFisico.percolacion(64, 0.59, 400, 0.5, 0.7, 11, 2026))
        assertEquals(MetodoId.FIS_PERCOLACION, r.metodo)
        val v = r.valor
        val u = v.umbral!!
        val e = v.errorUmbral!!
        assertTrue(abs(u - 0.5927) <= max(3 * e, 0.005), "umbral $u ± $e")
        // la probabilidad de atravesar crece con p
        for (k in 1 until v.pAtraviesa.size) assertTrue(v.pAtraviesa[k] >= v.pAtraviesa[k - 1] - 1e-12)
    }

    @Test
    fun `errores tipados`() {
        assertIs<ErrorNumerico.ParametroInvalido>(error(MonteCarloFisico.ising(1, 2.0, 0.0, 10, DinamicaIsing.METROPOLIS, 2, 1)))
        assertIs<ErrorNumerico.ParametroInvalido>(error(MonteCarloFisico.ising(16, -1.0, 0.0, 10, DinamicaIsing.METROPOLIS, 2, 1)))
        assertIs<ErrorNumerico.ParametroInvalido>(error(MonteCarloFisico.ising(16, 2.0, 0.5, 10, DinamicaIsing.WOLFF, 2, 1)))
        assertIs<ErrorNumerico.ParametroInvalido>(error(MonteCarloFisico.caminatas(4, 10, 10, 1)))
        assertIs<ErrorNumerico.ParametroInvalido>(error(MonteCarloFisico.percolacion(16, 1.5, 10, 0.0, 1.0, 3, 1)))
        assertIs<ErrorNumerico.ParametroInvalido>(error(MonteCarloFisico.barridoIsing(16, doubleArrayOf(2.0), 0.0, 10, 10, DinamicaIsing.METROPOLIS, 1)))
    }
}
