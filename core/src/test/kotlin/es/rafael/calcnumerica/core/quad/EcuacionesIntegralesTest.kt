package es.rafael.calcnumerica.core.quad

import es.rafael.calcnumerica.core.plataforma.toDouble
import java.lang.Math
import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.expr.Contexto
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * Fase 27D (PM16): ecuaciones integrales de 2.ª especie. Referencias analíticas: u = x + ∫₀¹ x·t·u dt → 3x/2; u = 1 + ∫₀ˣ u dt → eˣ;
 * núcleo de Green de −u″ (valores característicos (kπ)²); convergencia exponencial de Nyström con núcleos suaves.
 */
class EcuacionesIntegralesTest {
    private val ctx get() = ContextoLimitado(Limites.Predeterminados)

    @Test
    fun `nodos de Gauss-Legendre`() {
        for (n in listOf(1, 2, 5, 20, 64)) {
            val (x, w) = EcuacionesIntegrales.gaussLegendre(n, 0.0, 1.0)
            assertEquals(1.0, w.sum(), 1e-14)
            // exacta hasta grado 2n − 1
            val k = 2 * n - 1
            assertEquals(1.0 / (k + 1), x.indices.sumOf { w[it] * Math.pow(x[it], k.toDouble()) }, 1e-14)
        }
        val (x2, _) = EcuacionesIntegrales.gaussLegendre(2, -1.0, 1.0)
        assertEquals(1 / Math.sqrt(3.0), x2[1], 1e-15)
    }

    @Test
    fun `fredholm del fichero`() {
        val r = assertIs<Resultado.Exito<SolucionIntegral>>(EcuacionesIntegrales.fredholm("x", "x*t", 1.0, 0.0, 1.0, Contexto(), ctx))
        assertEquals(MetodoId.INTEGRAL_FREDHOLM, r.metodo)
        assertTrue(r.comprobacion!!.superada)
        for (x in listOf(0.0, 0.3, 0.77, 1.0)) assertEquals(1.5 * x, r.valor.evaluar(x), 1e-14)
        assertTrue(r.errorEstimado!!.absoluto!! < 1e-12)
    }

    @Test
    fun `fredholm con nucleo suave converge exponencialmente`() {
        // u(x) = eˣ − (e^(x+1) − 1)/(x + 1) + ∫₀¹ e^(x·t) u(t) dt tiene solución u = eˣ
        val f = "exp(x) - (exp(x + 1) - 1)/(x + 1)"
        val errores = listOf(2, 4, 8).map { n ->
            val r = EcuacionesIntegrales.nystrom(f, "exp(x*t)", 1.0, 0.0, 1.0, n, Contexto(), ctx)
            (0..20).maxOf { abs(r.evaluar(it / 20.0) - exp(it / 20.0)) }
        }
        assertTrue(errores[1] < errores[0] * 1e-3 && errores[2] < 1e-12, "$errores")
        val r = assertIs<Resultado.Exito<SolucionIntegral>>(EcuacionesIntegrales.fredholm(f, "exp(x*t)", 1.0, 0.0, 1.0, Contexto(), ctx))
        for (x in listOf(0.0, 0.5, 1.0)) assertEquals(exp(x), r.valor.evaluar(x), 1e-13)
    }

