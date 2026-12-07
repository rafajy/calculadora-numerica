package es.rafael.calcnumerica.core.quad

import java.lang.Math
import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Trabajo
import es.rafael.calcnumerica.core.common.ejecutarProtegido
import es.rafael.calcnumerica.core.expr.Analizado
import es.rafael.calcnumerica.core.expr.CompiladorReal
import es.rafael.calcnumerica.core.roots.FuncionEscalar
import es.rafael.calcnumerica.core.testutil.PrincipalReferencia
import es.rafael.calcnumerica.core.testutil.ReferenciasIntegrales
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.sin
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

private fun ctx() = ContextoLimitado(Limites.Predeterminados)
private fun f(c: (Double) -> Double) = FuncionEscalar { c(it) }

/** SPEC §6: valor principal de Cauchy de ∫ g(x)/(x − c) dx. */
class ValorPrincipalTest {
    private fun vp(g: FuncionEscalar, a: Double, b: Double, c: Double, p: ParametrosIntegral = ParametrosIntegral()) = ValorPrincipal.integrar(g, a, b, c, p, ctx())

    @Test
    fun `el valor principal de 1 sobre x en -1 a 2 es ln 2`() {
        val e = assertIs<Resultado.Exito<Integral>>(vp(f { 1.0 }, -1.0, 2.0, 0.0))
        assertEquals(ln(2.0), e.valor.valor, 1e-14)
        assertEquals(MetodoId.INTEG_VALOR_PRINCIPAL, e.metodo)
    }

    @Test
    fun `con g constante vale el logaritmo del cociente de distancias para cualquier c, incluso muy cerca de un extremo`() {
        for (c in listOf(0.5, 0.1, 0.01, 0.999)) {
            assertEquals(ln((1 - c) / c), assertIs<Resultado.Exito<Integral>>(vp(f { 1.0 }, 0.0, 1.0, c)).valor.valor, 1e-12, "c=$c")
        }
    }

    @Test
    fun `una g impar alrededor de c da el mismo resultado que sin singularidad (la parte simetrica se cancela)`() {
        // PV ∫_{-1}^{1} x/(x) dx = 2, y g(x) = x es la función identidad: g(x)/(x − 0) = 1
        assertEquals(2.0, assertIs<Resultado.Exito<Integral>>(vp(f { it }, -1.0, 1.0, 0.0)).valor.valor, 1e-14)
    }

    @Test
    fun `los limites al reves cambian el signo`() {
        val adelante = assertIs<Resultado.Exito<Integral>>(vp(f { exp(it) }, -1.0, 1.0, 0.0)).valor.valor
        assertEquals(-adelante, assertIs<Resultado.Exito<Integral>>(vp(f { exp(it) }, 1.0, -1.0, 0.0)).valor.valor, 1e-14)
    }

    @Test
    fun `cumple el contrato comun con la comprobacion por la formula restando la singularidad`() {
        val e = assertIs<Resultado.Exito<Integral>>(vp(f { sin(it) }, 0.0, 3.0, 1.0))
        assertEquals(listOf("tramo", "a", "b", "integral", "error"), e.traza!!.columnas)
        assertTrue(e.traza.filas.size in 2..3)
        assertTrue(e.comprobacion!!.superada, e.comprobacion.toString())
        assertTrue(e.comprobacion.metodo.contains("restando"), e.comprobacion.metodo)
        assertTrue(abs(e.valor.valor - 1.4505896809618495) <= 20 * e.errorEstimado!!.absoluto!! + 1e-13)
        assertTrue(e.avisos.any { "valor principal" in it.mensaje.lowercase() })
        assertTrue(e.evaluaciones > 30)
    }

    @Test
    fun `da lo mismo con g multiplicada por 1e-8 y por 1e8`() {
        for (k in listOf(1e-8, 1e8)) assertEquals(k * 2.114501750751457, assertIs<Resultado.Exito<Integral>>(vp(f { k * exp(it) }, -1.0, 1.0, 0.0)).valor.valor, abs(k) * 1e-11, "k=$k")
    }

    @Test
    fun `el punto singular debe estar estrictamente dentro del intervalo`() {
        for (c in listOf(-1.0, 0.0, 1.0, 2.0, Double.NaN, Double.POSITIVE_INFINITY)) {
            val e = assertIs<ErrorNumerico.ParametroInvalido>(assertIs<Resultado.Fallo>(vp(f { 1.0 }, 0.0, 1.0, c)).error, "c=$c")
            assertTrue("c" in e.parametro || "singular" in e.parametro, e.parametro)
        }
    }

    @Test
    fun `valida los limites, los parametros y los dominios`() {
        assertIs<ErrorNumerico.ParametroInvalido>(assertIs<Resultado.Fallo>(vp(f { 1.0 }, Double.NaN, 1.0, 0.5)).error)
        assertIs<ErrorNumerico.ParametroInvalido>(assertIs<Resultado.Fallo>(vp(f { 1.0 }, 0.0, Double.POSITIVE_INFINITY, 0.5)).error)
        assertIs<ErrorNumerico.ParametroInvalido>(assertIs<Resultado.Fallo>(vp(f { 1.0 }, 0.0, 1.0, 0.5, ParametrosIntegral(tolRel = 2.0))).error)
        assertIs<ErrorNumerico.FuncionNoDefinida>(assertIs<Resultado.Fallo>(vp(f { Math.sqrt(it - 0.5) }, 0.0, 1.0, 0.5)).error) // g no definida a la izquierda de c
        val c = ContextoLimitado(Limites(50L, 30_000L, 1_000_000L))
        assertIs<ErrorNumerico.LimiteEvaluaciones>(assertIs<Resultado.Fallo>(ejecutarProtegido(Trabajo { cc -> ValorPrincipal.integrar(f { exp(it) }, -1.0, 1.0, 0.0, ParametrosIntegral(), cc) }, c)).error)
    }

    @Test
    fun `si g no es suave en c el valor principal puede no existir y se dice`() {
        // g(x) = sign(x): PV ∫_{-1}^{1} sign(x)/x dx = ∫ 1/|x| dx diverge
        val r = vp(f { Math.signum(it) }, -1.0, 1.0, 0.0)
        val fallo = assertIs<Resultado.Fallo>(r)
        assertTrue(fallo.error is ErrorNumerico.NoConverge || fallo.error is ErrorNumerico.FuncionNoDefinida, "${fallo.error}")
    }
}

@RunWith(Parameterized::class)
class ValorPrincipalReferenciasTest(private val caso: PrincipalReferencia) {
    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun casos(): List<PrincipalReferencia> = ReferenciasIntegrales.valoresPrincipales()
    }

    @Test
    fun `da el valor principal de referencia (formula restada en mpmath)`() {
        val fr = (CompiladorReal.compilar(caso.expresion, listOf("x")) as Analizado.Ok).valor
        val e = assertIs<Resultado.Exito<Integral>>(ValorPrincipal.integrar(FuncionEscalar { fr.evaluar(it) }, caso.a, caso.b, caso.c, ParametrosIntegral(), ctx()), "$caso")
        assertEquals(caso.valor, e.valor.valor, 1e-10 * maxOf(1.0, abs(caso.valor)), "$caso")
        assertTrue(abs(e.valor.valor - caso.valor) <= 20 * e.errorEstimado!!.absoluto!! + 1e-12, "$caso: real ${abs(e.valor.valor - caso.valor)} frente a ${e.errorEstimado.absoluto}")
    }
}
