package es.rafael.calcnumerica.core.quad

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
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** Fase 28C: ∫ₐ^∞ f·sin(ωx) y f·cos(ωx) por medias ondas y ε de Wynn, frente a mpmath (quadosc) y a los valores exactos. */
class OscilatoriaInfinitaTest {
    private val ctx get() = ContextoLimitado(Limites.Predeterminados)

    private fun f(texto: String): FuncionEscalar {
        val c = (CompiladorReal.compilar(texto, listOf("x"), Contexto()) as Analizado.Ok).valor
        return FuncionEscalar { x -> c.evaluar(doubleArrayOf(x)) }
    }

    @Test
    fun `referencias de mpmath`() {
        for (caso in ReferenciasCuadraturas28.OSCILATORIAS) {
            val a = caso[0] as Double
            val w = caso[1] as Double
            val seno = caso[2] as Boolean
            val texto = caso[3] as String
            val esperado = caso[4] as Double
            val r = OscilatoriaInfinita.integrar(f(texto), a, w, seno, ParametrosIntegral(0.0, 1e-10), ctx)
            val e = assertIs<Resultado.Exito<Integral>>(r, "a = $a, ω = $w, $texto: $r")
            assertEquals(MetodoId.INTEG_OSCILATORIA_INFINITA, e.metodo)
            val err = abs(e.valor.valor - esperado)
            assertTrue(err <= 1e-9 * max(1.0, abs(esperado)), "a = $a, ω = $w, ${if (seno) "sin" else "cos"}, $texto: ${e.valor.valor} frente a $esperado (error $err)")
            assertTrue(err <= 10 * e.errorEstimado!!.absoluto!! + 1e-15, "$texto: error real $err, estimado ${e.errorEstimado.absoluto}")
            assertTrue(e.traza!!.filas.isNotEmpty())
        }
    }

    @Test
    fun `escala del integrando`() {
        for (k in listOf(1e-8, 1e8)) {
            val r = OscilatoriaInfinita.integrar({ x -> k / x }, 0.0, 1.0, true, ParametrosIntegral(0.0, 1e-10), ctx) as Resultado.Exito
            assertTrue(abs(r.valor.valor - k * PI / 2) <= 1e-9 * k * PI / 2, "k = $k: ${r.valor.valor}")
        }
    }

    @Test
    fun `lo que no converge da un error tipado`() {
        // f = 1: las medias ondas no decrecen (el ε de Wynn daría el «valor» de 1 − 1 + 1 − …, que no es una integral)
        val uno = OscilatoriaInfinita.integrar({ 1.0 }, 0.0, 1.0, true, ParametrosIntegral(), ctx)
        assertTrue("no decrecen" in (assertIs<Resultado.Fallo>(uno).error as ErrorNumerico.NoConverge).detalle.orEmpty(), uno.toString())
        val crece = OscilatoriaInfinita.integrar({ x -> x }, 0.0, 1.0, false, ParametrosIntegral(), ctx)
        assertIs<ErrorNumerico.NoConverge>(assertIs<Resultado.Fallo>(crece).error)
        assertIs<ErrorNumerico.ParametroInvalido>((OscilatoriaInfinita.integrar({ 1.0 }, 0.0, 0.0, true, ParametrosIntegral(), ctx) as Resultado.Fallo).error)
        assertIs<ErrorNumerico.ParametroInvalido>((OscilatoriaInfinita.integrar({ 1.0 }, Double.NEGATIVE_INFINITY, 1.0, true, ParametrosIntegral(), ctx) as Resultado.Fallo).error)
    }

    @Test
    fun `epsilon de Wynn acelera una serie alternada`() {
        // ln 2 = 1 − 1/2 + 1/3 − …: con 20 sumas parciales, el ε da ln 2 a 1e-12 (las sumas, a 0,025)
        val s = ArrayList<Double>()
        var suma = 0.0
        for (k in 1..20) {
            suma += (if (k % 2 == 1) 1.0 else -1.0) / k
            s.add(suma)
        }
        assertTrue(abs(OscilatoriaInfinita.epsilonWynn(s) - Math.log(2.0)) < 1e-12, "${OscilatoriaInfinita.epsilonWynn(s) - Math.log(2.0)}")
    }
}