    @Test
    fun `volterra del fichero`() {
        val r = assertIs<Resultado.Exito<SolucionIntegral>>(EcuacionesIntegrales.volterra("1", "1", 1.0, 0.0, 1.0, Contexto(), ctx))
        assertEquals(MetodoId.INTEGRAL_VOLTERRA, r.metodo)
        assertTrue(r.comprobacion!!.superada)
        for (x in listOf(0.0, 0.25, 0.5, 1.0)) assertEquals(exp(x), r.valor.evaluar(x), 1e-8)
        // error estimado honrado: el real no supera 3 veces el estimado
        val real = (0..10).maxOf { abs(r.valor.evaluar(it / 10.0) - exp(it / 10.0)) }
        assertTrue(real <= 3 * r.errorEstimado!!.absoluto!! + 1e-14, "$real ${r.errorEstimado}")
        // u = sin x − ∫₀ˣ (x − t) u dt … con núcleo x − t y λ = −1: u = sin(x)/… (u″ + u = −sin x): u = (sin x + x cos x)/2
        val v = assertIs<Resultado.Exito<SolucionIntegral>>(EcuacionesIntegrales.volterra("sin(x)", "x - t", -1.0, 0.0, 2.0, Contexto(), ctx))
        for (x in listOf(0.5, 1.0, 2.0)) assertEquals((sin(x) + x * kotlin.math.cos(x)) / 2, v.valor.evaluar(x), 1e-7)
    }

    @Test
    fun `valores caracteristicos del nucleo`() {
        // núcleo de Green de −u″ en [0, 1]: K = min(x,t)·(1 − max(x,t)), λₖ = (kπ)²
        val r = assertIs<Resultado.Exito<ValoresNucleo>>(EcuacionesIntegrales.valoresCaracteristicos("min(x,t)*(1 - max(x,t))", 0.0, 1.0, 5, Contexto(), ctx))
        assertEquals(MetodoId.INTEGRAL_VALORES_NUCLEO, r.metodo)
        for (k in 1..3) assertEquals((k * PI) * (k * PI), r.valor.caracteristicos[k - 1], 1e-3 * (k * PI) * (k * PI))
        // convergencia algebraica (arista en x = t): el error estimado por Richardson cubre el real
        assertTrue(r.comprobacion!!.superada, "${r.comprobacion}")
        val real = (1..5).maxOf { k -> abs(r.valor.caracteristicos[k - 1] - (k * PI) * (k * PI)) / ((k * PI) * (k * PI)) }
        assertTrue(real <= 3 * r.errorEstimado!!.relativo!!, "$real ${r.errorEstimado}")
        // núcleo degenerado x·t: un único valor característico, 3
        val d = assertIs<Resultado.Exito<ValoresNucleo>>(EcuacionesIntegrales.valoresCaracteristicos("x*t", 0.0, 1.0, 3, Contexto(), ctx))
        assertEquals(3.0, d.valor.caracteristicos[0], 1e-12)
        assertEquals(1, d.valor.caracteristicos.size)
    }

    @Test
    fun `escala y errores`() {
        // u = s·x + ∫₀¹ x t u dt → 1,5·s·x
        for (s in listOf(1e-8, 1e8)) {
            val r = assertIs<Resultado.Exito<SolucionIntegral>>(EcuacionesIntegrales.fredholm("$s*x", "x*t", 1.0, 0.0, 1.0, Contexto(), ctx))
            assertEquals(1.5 * s * 0.4, r.valor.evaluar(0.4), 1e-13 * s)
        }
        // λ = 3 es valor característico de x·t: sin solución única
        val f = assertIs<Resultado.Fallo>(EcuacionesIntegrales.fredholm("x", "x*t", 3.0, 0.0, 1.0, Contexto(), ctx))
        assertIs<ErrorNumerico.SinUnicidad>(f.error)
        assertIs<ErrorNumerico.ParametroInvalido>(assertIs<Resultado.Fallo>(EcuacionesIntegrales.fredholm("x", "x*t", 1.0, 1.0, 0.0, Contexto(), ctx)).error)
        assertIs<Resultado.Fallo>(EcuacionesIntegrales.fredholm("x", "1/(x - t)", 1.0, 0.0, 1.0, Contexto(), ctx))
        // la función guardable
        val r = (EcuacionesIntegrales.volterra("1", "1", 1.0, 0.0, 1.0, Contexto(), ctx) as Resultado.Exito).valor
        val ft = r.salidas().first { it.valor is Valor.FuncionTabulada }.valor as Valor.FuncionTabulada
        assertTrue(ft.numPuntos >= 101)
    }
}
