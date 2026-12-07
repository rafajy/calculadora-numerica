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
import es.rafael.calcnumerica.core.testutil.OscilatoriaReferencia
import es.rafael.calcnumerica.core.testutil.ReferenciasIntegrales
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

private fun ctx() = ContextoLimitado(Limites.Predeterminados)
private fun f(c: (Double) -> Double) = FuncionEscalar { c(it) }

/** SPEC §6: Filon para f(x)·sin(ωx) y f(x)·cos(ωx). */
class FilonTest {
    private fun filon(g: FuncionEscalar, a: Double, b: Double, omega: Double, seno: Boolean, p: ParametrosIntegral = ParametrosIntegral(), n: Int = Filon.PANELES_INICIALES) =
        Filon.integrar(g, a, b, omega, seno, n, p, ctx())

    @Test
    fun `los coeficientes alfa, beta y gamma coinciden con la formula cerrada de mpmath, tambien con theta pequeno (serie)`() {
        val ref = ReferenciasIntegrales.filon()
        assertEquals(13, ref.size)
        for (r in ref) {
            val (alfa, beta, gamma) = Filon.coeficientes(r.theta)
            assertEquals(r.alfa, alfa, 1e-13 * maxOf(abs(r.alfa), 1e-10) + 1e-30, "alfa(${r.theta})")
            assertEquals(r.beta, beta, 1e-14 * abs(r.beta), "beta(${r.theta})")
            assertEquals(r.gamma, gamma, 1e-14 * abs(r.gamma), "gamma(${r.theta})")
        }
    }

    @Test
    fun `la serie y la formula cerrada coinciden en el umbral y los limites cuando theta tiende a 0`() {
        val (a1, b1, g1) = Filon.coeficientes(0.9999999)
        val (a2, b2, g2) = Filon.coeficientes(1.0000001)
        assertEquals(a1, a2, 1e-6 * a1)
        assertEquals(b1, b2, 1e-6)
        assertEquals(g1, g2, 1e-6)
        val (a0, b0, g0) = Filon.coeficientes(0.0)
        assertEquals(0.0, a0)
        assertEquals(2.0 / 3, b0, 1e-16) // los pesos de Simpson: ω → 0 da la regla de Simpson
        assertEquals(4.0 / 3, g0, 1e-16)
    }

    @Test
    fun `cos(100x) en 0 a 1 con f = 1 vale sin(100) entre 100 y es exacto desde el primer nivel`() {
        val e = assertIs<Resultado.Exito<Integral>>(filon(f { 1.0 }, 0.0, 1.0, 100.0, seno = false))
        assertEquals(sin(100.0) / 100, e.valor.valor, 1e-15)
        assertEquals(MetodoId.INTEG_FILON, e.metodo)
        assertEquals(2, e.traza!!.filas.size, "converge con el primer cambio entre niveles")
    }

    @Test
    fun `una f polinomica de grado 2 es exacta para cualquier frecuencia`() {
        for (omega in listOf(1.0, 50.0, 1e3, 1e4)) {
            val g = f { 3 * it * it - 2 * it + 1 }
            // ∫ (3x² − 2x + 1) sin(ωx) dx = [−(3x² − 2x + 1)cos/ω + (6x − 2)sin/ω² + 6 cos/ω³]
            val primitiva = { x: Double -> -(3 * x * x - 2 * x + 1) * cos(omega * x) / omega + (6 * x - 2) * sin(omega * x) / (omega * omega) + 6 * cos(omega * x) / (omega * omega * omega) }
            val esperado = primitiva(2.0) - primitiva(0.0)
            assertEquals(esperado, assertIs<Resultado.Exito<Integral>>(filon(g, 0.0, 2.0, omega, seno = true)).valor.valor, 1e-12 * maxOf(1.0, 1 / omega) + 1e-13, "ω=$omega")
        }
    }

