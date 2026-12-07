package es.rafael.calcnumerica.core.quad

import es.rafael.calcnumerica.core.plataforma.toDouble
import java.lang.Math
import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.expr.Analizado
import es.rafael.calcnumerica.core.expr.CompiladorReal
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.core.roots.FuncionEscalar
import es.rafael.calcnumerica.core.testutil.ReferenciasCuadraturas28
import es.rafael.calcnumerica.core.testutil.assertCercano
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * Fase 28B: cuadraturas gaussianas con peso por Golub–Welsch. Nodos y pesos frente a mpmath (ceros de Lₙ^(α) y Hₙ a 40 dígitos y pesos por su
 * fórmula cerrada, A&S 25.4.45–46); exactitud en polinomios de grado 2n − 1; integrales de referencia; Chebyshev con nodos y pesos analíticos.
 */
class GaussPesoTest {
    private val ctx get() = ContextoLimitado(Limites.Predeterminados)

    private fun f(texto: String): FuncionEscalar {
        val c = (CompiladorReal.compilar(texto, listOf("x"), Contexto()) as Analizado.Ok).valor
        return FuncionEscalar { x -> c.evaluar(doubleArrayOf(x)) }
    }

    private fun contrastar(nombre: String, r: ReglaGaussiana, xs: DoubleArray, ws: DoubleArray) {
        assertEquals(xs.size, r.nodos.size)
        val xmax = xs.maxOf { abs(it) }
        val wmax = ws.max()
        for (i in xs.indices) {
            assertCercano(xs[i], r.nodos[i], tolRel = 1e-14, tolAbs = 1e-15 * xmax, mensaje = "$nombre: nodo $i")
            // pesos: relativo 1e-13 (Christoffel), o absoluto frente al mayor para los diminutos
            assertCercano(ws[i], r.pesos[i], tolRel = 1e-13, tolAbs = 1e-15 * wmax, mensaje = "$nombre: peso $i")
        }
    }

    @Test
    fun `nodos y pesos frente a mpmath`() {
        val q = ReferenciasCuadraturas28
        contrastar("Laguerre 5", assertNotNull(GaussPeso.regla(PesoGauss.LAGUERRE, 5)), q.LAGUERRE_5_X, q.LAGUERRE_5_W)
        contrastar("Laguerre 20", assertNotNull(GaussPeso.regla(PesoGauss.LAGUERRE, 20)), q.LAGUERRE_20_X, q.LAGUERRE_20_W)
        contrastar("Laguerre 10, α = ½", assertNotNull(GaussPeso.regla(PesoGauss.LAGUERRE, 10, 0.5)), q.LAGUERRE_10_MEDIO_X, q.LAGUERRE_10_MEDIO_W)
        contrastar("Hermite 6", assertNotNull(GaussPeso.regla(PesoGauss.HERMITE, 6)), q.HERMITE_6_X, q.HERMITE_6_W)
        contrastar("Hermite 15", assertNotNull(GaussPeso.regla(PesoGauss.HERMITE, 15)), q.HERMITE_15_X, q.HERMITE_15_W)
        // Chebyshev (Jacobi con α = β = −½): xᵢ = cos((2i − 1)π/(2n)), wᵢ = π/n
        val n = 9
        val ch = assertNotNull(GaussPeso.regla(PesoGauss.JACOBI, n, -0.5, -0.5))
        for (i in 1..n) {
            assertCercano(cos((2 * (n - i) + 1) * PI / (2 * n)), ch.nodos[i - 1], tolRel = 1e-14, tolAbs = 1e-15, mensaje = "Chebyshev: nodo $i")
            assertCercano(PI / n, ch.pesos[i - 1], tolRel = 1e-14, mensaje = "Chebyshev: peso $i")
        }
        // Legendre (α = β = 0): los pesos suman 2
        assertCercano(2.0, assertNotNull(GaussPeso.regla(PesoGauss.JACOBI, 30, 0.0, 0.0)).pesos.sum(), tolRel = 1e-14)
    }

