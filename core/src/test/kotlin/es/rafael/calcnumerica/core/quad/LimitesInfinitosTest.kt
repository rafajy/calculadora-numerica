package es.rafael.calcnumerica.core.quad

import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.expr.Analizado
import es.rafael.calcnumerica.core.expr.CompiladorReal
import es.rafael.calcnumerica.core.roots.FuncionEscalar
import es.rafael.calcnumerica.core.testutil.IntegralReferencia
import es.rafael.calcnumerica.core.testutil.ReferenciasIntegrales
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

private fun ctx() = ContextoLimitado(Limites.Predeterminados)
private fun f(c: (Double) -> Double) = FuncionEscalar { c(it) }
private const val INF = Double.POSITIVE_INFINITY

/** SPEC §6: límites infinitos (−∞, +∞) por cambio de variable a un intervalo finito. */
class LimitesInfinitosTest {
    private fun inf(g: FuncionEscalar, a: Double, b: Double, p: ParametrosIntegral = ParametrosIntegral()) = LimitesInfinitos.integrar(g, a, b, p, ctx())

    @Test
    fun `exp(-x^2) en la recta real vale raiz de pi y 1 sobre 1+x^2 vale pi`() {
        assertEquals(sqrt(PI), assertIs<Resultado.Exito<Integral>>(inf(f { exp(-it * it) }, -INF, INF)).valor.valor, 1e-12)
        assertEquals(PI, assertIs<Resultado.Exito<Integral>>(inf(f { 1 / (1 + it * it) }, -INF, INF)).valor.valor, 1e-12)
    }

    @Test
    fun `exp(-x) en 0 a infinito vale 1`() {
        val e = assertIs<Resultado.Exito<Integral>>(inf(f { exp(-it) }, 0.0, INF))
        assertEquals(1.0, e.valor.valor, 1e-12)
        assertEquals(MetodoId.INTEG_INFINITOS, e.metodo)
        assertTrue(e.comprobacion!!.superada, e.comprobacion.toString())
        assertTrue(abs(e.valor.valor - 1.0) <= 20 * e.errorEstimado!!.absoluto!! + 1e-14)
    }

    @Test
    fun `con el infinito abajo y con los limites al reves`() {
        assertEquals(1.0, assertIs<Resultado.Exito<Integral>>(inf(f { exp(it) }, -INF, 0.0)).valor.valor, 1e-12)
        assertEquals(-1.0, assertIs<Resultado.Exito<Integral>>(inf(f { exp(-it) }, INF, 0.0)).valor.valor, 1e-12)
        assertEquals(-sqrt(PI), assertIs<Resultado.Exito<Integral>>(inf(f { exp(-it * it) }, INF, -INF)).valor.valor, 1e-12)
    }

    @Test
    fun `un extremo finito se admite como un intervalo ordinario`() {
        assertEquals(2.0, assertIs<Resultado.Exito<Integral>>(inf(f { sin(it) }, 0.0, PI)).valor.valor, 1e-12)
    }

    @Test
    fun `una cola algebraica lenta (1 sobre x^2 desde 1) tambien converge`() {
        assertEquals(1.0, assertIs<Resultado.Exito<Integral>>(inf(f { 1 / (it * it) }, 1.0, INF)).valor.valor, 1e-10)
    }

    @Test
    fun `una integral divergente no es un resultado`() {
        val r = inf(f { 1 / it }, 1.0, INF)
        val fallo = assertIs<Resultado.Fallo>(r)
        assertTrue(fallo.error is ErrorNumerico.NoConverge || fallo.error is ErrorNumerico.FuncionNoDefinida, "${fallo.error}")
        assertTrue(fallo.error.mensaje.contains("diverge", ignoreCase = true), fallo.error.mensaje)
        val g = inf(f { exp(it * it) }, 0.0, INF) // el integrando se desborda
        assertIs<ErrorNumerico.FuncionNoDefinida>(assertIs<Resultado.Fallo>(g).error)
    }

    @Test
    fun `da lo mismo con f multiplicada por 1e-8 y por 1e8`() {
        for (k in listOf(1e-8, 1e8)) assertEquals(k * sqrt(PI), assertIs<Resultado.Exito<Integral>>(inf(f { k * exp(-it * it) }, -INF, INF)).valor.valor, abs(k) * 1e-11, "k=$k")
    }

    @Test
    fun `valida los limites y los parametros`() {
        for ((a, b) in listOf(INF to INF, -INF to -INF, Double.NaN to INF, 0.0 to Double.NaN)) {
            assertIs<ErrorNumerico.ParametroInvalido>(assertIs<Resultado.Fallo>(inf(f { it }, a, b)).error, "$a, $b")
        }
        assertIs<ErrorNumerico.ParametroInvalido>(assertIs<Resultado.Fallo>(inf(f { it }, 0.0, INF, ParametrosIntegral(tolRel = 2.0))).error)
        assertEquals(0.0, assertIs<Resultado.Exito<Integral>>(inf(f { it }, 3.0, 3.0)).valor.valor)
    }
}

@RunWith(Parameterized::class)
class LimitesInfinitosReferenciasTest(private val caso: IntegralReferencia) {
    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun casos(): List<IntegralReferencia> = ReferenciasIntegrales.impropias()
    }

    @Test
    fun `da la integral impropia de referencia`() {
        val fr = (CompiladorReal.compilar(caso.expresion, listOf("x")) as Analizado.Ok).valor
        val e = assertIs<Resultado.Exito<Integral>>(LimitesInfinitos.integrar(FuncionEscalar { fr.evaluar(it) }, caso.a, caso.b, ParametrosIntegral(), ctx()), "$caso")
        assertEquals(caso.valor, e.valor.valor, 1e-9 * maxOf(1.0, abs(caso.valor)), "$caso")
        assertTrue(abs(e.valor.valor - caso.valor) <= 20 * e.errorEstimado!!.absoluto!! + 1e-12 * maxOf(1.0, abs(caso.valor)), "$caso: real ${abs(e.valor.valor - caso.valor)} frente a ${e.errorEstimado.absoluto}")
    }
}
