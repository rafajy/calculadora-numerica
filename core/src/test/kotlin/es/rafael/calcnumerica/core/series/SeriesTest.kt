package es.rafael.calcnumerica.core.series

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import kotlin.math.E
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** Series, sumas y límites (fase 17D). */
class SeriesTest {
    private fun ok(r: Resultado<SumaSerie>) = assertIs<Resultado.Exito<SumaSerie>>(r, r.toString())

    @Test
    fun `suma finita compensada`() {
        val r = ok(Series.finita({ k -> 1.0 / (k * k) }, 1, 1000))
        assertEquals(1.6439345666815598, r.valor.valor, 1e-15) // H₁₀₀₀⁽²⁾ = 1,64393456668155980…
        assertEquals(1000, r.valor.terminos)
        // un millón de 0,1: la suma ingenua se desvía, la compensada no
        assertEquals(100_000.0, ok(Series.finita({ 0.1 }, 1, 1_000_000)).valor.valor, 1e-9)
        // vacía: de 5 a 4 es 0
        assertEquals(0.0, ok(Series.finita({ 1.0 }, 5, 4)).valor.valor, 0.0)
        assertEquals(120.0, ok(Series.producto({ k -> k.toDouble() }, 1, 5)).valor.valor, 0.0)
    }

    @Test
    fun `basilea, leibniz y la exponencial con cada aceleracion`() {
        // Σ 1/k² = π²/6: logarítmica (la cola es ~1/n); la aceleran Levin y Richardson
        val basel = ok(Series.infinita({ k -> 1.0 / (k.toDouble() * k) }, 1, MetodoSerie.AUTOMATICO))
        assertEquals(PI * PI / 6, basel.valor.valor, 1e-10 * PI * PI / 6)
        assertTrue(basel.comprobacion!!.superada, basel.comprobacion.toString())
        for (m in listOf(MetodoSerie.LEVIN, MetodoSerie.RICHARDSON)) {
            assertEquals(PI * PI / 6, ok(Series.infinita({ k -> 1.0 / (k.toDouble() * k) }, 1, m)).valor.valor, 1e-9, "$m")
        }
        // Σ (−1)^k/(2k + 1) = π/4: alterna; la aceleran Levin, Wynn y Aitken
        val leibniz = { k: Long -> (if (k % 2 == 0L) 1.0 else -1.0) / (2 * k + 1) }
        for (m in listOf(MetodoSerie.AUTOMATICO, MetodoSerie.LEVIN, MetodoSerie.WYNN, MetodoSerie.AITKEN)) {
            assertEquals(PI / 4, ok(Series.infinita(leibniz, 0, m)).valor.valor, 1e-11, "$m")
        }
        // Σ 1/k! = e, con muy pocos términos
        var f = 1.0
        val fact = DoubleArray(30) { if (it == 0) 1.0 else { f *= it; f } }
        assertEquals(E, ok(Series.infinita({ k -> if (k < 30) 1.0 / fact[k.toInt()] else 0.0 }, 0, MetodoSerie.AUTOMATICO)).valor.valor, 1e-14)
        // Σ (−1)^(k+1)/k = ln 2
        assertEquals(ln(2.0), ok(Series.infinita({ k -> (if (k % 2 == 1L) 1.0 else -1.0) / k }, 1, MetodoSerie.AUTOMATICO)).valor.valor, 1e-12)
    }

    @Test
    fun `una serie divergente no se da como convergente`() {
        // la armónica: los términos tienden a 0 pero la suma crece como ln n
        val h = Series.infinita({ k -> 1.0 / k }, 1, MetodoSerie.AUTOMATICO)
        assertIs<Resultado.Fallo>(h, "la armónica diverge")
        // términos que no tienden a 0
        val c = Series.infinita({ 1.0 }, 1, MetodoSerie.AUTOMATICO)
        assertTrue((c as Resultado.Fallo).error.mensaje.contains("no tienden a 0"))
        // geométrica de razón 2
        assertIs<Resultado.Fallo>(Series.infinita({ k -> 2.0.pow(k.toDouble()) }, 0, MetodoSerie.AUTOMATICO))
    }

    @Test
    fun `un termino no definido es un error con su indice`() {
        val r = Series.infinita({ k -> if (k == 3L) Double.NaN else 1.0 / (k * k) }, 1, MetodoSerie.AUTOMATICO)
        val e = assertIs<ErrorNumerico.FuncionNoDefinida>((r as Resultado.Fallo).error)
        assertEquals(3.0, e.x)
    }

    @Test
    fun `escala de los terminos`() {
        for (s in listOf(1e-8, 1e8)) {
            val r = ok(Series.infinita({ k -> s / (k.toDouble() * k) }, 1, MetodoSerie.AUTOMATICO))
            assertEquals(s * PI * PI / 6, r.valor.valor, 1e-9 * s)
        }
    }

    @Test
    fun `limites`() {
        val l1 = assertIs<Resultado.Exito<ValorLimite>>(Limites.limite({ x -> sin(x) / x }, 0.0, LadoLimite.AMBOS))
        assertEquals(1.0, l1.valor.valor, 1e-12)
        assertEquals(MetodoId.SERIES_LIMITE, l1.metodo)
        val l2 = assertIs<Resultado.Exito<ValorLimite>>(Limites.limite({ x -> (1 + 1 / x).pow(x) }, Double.POSITIVE_INFINITY, LadoLimite.IZQUIERDA))
        assertEquals(E, l2.valor.valor, 1e-8)
        // (x² − 1)/(x − 1) en 1 = 2
        assertEquals(2.0, (Limites.limite({ x -> (x * x - 1) / (x - 1) }, 1.0, LadoLimite.AMBOS) as Resultado.Exito).valor.valor, 1e-12)
        // x·sin(1/x) en 0 = 0
        assertEquals(0.0, (Limites.limite({ x -> x * sin(1 / x) }, 0.0, LadoLimite.DERECHA) as Resultado.Exito).valor.valor, 1e-6)
        // laterales distintos: |x|/x en 0
        val salto = Limites.limite({ x -> abs(x) / x }, 0.0, LadoLimite.AMBOS)
        assertTrue((salto as Resultado.Fallo).error.mensaje.contains("laterales"))
        assertEquals(1.0, (Limites.limite({ x -> abs(x) / x }, 0.0, LadoLimite.DERECHA) as Resultado.Exito).valor.valor, 0.0)
        // a infinito: 1/x² en 0
        assertTrue((Limites.limite({ x -> 1 / (x * x) }, 0.0, LadoLimite.AMBOS) as Resultado.Fallo).error.mensaje.contains("∞"))
        // oscila sin parar: sin(1/x) en 0
        assertIs<Resultado.Fallo>(Limites.limite({ x -> sin(1 / x) }, 0.0, LadoLimite.DERECHA))
        // en −∞: e^x → 0
        assertEquals(0.0, (Limites.limite({ x -> kotlin.math.exp(x) }, Double.NEGATIVE_INFINITY, LadoLimite.DERECHA) as Resultado.Exito).valor.valor, 1e-12)
    }
}
