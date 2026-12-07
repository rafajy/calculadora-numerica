package es.rafael.calcnumerica.core.quad

import java.lang.Math
import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Trabajo
import es.rafael.calcnumerica.core.common.Valor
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
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

private fun ctx() = ContextoLimitado(Limites.Predeterminados)
private fun f(c: (Double) -> Double) = FuncionEscalar { c(it) }

/** SPEC §6: Romberg (trapecio + extrapolación de Richardson), con la defensa contra el falso «convergido» por aliasing. */
class RombergTest {
    private fun romberg(g: FuncionEscalar, a: Double, b: Double, p: ParametrosIntegral = ParametrosIntegral()) = Romberg.integrar(g, a, b, p, ctx())

    @Test
    fun `integrales clasicas con su valor y el tablero de Romberg como traza`() {
        val e = assertIs<Resultado.Exito<Integral>>(romberg(f { sin(it) }, 0.0, PI))
        assertEquals(2.0, e.valor.valor, 1e-12)
        assertEquals(MetodoId.INTEG_ROMBERG, e.metodo)
        assertEquals(listOf("k", "n", "R(k,0)", "R(k,1)"), e.traza!!.columnas.take(4))
        assertEquals(1.0, e.traza.filas[0][1], "n = 2⁰")
        assertEquals(2.0, e.traza.filas[1][1])
        assertTrue(e.traza.filas[0][3].isNaN(), "R(0,1) no existe")
        assertTrue(abs(e.valor.valor - 2.0) <= 20 * e.errorEstimado!!.absoluto!! + 1e-14)
        assertTrue(e.comprobacion!!.superada, e.comprobacion.toString())
        assertEquals(0.7468241328124270, assertIs<Resultado.Exito<Integral>>(romberg(f { exp(-it * it) }, 0.0, 1.0)).valor.valor, 1e-12)
    }

    @Test
    fun `cos(100x) en 0 a 1 se resuelve aunque necesita muchos niveles`() {
        val e = assertIs<Resultado.Exito<Integral>>(romberg(f { cos(100 * it) }, 0.0, 1.0))
        assertEquals(sin(100.0) / 100, e.valor.valor, 1e-10)
        assertTrue(e.iteraciones >= 7, "niveles: ${e.iteraciones}")
    }

    @Test
    fun `abs(x-1) en 0 a 2 vale 1 con la esquina en un nodo`() {
        assertEquals(1.0, assertIs<Resultado.Exito<Integral>>(romberg(f { abs(it - 1) }, 0.0, 2.0)).valor.valor, 1e-12)
    }

    @Test
    fun `una oscilacion que la malla no ve no se da por convergida (aliasing)`() {
        // ∫₀¹ cos(2π·8x) dx = 0, pero T(1) = T(2) = T(4) = T(8) = 1 (todos los nodos valen 1): la tabla «converge» a 1
        for (k in listOf(8, 32, 128)) {
            val e = assertIs<Resultado.Exito<Integral>>(romberg(f { cos(2 * PI * k * it) }, 0.0, 1.0), "k=$k")
            assertEquals(0.0, e.valor.valor, 1e-9, "k=$k: no es 1")
            assertTrue(e.iteraciones >= 4, "k=$k niveles ${e.iteraciones}: no se paró en el aliasing")
            if (k >= 32) assertTrue(e.avisos.any { it.codigo == CodigoAviso.GENERAL && "aliasing" in it.mensaje }, "k=$k: ${e.avisos.map { it.mensaje }}")
        }
    }

    @Test
    fun `si con los niveles permitidos solo hay aliasing es un fallo y no un resultado`() {
        // 2⁹ oscilaciones con 6 niveles (n = 64): todos los trapecios valen 1
        val r = romberg(f { cos(2 * PI * 512 * it) }, 0.0, 1.0, ParametrosIntegral(niveles = 6))
        val fallo = assertIs<Resultado.Fallo>(r)
        assertIs<ErrorNumerico.NoConverge>(fallo.error)
    }