    @Test
    fun `exacta en polinomios de grado 2n menos 1`() {
        // momentos: ∫₀^∞ xᵏ e^(−x) = k!, ∫ℝ x^(2k) e^(−x²) = Γ(k + ½), ∫₋₁¹ xᵏ = 2/(k + 1) (k par)
        for (n in listOf(3, 8, 15)) {
            val lag = GaussPeso.regla(PesoGauss.LAGUERRE, n)!!
            val her = GaussPeso.regla(PesoGauss.HERMITE, n)!!
            val leg = GaussPeso.regla(PesoGauss.JACOBI, n, 0.0, 0.0)!!
            var fact = 1.0
            for (k in 0..2 * n - 1) {
                if (k > 0) fact *= k
                val ml = lag.nodos.indices.sumOf { lag.pesos[it] * Math.pow(lag.nodos[it], k.toDouble()) }
                assertCercano(fact, ml, tolRel = 1e-12, mensaje = "Laguerre $n, x^$k")
                val mh = her.nodos.indices.sumOf { her.pesos[it] * Math.pow(her.nodos[it], k.toDouble()) }
                val eh = if (k % 2 == 1) 0.0 else es.rafael.calcnumerica.core.special.Gamma.gamma(k / 2 + 0.5)
                assertCercano(eh, mh, tolRel = 1e-13, tolAbs = 1e-14 * max(1.0, es.rafael.calcnumerica.core.special.Gamma.gamma(k / 2 + 1.0)), mensaje = "Hermite $n, x^$k")
                val mj = leg.nodos.indices.sumOf { leg.pesos[it] * Math.pow(leg.nodos[it], k.toDouble()) }
                assertCercano(if (k % 2 == 1) 0.0 else 2.0 / (k + 1), mj, tolRel = 1e-13, tolAbs = 1e-15, mensaje = "Legendre $n, x^$k")
            }
        }
    }

    @Test
    fun `integrales de referencia con su error y su comprobacion`() {
        for (caso in ReferenciasCuadraturas28.INTEGRALES) {
            val peso = PesoGauss.valueOf(caso[0] as String)
            val alfa = caso[1] as Double
            val beta = caso[2] as Double
            val n = caso[3] as Int
            val texto = caso[4] as String
            val esperado = caso[5] as Double
            val r = assertIs<Resultado.Exito<IntegralConPeso>>(GaussPeso.integrar(f(texto), peso, n, alfa, beta, ctx), "$peso $texto")
            assertEquals(MetodoId.INTEG_GAUSS_PESO, r.metodo)
            val err = abs(r.valor.valor - esperado)
            val estimado = r.errorEstimado!!.absoluto!!
            // el error estimado cubre el real (salvo el redondeo de la referencia); y si la regla converge (f suave), el error es de redondeo.
            // 1/(1 + x) con Laguerre y 1/(1 + x²) con Hermite convergen despacio (polos junto al dominio): quedan en 1e-10 y 1e-6, y la estimación lo dice
            assertTrue(err <= estimado + 4e-16 * abs(esperado), "$texto: error real $err, estimado $estimado")
            if (estimado <= 1e-13 * max(1.0, abs(esperado))) assertTrue(err <= 1e-13 * max(1.0, abs(esperado)), "$peso(α = $alfa, β = $beta) n = $n, $texto: ${r.valor.valor} frente a $esperado")
            else assertTrue(texto in setOf("1/(1+x)", "1/(1+x^2)"), "$texto: estimación $estimado") // los dos con polos junto al dominio
            assertTrue(r.comprobacion?.superada == true, "$peso(α = $alfa) $texto: ${r.comprobacion} ${r.avisos}")
            assertEquals(n, r.traza!!.filas.size)
        }
    }

    @Test
    fun `escala y errores tipados`() {
        // escala: f por 1e-8 y por 1e8, mismo error relativo
        for (k in listOf(1e-8, 1e8)) {
            val r = GaussPeso.integrar({ x -> k * cos(x) }, PesoGauss.HERMITE, 20, 0.0, 0.0, ctx) as Resultado.Exito
            assertCercano(k * Math.sqrt(PI) * Math.exp(-0.25), r.valor.valor, tolRel = 1e-14)
            assertTrue(r.comprobacion!!.superada)
        }
        assertIs<ErrorNumerico.ParametroInvalido>((GaussPeso.integrar({ 1.0 }, PesoGauss.JACOBI, 5, -1.0, 0.0, ctx) as Resultado.Fallo).error)
        assertIs<ErrorNumerico.ParametroInvalido>((GaussPeso.integrar({ 1.0 }, PesoGauss.LAGUERRE, 0, 0.0, 0.0, ctx) as Resultado.Fallo).error)
        assertIs<ErrorNumerico.FuncionNoDefinida>((GaussPeso.integrar({ x -> 1 / (x - 1) }, PesoGauss.LAGUERRE, 1, 0.0, 0.0, ctx) as Resultado.Fallo).error) // x₁ = 1
        // un f que no es polinómico en la zona del peso: aviso y comprobación que lo detecta
        val malo = GaussPeso.integrar({ x -> if (x > 3) 1.0 else 0.0 }, PesoGauss.HERMITE, 4, 0.0, 0.0, ctx) as Resultado.Exito
        assertTrue(malo.avisos.isNotEmpty())
    }
}
