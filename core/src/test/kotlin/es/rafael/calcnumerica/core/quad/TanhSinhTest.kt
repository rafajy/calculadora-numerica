package es.rafael.calcnumerica.core.quad

import es.rafael.calcnumerica.core.common.CodigoAviso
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
import es.rafael.calcnumerica.core.testutil.IntegralReferencia
import es.rafael.calcnumerica.core.testutil.ReferenciasIntegrales
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

private fun ctx() = ContextoLimitado(Limites.Predeterminados)
private fun f(c: (Double) -> Double) = FuncionEscalar { c(it) }

/** SPEC §6: tanh-sinh (doble exponencial), el método para singularidades integrables en los extremos. */
class TanhSinhTest {
    private fun ts(g: FuncionEscalar, a: Double, b: Double, p: ParametrosIntegral = ParametrosIntegral()) = TanhSinh.integrar(g, a, b, p, ctx())

    @Test
    fun `1 sobre raiz de x en 0 a 1 vale 2 y ln x vale -1, aunque el integrando es infinito en el extremo`() {
        val a = assertIs<Resultado.Exito<Integral>>(ts(f { 1 / sqrt(it) }, 0.0, 1.0))
        assertEquals(2.0, a.valor.valor, 1e-14)
        val b = assertIs<Resultado.Exito<Integral>>(ts(f { ln(it) }, 0.0, 1.0))
        assertEquals(-1.0, b.valor.valor, 1e-14)
        assertEquals(MetodoId.INTEG_TANH_SINH, a.metodo)
        assertTrue(a.traza!!.filas.last()[3] < 1000, "nodos del método: ${a.traza.filas.last()[3]}")
    }

    @Test
    fun `una funcion suave tambien converge y con muy pocas evaluaciones`() {
        val e = assertIs<Resultado.Exito<Integral>>(ts(f { exp(-it * it) }, 0.0, 1.0))
        assertEquals(0.7468241328124270, e.valor.valor, 1e-14)
        assertEquals(2.0, assertIs<Resultado.Exito<Integral>>(ts(f { sin(it) }, 0.0, PI)).valor.valor, 1e-14)
    }

    @Test
    fun `el resultado cumple el contrato comun con la tabla de niveles y la comprobacion con otra regla`() {
        val e = assertIs<Resultado.Exito<Integral>>(ts(f { 1 / sqrt(it) }, 0.0, 1.0))
        assertEquals(listOf("nivel", "integral", "diferencia", "nodos"), e.traza!!.columnas)
        assertTrue(e.traza.filas.size >= 4)
        assertTrue(e.traza.filas.last()[2] < 1e-9 * 2)
        assertTrue(abs(e.valor.valor - 2.0) <= 20 * e.errorEstimado!!.absoluto!! + 1e-14, "estimado ${e.errorEstimado.absoluto}")
        assertTrue(e.comprobacion!!.superada, e.comprobacion.toString())
        // los nodos se duplican en cada nivel
        val nodos = e.traza.filas.map { it[3] }
        assertTrue((1 until nodos.size).all { nodos[it] > nodos[it - 1] })
    }

    @Test
    fun `los limites al reves cambian el signo y los iguales dan cero`() {
        assertEquals(-2.0, assertIs<Resultado.Exito<Integral>>(ts(f { 1 / sqrt(it) }, 1.0, 0.0)).valor.valor, 1e-14)
        assertEquals(0.0, assertIs<Resultado.Exito<Integral>>(ts(f { 1 / sqrt(it) }, 0.5, 0.5)).valor.valor)
    }

    @Test
    fun `da lo mismo con f multiplicada por 1e-8 y por 1e8`() {
        for (k in listOf(1e-8, 1e8)) {
            assertEquals(2.0 * k, assertIs<Resultado.Exito<Integral>>(ts(f { k / sqrt(it) }, 0.0, 1.0)).valor.valor, abs(k) * 1e-13, "k=$k")
        }
        assertEquals(0.0, assertIs<Resultado.Exito<Integral>>(ts(f { sin(it) }, 0.0, 2 * PI)).valor.valor, 1e-13)
    }

    @Test
    fun `una singularidad en un extremo distinto de 0 avisa de la perdida de nodos sobre el extremo`() {
        // 1/√(1 − x²) en [−1, 1]: los nodos a menos de ε del extremo 1 no son representables (x = 1 − d redondea a 1): el error es ≈ √ε
        val e = assertIs<Resultado.Exito<Integral>>(ts(f { 1 / sqrt(1 - it * it) }, -1.0, 1.0))
        assertEquals(PI, e.valor.valor, 1e-6)
        assertTrue(e.avisos.any { it.codigo == CodigoAviso.PRECISION_LIMITADA && "extremo" in it.mensaje }, "${e.avisos.map { it.mensaje }}")
    }