    @Test
    fun `da lo mismo con f multiplicada por 1e-8 y por 1e8`() {
        val base = assertIs<Resultado.Exito<Integral>>(romberg(f { exp(-it * it) }, 0.0, 2.0)).valor.valor
        for (k in listOf(1e-8, 1e8)) assertEquals(k * base, assertIs<Resultado.Exito<Integral>>(romberg(f { k * exp(-it * it) }, 0.0, 2.0)).valor.valor, abs(k) * 1e-11, "k=$k")
        assertEquals(0.0, assertIs<Resultado.Exito<Integral>>(romberg(f { sin(it) }, 0.0, 2 * PI)).valor.valor, 1e-12)
        assertEquals(0.0, assertIs<Resultado.Exito<Integral>>(romberg(f { 1e8 * sin(it) }, 0.0, 2 * PI)).valor.valor, 1e-4)
    }

    @Test
    fun `los limites al reves cambian el signo y los iguales dan cero`() {
        val adelante = assertIs<Resultado.Exito<Integral>>(romberg(f { exp(it) }, 0.0, 1.0)).valor.valor
        assertEquals(-adelante, assertIs<Resultado.Exito<Integral>>(romberg(f { exp(it) }, 1.0, 0.0)).valor.valor, 1e-15)
        assertEquals(0.0, assertIs<Resultado.Exito<Integral>>(romberg(f { exp(it) }, 1.0, 1.0)).valor.valor)
    }

    @Test
    fun `un integrando no suave no converge y se dice, con la mejor estimacion`() {
        // √x tiene derivada infinita en 0: el desarrollo en h² de Romberg no existe y converge a ritmo h^1,5
        val r = romberg(f { Math.sqrt(it) }, 0.0, 1.0, ParametrosIntegral(tolRel = 1e-13, niveles = 10))
        val fallo = assertIs<Resultado.Fallo>(r)
        assertIs<ErrorNumerico.NoConverge>(fallo.error)
        assertEquals(2.0 / 3, (fallo.mejorParcial as Valor.Escalar).valor, 1e-4)
    }

    @Test
    fun `valida los parametros y respeta los limites`() {
        for (p in listOf(ParametrosIntegral(niveles = 1), ParametrosIntegral(niveles = 26), ParametrosIntegral(tolRel = 2.0), ParametrosIntegral(tolAbs = -1.0))) {
            assertIs<ErrorNumerico.ParametroInvalido>(assertIs<Resultado.Fallo>(romberg(f { it }, 0.0, 1.0, p)).error)
        }
        assertIs<ErrorNumerico.ParametroInvalido>(assertIs<Resultado.Fallo>(romberg(f { it }, Double.NaN, 1.0)).error)
        assertIs<ErrorNumerico.FuncionNoDefinida>(assertIs<Resultado.Fallo>(romberg(f { 1 / it }, 0.0, 1.0)).error)
        val c = ContextoLimitado(Limites(200L, 30_000L, 1_000_000L))
        assertIs<ErrorNumerico.LimiteEvaluaciones>(assertIs<Resultado.Fallo>(ejecutarProtegido(Trabajo { cc -> Romberg.integrar(f { sin(1 / (it + 1e-3)) }, 0.0, 1.0, ParametrosIntegral(), cc) }, c)).error)
    }
}

/** Las integrales de referencia: Romberg las da o, si el integrando no es suave, lo dice (nunca un valor erróneo). */
@RunWith(Parameterized::class)
class RombergReferenciasTest(private val caso: IntegralReferencia) {
    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun casos(): List<IntegralReferencia> = ReferenciasIntegrales.todas()
    }

    @Test
    fun `da la integral de referencia o reconoce que no converge`() {
        val fr = (CompiladorReal.compilar(caso.expresion, listOf("x")) as Analizado.Ok).valor
        val r = Romberg.integrar(FuncionEscalar { fr.evaluar(it) }, caso.a, caso.b, ParametrosIntegral(), ctx())
        val tolerancia = 1e-8 * maxOf(1.0, abs(caso.valor))
        val noSuave = caso.expresion in setOf("sqrt(x)", "abs(x-0.3)")
        when (r) {
            is Resultado.Exito -> assertEquals(caso.valor, r.valor.valor, tolerancia, "$caso")
            is Resultado.Fallo -> assertTrue(noSuave && r.error is ErrorNumerico.NoConverge, "$caso: $r")
        }
    }
}
