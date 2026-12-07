package es.rafael.calcnumerica.core.quad

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.OrigenError
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Trabajo
import es.rafael.calcnumerica.core.common.ejecutarProtegido
import es.rafael.calcnumerica.core.roots.FuncionEscalar
import kotlin.math.E
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

private fun ctx() = ContextoLimitado(Limites.Predeterminados)
private fun f(c: (Double) -> Double) = FuncionEscalar { c(it) }

/** Fase 19F: integración 1D por Monte Carlo (pseudoaleatoria con semilla, o cuasialeatoria de Halton). */
class MonteCarloTest {
    private fun mc(g: FuncionEscalar, a: Double, b: Double, op: OpcionesMonteCarlo = OpcionesMonteCarlo()) = MonteCarlo.integrar(g, a, b, op, ctx())

    private fun exito(r: Resultado<Integral>): Resultado.Exito<Integral> = assertIs<Resultado.Exito<Integral>>(r, "falló: $r")

    /** Pendiente por mínimos cuadrados de log y frente a log x. */
    private fun pendiente(x: List<Double>, y: List<Double>): Double {
        val lx = x.map { ln(it) }
        val ly = y.map { ln(it) }
        val mx = lx.average()
        val my = ly.average()
        return lx.indices.sumOf { (lx[it] - mx) * (ly[it] - my) } / lx.indices.sumOf { (lx[it] - mx) * (lx[it] - mx) }
    }

    @Test
    fun `seno en 0 pi vale 2 dentro del intervalo del 95 por ciento, con los datos del resultado`() {
        val r = exito(mc(f { sin(it) }, 0.0, PI))
        val e = r.errorEstimado!!
        assertEquals(OrigenError.INTERVALO_CONFIANZA, e.origen)
        assertTrue(abs(r.valor.valor - 2) <= e.absoluto!!, "${r.valor.valor} ± ${e.absoluto}")
        // 1,96·σ/√N con σ ≈ 0,97 (la desviación de π·sin(πU)) y N = 10⁵
        assertEquals(1.96 * sqrt(PI * PI / 2 - 4) / sqrt(1e5), e.absoluto, 2e-4)
        assertEquals(MetodoId.INTEG_MONTE_CARLO, r.metodo)
        assertEquals(200_000L, r.evaluaciones, "N muestras más N de la comprobación con la otra muestra")
        assertTrue(r.comprobacion!!.superada, r.comprobacion.toString())
        assertTrue(r.avisos.any { "95 %" in it.mensaje }, r.avisos.toString())
        // Halton: el error estimado es la diferencia entre N y N/2 puntos
        val h = exito(mc(f { sin(it) }, 0.0, PI, OpcionesMonteCarlo(muestreo = Muestreo.HALTON)))
        assertEquals(OrigenError.DIFERENCIA_ENTRE_MUESTRAS, h.errorEstimado!!.origen)
        assertTrue(abs(h.valor.valor - 2) < 1e-4, "${h.valor.valor}")
        assertTrue(abs(h.valor.valor - 2) <= 3 * h.errorEstimado.absoluto!!)
        assertTrue(h.comprobacion!!.superada)
    }

    @Test
    fun `el valor exacto cae dentro del intervalo en cerca del 95 por ciento de 200 repeticiones`() {
        val exacto = E - 1
        var dentro = 0
        for (s in 1..200L) {
            val r = exito(mc(f { exp(it) }, 0.0, 1.0, OpcionesMonteCarlo(muestras = 2000, semilla = s, comprobar = false)))
            if (abs(r.valor.valor - exacto) <= r.errorEstimado!!.absoluto!!) dentro++
        }
        // binomial(200; 0,95): 190 ± 3; fuera de [180, 199] el intervalo estaría mal calculado
        assertTrue(dentro in 180..199, "dentro: $dentro de 200")
    }

    @Test
    fun `el error de Monte Carlo baja como N a la menos un medio y el de Halton mas deprisa`() {
        val exacto = E - 1
        val n = 1 shl 18
        val r = exito(mc(f { exp(it) }, 0.0, 1.0, OpcionesMonteCarlo(muestras = n, semilla = 9, comprobar = false)))
        val t = r.traza!!
        assertEquals(listOf("muestras", "integral", "error estimado"), t.columnas)
        val filas = t.filas.filter { it[0] >= 1000 }
        assertTrue(filas.size >= 8)
        assertEquals(n.toDouble(), t.filas.last()[0])
        val pAleatorio = pendiente(filas.map { it[0] }, filas.map { it[2] })
        assertEquals(-0.5, pAleatorio, 0.06)
        val h = exito(mc(f { exp(it) }, 0.0, 1.0, OpcionesMonteCarlo(muestras = n, muestreo = Muestreo.HALTON, comprobar = false)))
        val fh = h.traza!!.filas.filter { it[0] >= 1000 }
        val pHalton = pendiente(fh.map { it[0] }, fh.map { abs(it[1] - exacto) })
        assertTrue(pHalton < -0.85, "pendiente de Halton $pHalton")
        // con el mismo N, Halton es mucho más preciso
        assertTrue(abs(h.valor.valor - exacto) < abs(r.errorEstimado!!.absoluto!!) / 50)
        // y su error estimado (la diferencia con N/2) no se queda corto
        assertTrue(abs(h.valor.valor - exacto) <= h.errorEstimado!!.absoluto!!, "${abs(h.valor.valor - exacto)} > ${h.errorEstimado}")
    }