    @Test
    fun `e^x cos(wx) con la integral analitica, con frecuencias enormes donde cualquier regla ordinaria fallaria`() {
        for (omega in listOf(1e3, 1e5)) {
            val exacto = (Math.E * (cos(omega) + omega * sin(omega)) - 1) / (1 + omega * omega)
            val e = assertIs<Resultado.Exito<Integral>>(filon(f { exp(it) }, 0.0, 1.0, omega, seno = false))
            assertEquals(exacto, e.valor.valor, 1e-9, "ω=$omega")
        }
        // el trapecio con 200 subintervalos, para ω = 1e4, no ve nada (200 puntos para 1600 oscilaciones)
        val omega = 1e4
        val exacto = (Math.E * (cos(omega) + omega * sin(omega)) - 1) / (1 + omega * omega)
        val trapecio = assertIs<Resultado.Exito<Integral>>(Compuestas.integrar(MetodoId.INTEG_TRAPECIO, f { exp(it) * cos(omega * it) }, 0.0, 1.0, 200, ctx())).valor.valor
        val conFilon = assertIs<Resultado.Exito<Integral>>(filon(f { exp(it) }, 0.0, 1.0, omega, seno = false)).valor.valor
        assertTrue(abs(trapecio - exacto) > 1000 * abs(conFilon - exacto) + 1e-9, "trapecio ${abs(trapecio - exacto)} frente a Filon ${abs(conFilon - exacto)}")
    }

    @Test
    fun `la frecuencia nula da la integral de f (coseno) o cero (seno) y la negativa invierte el seno`() {
        assertEquals(Math.E - 1, assertIs<Resultado.Exito<Integral>>(filon(f { exp(it) }, 0.0, 1.0, 0.0, seno = false)).valor.valor, 1e-10)
        assertEquals(0.0, assertIs<Resultado.Exito<Integral>>(filon(f { exp(it) }, 0.0, 1.0, 0.0, seno = true)).valor.valor, 1e-15)
        val mas = assertIs<Resultado.Exito<Integral>>(filon(f { exp(it) }, 0.0, 1.0, 40.0, seno = true)).valor.valor
        assertEquals(-mas, assertIs<Resultado.Exito<Integral>>(filon(f { exp(it) }, 0.0, 1.0, -40.0, seno = true)).valor.valor, 1e-13)
        val c = assertIs<Resultado.Exito<Integral>>(filon(f { exp(it) }, 0.0, 1.0, 40.0, seno = false)).valor.valor
        assertEquals(c, assertIs<Resultado.Exito<Integral>>(filon(f { exp(it) }, 0.0, 1.0, -40.0, seno = false)).valor.valor, 1e-13)
    }

    @Test
    fun `los limites al reves cambian el signo y los iguales dan cero`() {
        val adelante = assertIs<Resultado.Exito<Integral>>(filon(f { exp(it) }, 0.0, 1.0, 30.0, seno = false)).valor.valor
        assertEquals(-adelante, assertIs<Resultado.Exito<Integral>>(filon(f { exp(it) }, 1.0, 0.0, 30.0, seno = false)).valor.valor, 1e-14)
        assertEquals(0.0, assertIs<Resultado.Exito<Integral>>(filon(f { exp(it) }, 2.0, 2.0, 30.0, seno = false)).valor.valor)
    }

    @Test
    fun `cumple el contrato comun con error estimado, tabla de duplicaciones y comprobacion con otra regla`() {
        val e = assertIs<Resultado.Exito<Integral>>(filon(f { exp(it) }, 0.0, 1.0, 50.0, seno = false))
        val exacto = (Math.E * (cos(50.0) + 50 * sin(50.0)) - 1) / (1 + 2500.0)
        assertTrue(abs(e.valor.valor - exacto) <= 20 * e.errorEstimado!!.absoluto!! + 1e-14, "estimado ${e.errorEstimado.absoluto}")
        assertEquals(listOf("subintervalos", "integral", "diferencia"), e.traza!!.columnas)
        assertTrue(e.comprobacion!!.superada, e.comprobacion.toString())
        assertTrue(e.evaluaciones >= 2 * Filon.PANELES_INICIALES)
    }