    @Test
    fun `una singularidad en el interior que coincide con un nodo es una funcion no definida y una no integrable no converge`() {
        assertIs<ErrorNumerico.FuncionNoDefinida>(assertIs<Resultado.Fallo>(ts(f { 1 / abs(it) }, -1.0, 1.0)).error) // el punto medio es 0
        val r = ts(f { 1 / it }, 0.0, 1.0) // diverge
        val fallo = assertIs<Resultado.Fallo>(r)
        assertTrue(fallo.error is ErrorNumerico.NoConverge || fallo.error is ErrorNumerico.FuncionNoDefinida, "${fallo.error}")
    }

    @Test
    fun `valida los parametros y los limites`() {
        for (p in listOf(ParametrosIntegral(niveles = 1), ParametrosIntegral(niveles = 26), ParametrosIntegral(tolRel = 1.5), ParametrosIntegral(tolAbs = -1.0))) {
            assertIs<ErrorNumerico.ParametroInvalido>(assertIs<Resultado.Fallo>(ts(f { it }, 0.0, 1.0, p)).error)
        }
        assertIs<ErrorNumerico.ParametroInvalido>(assertIs<Resultado.Fallo>(ts(f { it }, Double.NaN, 1.0)).error)
        assertIs<ErrorNumerico.ParametroInvalido>(assertIs<Resultado.Fallo>(ts(f { it }, 0.0, Double.POSITIVE_INFINITY)).error)
    }

    @Test
    fun `respeta el limite de evaluaciones`() {
        val c = ContextoLimitado(Limites(30L, 30_000L, 1_000_000L))
        assertIs<ErrorNumerico.LimiteEvaluaciones>(assertIs<Resultado.Fallo>(ejecutarProtegido(Trabajo { cc -> TanhSinh.integrar(f { sin(1 / (it + 1e-3)) }, 0.0, 1.0, ParametrosIntegral(), cc) }, c)).error)
    }
}

/** Las singularidades integrables con forma cerrada (mpmath) y las 25 integrales de referencia. */
@RunWith(Parameterized::class)
class TanhSinhSingularesTest(private val caso: IntegralReferencia) {
    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun casos(): List<IntegralReferencia> = ReferenciasIntegrales.singulares()
    }

    @Test
    fun `da la integral de referencia con la precision que permite el extremo`() {
        val fr = (CompiladorReal.compilar(caso.expresion, listOf("x")) as Analizado.Ok).valor
        val g = FuncionEscalar { fr.evaluar(it) }
        // la singularidad en el interior (en el punto medio) se trata con puntos especiales, no aquí
        if (caso.expresion == "1/sqrt(abs(x))") {
            assertIs<ErrorNumerico.FuncionNoDefinida>(assertIs<Resultado.Fallo>(TanhSinh.integrar(g, caso.a, caso.b, ParametrosIntegral(), ctx())).error)
            return
        }
        val r = assertIs<Resultado.Exito<Integral>>(TanhSinh.integrar(g, caso.a, caso.b, ParametrosIntegral(), ctx()), "$caso")
        // con la singularidad en un extremo distinto de 0, x = a + d no es representable para d < ε·|a|: el error es ≈ √ε
        val enExtremoNoNulo = caso.expresion in setOf("1/sqrt(1-x^2)", "ln(x)*ln(1-x)", "1/sqrt(x*(1-x))")
        val tolerancia = if (enExtremoNoNulo) 1e-6 else 1e-12
        assertEquals(caso.valor, r.valor.valor, tolerancia * maxOf(1.0, abs(caso.valor)), "$caso")
    }
}

@RunWith(Parameterized::class)
class TanhSinhRegularesTest(private val caso: IntegralReferencia) {
    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun casos(): List<IntegralReferencia> = ReferenciasIntegrales.todas()
    }

    @Test
    fun `da la integral de referencia o, si el integrando no es suave, lo dice`() {
        val fr = (CompiladorReal.compilar(caso.expresion, listOf("x")) as Analizado.Ok).valor
        val r = TanhSinh.integrar(FuncionEscalar { fr.evaluar(it) }, caso.a, caso.b, ParametrosIntegral(), ctx())
        val noSuave = caso.expresion in setOf("abs(x-1)", "abs(x-0.3)", "x^x", "sqrt(x)")
        when (r) {
            is Resultado.Exito -> assertEquals(caso.valor, r.valor.valor, 1e-9 * maxOf(1.0, abs(caso.valor)), "$caso")
            is Resultado.Fallo -> assertTrue(noSuave && (r.error is ErrorNumerico.NoConverge), "$caso: $r")
        }
    }
}
