package es.rafael.calcnumerica.core.bio

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Rng
import es.rafael.calcnumerica.core.testutil.CasosDeEscala
import kotlin.math.E
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.pow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Fase 24C (B01): crecimiento poblacional. Validación del fichero: logístico K = 10, r = 2, N(0) = 1 (la simulación converge a K) y datos
 * sintéticos que recuperan sus parámetros. Más: las formas cerradas frente a sus EDO (integradas con RK45), la tasa, el tiempo de duplicación y
 * el punto de inflexión con sus fórmulas, los intervalos con ruido de semilla fija, la selección por AIC, la escala de N y de t, y los errores.
 */
class CrecimientoTest {
    private fun <V : ConSalidas> exito(r: Resultado<V>) = assertIs<Resultado.Exito<V>>(r, r.toString())
    private fun error(r: Resultado<*>): ErrorNumerico = assertIs<Resultado.Fallo>(r, r.toString()).error

    @Test
    fun `formas cerradas conocidas`() {
        val p = ParametrosCrecimiento(n0 = 1.0, r = 2.0, k = 10.0, nu = 0.5)
        assertEquals(exp(2.0), Crecimiento.valor(ModeloCrecimiento.EXPONENCIAL, p, 1.0), 1e-14)
        assertEquals(10 / (1 + 9 * exp(-2.0)), Crecimiento.valor(ModeloCrecimiento.LOGISTICO, p, 1.0), 1e-14)
        assertEquals(10 * exp(ln(0.1) * exp(-2.0)), Crecimiento.valor(ModeloCrecimiento.GOMPERTZ, p, 1.0), 1e-13)
        assertEquals(10 / (1 + (10.0.pow(0.5) - 1) * exp(-1.0)).pow(2.0), Crecimiento.valor(ModeloCrecimiento.RICHARDS, p, 1.0), 1e-13)
        // Richards con ν = 1 es el logístico
        assertEquals(Crecimiento.valor(ModeloCrecimiento.LOGISTICO, p, 0.7), Crecimiento.valor(ModeloCrecimiento.RICHARDS, p.copy(nu = 1.0), 0.7), 1e-14)
        // las EDO
        assertEquals(2.0 * 5 * (1 - 0.5), Crecimiento.derivada(ModeloCrecimiento.LOGISTICO, p, 5.0), 1e-14)
        assertEquals(2.0 * 5 * ln(2.0), Crecimiento.derivada(ModeloCrecimiento.GOMPERTZ, p, 5.0), 1e-14)
    }

    @Test
    fun `logistico K 10, r 2, N0 1 - converge a K y la EDO coincide con la forma cerrada`() {
        val r = exito(Crecimiento.simular(ModeloCrecimiento.entries, ParametrosCrecimiento(1.0, 2.0, 10.0, 0.5), 10.0, 201))
        assertEquals(MetodoId.BIO_CRECIMIENTO_SIMULACION, r.metodo)
        val s = r.valor
        val log = s.curvas.getValue(ModeloCrecimiento.LOGISTICO)
        assertEquals(10.0, log.n.last(), 1e-6)
        for (m in ModeloCrecimiento.entries) assertTrue(s.curvas.getValue(m).discrepanciaEdo < 1e-8, "$m: ${s.curvas.getValue(m).discrepanciaEdo}")
        assertTrue(r.comprobacion!!.superada)
        // tasa, duplicación e inflexión del logístico
        assertEquals(2.0 * 1 * (1 - 0.1), log.tasa[0], 1e-12)
        assertEquals(2.0 * (1 - 0.1), log.perCapita[0], 1e-12)
        assertEquals(ln(2.0) / (2 * 0.9), log.duplicacion!!, 1e-12)
        assertEquals(ln(9.0) / 2, log.inflexionT!!, 1e-12)
        assertEquals(5.0, log.inflexionN!!, 1e-12)
        // Gompertz: inflexión en K/e, t = ln(ln(K/N0))/r
        val g = s.curvas.getValue(ModeloCrecimiento.GOMPERTZ)
        assertEquals(10 / E, g.inflexionN!!, 1e-12)
        assertEquals(ln(ln(10.0)) / 2, g.inflexionT!!, 1e-12)
        // exponencial: duplicación ln2/r, sin inflexión
        val e = s.curvas.getValue(ModeloCrecimiento.EXPONENCIAL)
        assertEquals(ln(2.0) / 2, e.duplicacion!!, 1e-14)
        assertNull(e.inflexionT)
    }