    @Test
    fun `con una frecuencia tan alta que no se puede comprobar con otra regla se dice`() {
        val e = assertIs<Resultado.Exito<Integral>>(filon(f { exp(it) }, 0.0, 1.0, 1e5, seno = true))
        assertTrue(e.avisos.any { "otra regla" in it.mensaje }, "${e.avisos.map { it.mensaje }}")
    }

    @Test
    fun `da lo mismo con f multiplicada por 1e-8 y por 1e8`() {
        val base = assertIs<Resultado.Exito<Integral>>(filon(f { exp(it) }, 0.0, 1.0, 100.0, seno = false)).valor.valor
        for (k in listOf(1e-8, 1e8)) assertEquals(k * base, assertIs<Resultado.Exito<Integral>>(filon(f { k * exp(it) }, 0.0, 1.0, 100.0, seno = false)).valor.valor, abs(k) * 1e-12, "k=$k")
    }

    @Test
    fun `un integrando no suave converge a su ritmo o dice que no converge, nunca un valor falso`() {
        val g = f { sqrt(it) }
        val r = filon(g, 0.0, 1.0, 10.0, seno = true)
        val referencia = (GaussKronrodGlobal.integrar(f { sqrt(it) * sin(10 * it) }, 0.0, 1.0, ParametrosIntegral(), ctx()) as Resultado.Exito).valor.valor
        when (r) {
            is Resultado.Exito -> assertEquals(referencia, r.valor.valor, 1e-6)
            is Resultado.Fallo -> assertIs<ErrorNumerico.NoConverge>(r.error)
        }
    }

    @Test
    fun `valida los parametros y los limites`() {
        val g = f { it }
        for (r in listOf(
            filon(g, 0.0, 1.0, Double.NaN, true), filon(g, 0.0, 1.0, Double.POSITIVE_INFINITY, true), filon(g, Double.NaN, 1.0, 1.0, true), filon(g, 0.0, Double.POSITIVE_INFINITY, 1.0, true),
            filon(g, 0.0, 1.0, 1.0, true, n = 0), filon(g, 0.0, 1.0, 1.0, true, n = 2_000_000), filon(g, 0.0, 1.0, 1.0, true, p = ParametrosIntegral(niveles = 1)), filon(g, 0.0, 1.0, 1.0, true, p = ParametrosIntegral(tolRel = 2.0)),
        )) {
            assertIs<ErrorNumerico.ParametroInvalido>(assertIs<Resultado.Fallo>(r).error)
        }
        assertIs<ErrorNumerico.FuncionNoDefinida>(assertIs<Resultado.Fallo>(filon(f { 1 / it }, 0.0, 1.0, 1.0, true)).error)
        val c = ContextoLimitado(Limites(50L, 30_000L, 1_000_000L))
        assertIs<ErrorNumerico.LimiteEvaluaciones>(assertIs<Resultado.Fallo>(ejecutarProtegido(Trabajo { cc -> Filon.integrar(f { exp(it) }, 0.0, 1.0, 100.0, false, 16, ParametrosIntegral(), cc) }, c)).error)
    }
}

/** Las 14 integrales oscilantes de referencia de mpmath. */
@RunWith(Parameterized::class)
class FilonReferenciasTest(private val caso: OscilatoriaReferencia) {
    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun casos(): List<OscilatoriaReferencia> = ReferenciasIntegrales.oscilatorias()
    }

    @Test
    fun `da la integral de referencia con el error estimado que la cubre`() {
        val fr = (CompiladorReal.compilar(caso.expresion, listOf("x")) as Analizado.Ok).valor
        val e = assertIs<Resultado.Exito<Integral>>(Filon.integrar(FuncionEscalar { fr.evaluar(it) }, caso.a, caso.b, caso.omega, caso.seno, Filon.PANELES_INICIALES, ParametrosIntegral(), ctx()), "$caso")
        assertEquals(caso.valor, e.valor.valor, 1e-10 * maxOf(1.0, abs(caso.valor)), "$caso")
        assertTrue(abs(e.valor.valor - caso.valor) <= 20 * e.errorEstimado!!.absoluto!! + 1e-13, "$caso: real ${abs(e.valor.valor - caso.valor)} frente a ${e.errorEstimado.absoluto}")
    }
}
