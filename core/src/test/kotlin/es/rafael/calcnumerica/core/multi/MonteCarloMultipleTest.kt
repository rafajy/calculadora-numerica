package es.rafael.calcnumerica.core.multi

import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.deriv.FuncionMultivariable
import es.rafael.calcnumerica.core.quad.Muestreo
import es.rafael.calcnumerica.core.quad.OpcionesMonteCarlo
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** Fase 19F: Monte Carlo y Halton en integrales dobles y triples, con límites variables y cambio de coordenadas. */
class MonteCarloMultipleTest {
    private fun c(v: Double) = FuncionMultivariable { v }
    private fun g(h: (DoubleArray) -> Double) = FuncionMultivariable { h(it) }
    private fun mc(f: FuncionMultivariable, limites: List<Limite>, coord: Coordenadas = Coordenadas.CARTESIANAS, op: OpcionesMonteCarlo = OpcionesMonteCarlo()) =
        MonteCarloMultiple.integrar(f, limites, coord, op, ContextoLimitado(Limites.Predeterminados))

    private fun exito(r: Resultado<ResultadoMultiple>) = assertIs<Resultado.Exito<ResultadoMultiple>>(r, "falló: $r")

    /** Con una semilla fija, el intervalo del 95 % falla 1 de cada 20 veces: aquí se pide 1,5 veces (99,7 %); la cobertura se mide aparte. */
    private fun dentro(r: Resultado.Exito<ResultadoMultiple>, exacto: Double, veces: Double = 1.5) =
        assertTrue(abs(r.valor.valor - exacto) <= veces * r.errorEstimado!!.absoluto!!, "${r.valor.valor} ± ${r.errorEstimado} frente a $exacto")

    @Test
    fun `las referencias del plan dentro del intervalo, con limites variables y coordenadas`() {
        // xy en [0,1]² = 1/4
        val xy = exito(mc(g { it[0] * it[1] }, listOf(Limite(c(0.0), c(1.0)), Limite(c(0.0), c(1.0)))))
        dentro(xy, 0.25)
        assertEquals(MetodoId.MULTI_MONTE_CARLO, xy.metodo)
        // la pirámide ∫₀¹∫₀ˣ∫₀ʸ 1 = 1/6 (límites variables)
        val pir = exito(mc(c(1.0), listOf(Limite(c(0.0), c(1.0)), Limite(c(0.0), g { it[0] }), Limite(c(0.0), g { it[1] }))))
        dentro(pir, 1.0 / 6)
        // el disco en polares = π y la bola en esféricas = 4π/3 (el jacobiano r y ρ² sin φ)
        val disco = exito(mc(c(1.0), listOf(Limite(c(0.0), c(2 * PI)), Limite(c(0.0), c(1.0))), Coordenadas.POLARES))
        dentro(disco, PI)
        val bola = exito(mc(c(1.0), listOf(Limite(c(0.0), c(2 * PI)), Limite(c(0.0), c(PI)), Limite(c(0.0), c(1.0))), Coordenadas.ESFERICAS))
        dentro(bola, 4 * PI / 3)
        assertTrue(bola.comprobacion!!.superada)
        // con Halton, mucho más cerca
        val bh = exito(mc(c(1.0), listOf(Limite(c(0.0), c(2 * PI)), Limite(c(0.0), c(PI)), Limite(c(0.0), c(1.0))), Coordenadas.ESFERICAS, OpcionesMonteCarlo(muestreo = Muestreo.HALTON)))
        assertTrue(abs(bh.valor.valor - 4 * PI / 3) < 1e-3, "${bh.valor.valor}")
    }

    @Test
    fun `cobertura del 95 por ciento en 200 repeticiones de una doble`() {
        val exacto = (exp(1.0) - 1) * (exp(1.0) - 1)
        var n = 0
        for (s in 1..200L) {
            val r = exito(mc(g { exp(it[0] + it[1]) }, listOf(Limite(c(0.0), c(1.0)), Limite(c(0.0), c(1.0))), op = OpcionesMonteCarlo(muestras = 1000, semilla = s, comprobar = false)))
            if (abs(r.valor.valor - exacto) <= r.errorEstimado!!.absoluto!!) n++
        }
        assertTrue(n in 180..199, "dentro: $n")
    }

    @Test
    fun `Halton converge mas deprisa tambien en tres dimensiones`() {
        val limites = listOf(Limite(c(0.0), c(1.0)), Limite(c(0.0), c(1.0)), Limite(c(0.0), c(1.0)))
        val f = g { exp(it[0] + it[1] + it[2]) }
        val exacto = (exp(1.0) - 1).let { it * it * it }
        val n = 1 shl 17
        val r = exito(mc(f, limites, op = OpcionesMonteCarlo(muestras = n, semilla = 4, comprobar = false)))
        val h = exito(mc(f, limites, op = OpcionesMonteCarlo(muestras = n, muestreo = Muestreo.HALTON, comprobar = false)))
        assertTrue(abs(h.valor.valor - exacto) < r.errorEstimado!!.absoluto!! / 10, "Halton ${h.valor.valor}, aleatorio ±${r.errorEstimado}")
        assertTrue(abs(h.valor.valor - exacto) <= h.errorEstimado!!.absoluto!!)
    }

    @Test
    fun `escala y errores tipados`() {
        val base = exito(mc(g { it[0] * it[1] }, listOf(Limite(c(0.0), c(1.0)), Limite(c(0.0), c(1.0))), op = OpcionesMonteCarlo(muestras = 10_000)))
        for (s in doubleArrayOf(1e-8, 1e8)) {
            val r = exito(mc(g { s * it[0] * it[1] }, listOf(Limite(c(0.0), c(1.0)), Limite(c(0.0), c(1.0))), op = OpcionesMonteCarlo(muestras = 10_000)))
            assertEquals(base.valor.valor * s, r.valor.valor, 1e-14 * s)
        }
        // un límite no definido o un integrando no definido
        val nd = assertIs<Resultado.Fallo>(mc(c(1.0), listOf(Limite(c(0.0), c(1.0)), Limite(c(0.0), g { sqrt(it[0] - 2) }))))
        assertIs<ErrorNumerico.FuncionNoDefinida>(nd.error)
        val dim = assertIs<Resultado.Fallo>(mc(c(1.0), listOf(Limite(c(0.0), c(1.0)))))
        assertIs<ErrorNumerico.ParametroInvalido>(dim.error)
        val coord = assertIs<Resultado.Fallo>(mc(c(1.0), listOf(Limite(c(0.0), c(1.0)), Limite(c(0.0), c(1.0))), Coordenadas.ESFERICAS))
        assertIs<ErrorNumerico.ParametroInvalido>(coord.error)
        assertIs<ErrorNumerico.ParametroInvalido>(assertIs<Resultado.Fallo>(mc(c(1.0), listOf(Limite(c(0.0), c(1.0)), Limite(c(0.0), c(1.0))), op = OpcionesMonteCarlo(muestras = 5))).error)
        // el disco en cartesianas: límites variables con derivada infinita en los extremos (Gauss-Legendre converge despacio; Monte Carlo no lo nota)
        val discoMc = exito(mc(c(1.0), listOf(Limite(c(-1.0), c(1.0)), Limite(g { -sqrt(1 - it[0] * it[0]) }, g { sqrt(1 - it[0] * it[0]) }))))
        dentro(discoMc, PI)
    }
}