    private fun datos(m: ModeloCrecimiento, p: ParametrosCrecimiento, t0: Double = 0.0, ruido: Double = 0.0, semilla: Long = 7): Pair<DoubleArray, DoubleArray> {
        val rng = Rng(semilla)
        val t = DoubleArray(25) { t0 + 0.25 * it }
        return t to DoubleArray(t.size) { Crecimiento.valor(m, p, t[it] - t0) * (1 + ruido * rng.siguienteNormal()) }
    }

    @Test
    fun `datos sinteticos sin ruido - cada modelo recupera sus parametros`() {
        val verdad = ParametrosCrecimiento(1.0, 2.0, 10.0, 0.5)
        for (m in ModeloCrecimiento.entries) {
            val p = if (m == ModeloCrecimiento.EXPONENCIAL) verdad.copy(r = 0.4) else verdad
            val (t, n) = datos(m, p)
            val c = exito(Crecimiento.ajustar(t, n, listOf(m)))
            val a = c.valor.ajustes.single()
            val q = assertNotNull(a.parametros, "$m: ${a.error}")
            assertEquals(p.n0, q.n0, 1e-6, "$m N0")
            assertEquals(p.r, q.r, 1e-6, "$m r")
            if (m != ModeloCrecimiento.EXPONENCIAL) assertEquals(p.k!!, q.k!!, 1e-5, "$m K")
            if (m == ModeloCrecimiento.RICHARDS) assertEquals(0.5, q.nu!!, 1e-5, "$m ν")
            assertTrue(a.rss!! < 1e-12, "$m RSS ${a.rss}")
        }
    }

    @Test
    fun `con ruido de semilla fija los intervalos son asimetricos y AIC elige el logistico`() {
        val verdad = ParametrosCrecimiento(1.0, 2.0, 10.0)
        val (t, n) = datos(ModeloCrecimiento.LOGISTICO, verdad, ruido = 0.03, semilla = 11)
        val r = exito(Crecimiento.ajustar(t, n, ModeloCrecimiento.entries))
        assertEquals(MetodoId.BIO_CRECIMIENTO_AJUSTE, r.metodo)
        val c = r.valor
        val log = c.ajustes.first { it.modelo == ModeloCrecimiento.LOGISTICO }
        val ic = assertNotNull(log.intervalos)
        // los intervalos de los parámetros positivos son asimétricos (escala logarítmica) y contienen la estimación
        val k = assertNotNull(assertNotNull(log.parametros).k)
        assertTrue(ic[2].first < k && k < ic[2].second)
        assertTrue(k - ic[2].first != ic[2].second - k)
        val exp = c.ajustes.first { it.modelo == ModeloCrecimiento.EXPONENCIAL }
        val rss = assertNotNull(log.rss)
        val aic = assertNotNull(log.aic)
        val aicc = assertNotNull(log.aicc)
        val bic = assertNotNull(log.bic)
        assertTrue(aicc < assertNotNull(exp.aicc), "AICc logístico $aicc exponencial ${exp.aicc}")
        assertTrue(aic < assertNotNull(exp.aic) && bic < assertNotNull(exp.bic))
        // los pesos de Akaike suman 1 y el mejor tiene ΔAICc = 0
        val validos = c.ajustes.filter { it.aicc != null }
        assertEquals(1.0, validos.sumOf { it.peso!! }, 1e-12)
        assertEquals(0.0, c.ajustes.first { it.modelo == c.mejor }.deltaAicc!!, 0.0)
        assertTrue(c.mejor != ModeloCrecimiento.EXPONENCIAL)
        // AIC = n·ln(RSS/n) + 2K con K = parámetros + 1 (la varianza)
        val nn = t.size.toDouble()
        assertEquals(nn * ln(rss / nn) + 2 * 4, aic, 1e-9)
        assertEquals(aic + 2.0 * 4 * 5 / (nn - 4 - 1), aicc, 1e-9)
        assertEquals(nn * ln(rss / nn) + 4 * ln(nn), bic, 1e-9)
        assertEquals(t.size, log.residuos!!.size)
    }