    @Test
    fun `la misma semilla da exactamente lo mismo y otra semilla otra cosa`() {
        val op = OpcionesMonteCarlo(muestras = 5000, semilla = 77)
        val a = exito(mc(f { it * it }, 0.0, 3.0, op))
        val b = exito(mc(f { it * it }, 0.0, 3.0, op))
        assertEquals(a.valor.valor.toRawBits(), b.valor.valor.toRawBits())
        assertEquals(a.errorEstimado, b.errorEstimado)
        val c = exito(mc(f { it * it }, 0.0, 3.0, op.copy(semilla = 78)))
        assertNotEquals(a.valor.valor, c.valor.valor)
        // Halton no depende de la semilla
        val h1 = exito(mc(f { it * it }, 0.0, 3.0, op.copy(muestreo = Muestreo.HALTON)))
        val h2 = exito(mc(f { it * it }, 0.0, 3.0, op.copy(muestreo = Muestreo.HALTON, semilla = 5)))
        assertEquals(h1.valor.valor, h2.valor.valor)
    }

    @Test
    fun `escala 1e-8 y 1e8 en f y en x, y limites al reves`() {
        val op = OpcionesMonteCarlo(muestras = 20_000, semilla = 3)
        val base = exito(mc(f { exp(-it * it) }, 0.0, 2.0, op))
        for (s in doubleArrayOf(1e-8, 1e8)) {
            val r = exito(mc(f { s * exp(-it * it) }, 0.0, 2.0, op))
            assertEquals(base.valor.valor * s, r.valor.valor, 1e-14 * s)
            assertEquals(base.errorEstimado!!.relativo!!, r.errorEstimado!!.relativo!!, 1e-12)
            // en x: ∫₀^{2s} e^{−(x/s)²} dx = s·∫₀² e^{−u²} du
            val x = exito(mc(f { exp(-(it / s) * (it / s)) }, 0.0, 2 * s, op))
            assertEquals(base.valor.valor * s, x.valor.valor, 1e-13 * s)
        }
        val alReves = exito(mc(f { exp(-it * it) }, 2.0, 0.0, op))
        assertEquals(-base.valor.valor, alReves.valor.valor)
    }

    @Test
    fun `errores tipados - muestras, extremos infinitos, funcion no definida y limite de evaluaciones`() {
        val p = assertIs<Resultado.Fallo>(mc(f { it }, 0.0, 1.0, OpcionesMonteCarlo(muestras = 10)))
        assertIs<ErrorNumerico.ParametroInvalido>(p.error)
        assertIs<ErrorNumerico.ParametroInvalido>(assertIs<Resultado.Fallo>(mc(f { it }, 0.0, 1.0, OpcionesMonteCarlo(muestras = 6_000_000))).error)
        val inf = assertIs<Resultado.Fallo>(mc(f { exp(-it) }, 0.0, Double.POSITIVE_INFINITY))
        assertTrue("finitos" in inf.error.mensaje, inf.error.mensaje)
        val nd = assertIs<Resultado.Fallo>(mc(f { sqrt(it) }, -1.0, 1.0))
        assertIs<ErrorNumerico.FuncionNoDefinida>(nd.error)
        val limitado = ContextoLimitado(Limites(maxEvaluaciones = 5000, maxTiempoMs = 30_000, maxCeldas = 5_000_000))
        val r = ejecutarProtegido(Trabajo { c -> MonteCarlo.integrar(f { it }, 0.0, 1.0, OpcionesMonteCarlo(), c) }, limitado)
        assertIs<ErrorNumerico.LimiteEvaluaciones>(assertIs<Resultado.Fallo>(r).error)
    }

    @Test
    fun `una funcion constante tiene error cero y un integrando con singularidad integrable converge con Halton`() {
        val c = exito(mc(f { 3.0 }, 1.0, 2.0, OpcionesMonteCarlo(muestras = 1000)))
        assertEquals(3.0, c.valor.valor, 1e-15)
        assertEquals(0.0, c.errorEstimado!!.absoluto!!, 1e-15)
        // 1/√x en [0, 1] = 2: nunca se evalúa en 0 (los puntos están en el intervalo abierto)
        val s = exito(mc(f { 1 / sqrt(it) }, 0.0, 1.0, OpcionesMonteCarlo(muestras = 1 shl 16, muestreo = Muestreo.HALTON)))
        assertEquals(2.0, s.valor.valor, 0.02)
    }
}