    @Test
    fun `cobertura de los intervalos al 95 por ciento en 100 replicas con ruido aditivo de semillas fijas`() {
        val verdad = doubleArrayOf(1.0, 2.0, 10.0)
        val dentro = IntArray(3)
        val replicas = 100
        val t = DoubleArray(25) { 0.25 * it }
        for (sem in 1..replicas) {
            val rng = Rng(1000L + sem)
            val n = DoubleArray(t.size) { Crecimiento.valor(ModeloCrecimiento.LOGISTICO, ParametrosCrecimiento(1.0, 2.0, 10.0), t[it]) + 0.15 * rng.siguienteNormal() }
            if (n.any { it <= 0 }) continue
            val a = exito(Crecimiento.ajustar(t, n, listOf(ModeloCrecimiento.LOGISTICO))).valor.ajustes.single()
            val ic = assertNotNull(a.intervalos)
            for (j in 0 until 3) if (verdad[j] in ic[j].first..ic[j].second) dentro[j]++
        }
        // ±3 desviaciones de una binomial(100; 0,95): 88 a 100
        for (j in 0 until 3) assertTrue(dentro[j] in 88..100, "parámetro $j: ${dentro[j]} de $replicas")
    }

    @Test
    fun `abscisas desplazadas, escala de N y de t`() {
        // los años 1990–1996: el modelo usa t − t₀
        val (t, n) = datos(ModeloCrecimiento.LOGISTICO, ParametrosCrecimiento(1.0, 2.0, 10.0), t0 = 1990.0)
        val a = exito(Crecimiento.ajustar(t, n, listOf(ModeloCrecimiento.LOGISTICO))).valor.ajustes.single()
        assertEquals(2.0, a.parametros!!.r, 1e-6)
        assertEquals(1990.0, a.t0, 0.0)
        CasosDeEscala.paraCadaEscala { s ->
            val (t1, n1) = datos(ModeloCrecimiento.GOMPERTZ, ParametrosCrecimiento(1.0 * s, 2.0, 10.0 * s))
            val g = exito(Crecimiento.ajustar(t1, n1, listOf(ModeloCrecimiento.GOMPERTZ))).valor.ajustes.single().parametros!!
            assertEquals(10.0 * s, g.k!!, 1e-5 * s)
            assertEquals(2.0, g.r, 1e-6)
            val tt = DoubleArray(t1.size) { t1[it] * s }
            val gt = exito(Crecimiento.ajustar(tt, n1.map { it / s }.toDoubleArray(), listOf(ModeloCrecimiento.GOMPERTZ))).valor.ajustes.single().parametros!!
            assertEquals(2.0 / s, gt.r, 1e-6 / s)
            val sim = exito(Crecimiento.simular(listOf(ModeloCrecimiento.LOGISTICO), ParametrosCrecimiento(1.0 * s, 2.0 / s, 10.0 * s), 10.0 * s, 101)).valor
            assertEquals(10.0 * s, sim.curvas.getValue(ModeloCrecimiento.LOGISTICO).n.last(), 1e-6 * s)
        }
    }

    @Test
    fun `un modelo que no se puede ajustar no tumba a los demas`() {
        // tres puntos: el de Richards (4 parámetros) no se ajusta, los demás sí
        val t = doubleArrayOf(0.0, 1.0, 2.0)
        val n = doubleArrayOf(1.0, 2.5, 5.0)
        val c = exito(Crecimiento.ajustar(t, n, ModeloCrecimiento.entries)).valor
        val r = c.ajustes.first { it.modelo == ModeloCrecimiento.RICHARDS }
        assertNull(r.parametros)
        assertTrue("puntos" in r.error!!)
        assertNotNull(c.ajustes.first { it.modelo == ModeloCrecimiento.EXPONENCIAL }.parametros)
    }

    @Test
    fun `errores tipados`() {
        val ok = ParametrosCrecimiento(1.0, 2.0, 10.0)
        assertIs<ErrorNumerico.ParametroInvalido>(error(Crecimiento.simular(listOf(ModeloCrecimiento.LOGISTICO), ok.copy(n0 = 0.0), 10.0, 101)))
        assertIs<ErrorNumerico.ParametroInvalido>(error(Crecimiento.simular(listOf(ModeloCrecimiento.LOGISTICO), ok.copy(k = null), 10.0, 101)))
        assertIs<ErrorNumerico.ParametroInvalido>(error(Crecimiento.simular(listOf(ModeloCrecimiento.LOGISTICO), ok.copy(k = -1.0), 10.0, 101)))
        assertIs<ErrorNumerico.ParametroInvalido>(error(Crecimiento.simular(listOf(ModeloCrecimiento.RICHARDS), ok.copy(nu = 0.0), 10.0, 101)))
        assertIs<ErrorNumerico.ParametroInvalido>(error(Crecimiento.simular(listOf(ModeloCrecimiento.LOGISTICO), ok, -1.0, 101)))
        assertIs<ErrorNumerico.ParametroInvalido>(error(Crecimiento.simular(emptyList(), ok, 10.0, 101)))
        assertTrue("positiv" in error(Crecimiento.ajustar(doubleArrayOf(0.0, 1.0, 2.0), doubleArrayOf(1.0, -2.0, 3.0), listOf(ModeloCrecimiento.LOGISTICO))).mensaje)
        assertTrue("crecientes" in error(Crecimiento.ajustar(doubleArrayOf(0.0, 2.0, 1.0), doubleArrayOf(1.0, 2.0, 3.0), listOf(ModeloCrecimiento.LOGISTICO))).mensaje)
        assertIs<ErrorNumerico.ParametroInvalido>(error(Crecimiento.ajustar(doubleArrayOf(0.0), doubleArrayOf(1.0), listOf(ModeloCrecimiento.EXPONENCIAL))))
        // un exponencial en declive (r < 0) sí es válido
        val dec = exito(Crecimiento.ajustar(DoubleArray(6) { it.toDouble() }, DoubleArray(6) { 100 * exp(-0.3 * it) }, listOf(ModeloCrecimiento.EXPONENCIAL))).valor.ajustes.single()
        assertEquals(-0.3, dec.parametros!!.r, 1e-8)
        assertTrue(abs(dec.duplicacion!!) > 0) // con r < 0 es el tiempo de semidesintegración (negativo)
    }
}

class GraficosBioTest {
    @Test
    fun `las escenas del crecimiento`() {
        val s = (Crecimiento.simular(ModeloCrecimiento.entries, ParametrosCrecimiento(1.0, 2.0, 10.0, 0.5), 5.0, 51) as Resultado.Exito).valor
        assertEquals(4, es.rafael.calcnumerica.core.plot.GraficosBio.curvas(s).primitivas.size)
        assertEquals(5, es.rafael.calcnumerica.core.plot.GraficosBio.tasas(s).primitivas.size)
        val t = DoubleArray(10) { it * 0.5 }
        val n = DoubleArray(10) { Crecimiento.valor(ModeloCrecimiento.LOGISTICO, ParametrosCrecimiento(1.0, 2.0, 10.0), t[it]) }
        val c = (Crecimiento.ajustar(t, n, listOf(ModeloCrecimiento.EXPONENCIAL, ModeloCrecimiento.LOGISTICO)) as Resultado.Exito).valor
        assertEquals(3, es.rafael.calcnumerica.core.plot.GraficosBio.ajuste(c).primitivas.size)
        assertEquals(2, es.rafael.calcnumerica.core.plot.GraficosBio.residuos(c, ModeloCrecimiento.LOGISTICO)!!.primitivas.size)
        assertNull(es.rafael.calcnumerica.core.plot.GraficosBio.residuos(c, ModeloCrecimiento.GOMPERTZ))
    }
}
