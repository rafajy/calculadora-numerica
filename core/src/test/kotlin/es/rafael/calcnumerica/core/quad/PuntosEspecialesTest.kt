package es.rafael.calcnumerica.core.quad

import es.rafael.calcnumerica.core.plataforma.toDouble
import java.lang.Math
import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.roots.FuncionEscalar
import org.junit.Test
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

private fun ctx() = ContextoLimitado(Limites.Predeterminados)
private fun f(c: (Double) -> Double) = FuncionEscalar { c(it) }

/** SPEC §6: puntos especiales que dividen el intervalo (esquinas, saltos y singularidades interiores). */
class PuntosEspecialesTest {
    private fun pe(m: MetodoId, g: FuncionEscalar, a: Double, b: Double, puntos: DoubleArray, p: ParametrosIntegral = ParametrosIntegral(), n: Int = 8) =
        PuntosEspeciales.integrar(m, g, a, b, puntos, p, n, ctx())

    @Test
    fun `floor(x) en 0 a 3 con los saltos 1 y 2 vale 3 exacto`() {
        // con reglas abiertas: las cerradas verían en cada salto el valor de un solo lado
        for (m in listOf(MetodoId.INTEG_GK_ADAPTATIVO, MetodoId.INTEG_GK_GLOBAL, MetodoId.INTEG_TANH_SINH, MetodoId.INTEG_PUNTO_MEDIO, MetodoId.INTEG_GAUSS_LEGENDRE5)) {
            val e = assertIs<Resultado.Exito<Integral>>(pe(m, f { floor(it) }, 0.0, 3.0, doubleArrayOf(1.0, 2.0)), m.name)
            assertEquals(3.0, e.valor.valor, 1e-12, m.name)
            assertEquals(m, e.metodo)
        }
    }

    @Test
    fun `una regla cerrada ve en un salto el valor de un solo lado y no converge o da otro valor`() {
        val r = pe(MetodoId.INTEG_SIMPSON_ADAPTATIVO, f { floor(it) }, 0.0, 3.0, doubleArrayOf(1.0, 2.0))
        assertTrue(r is Resultado.Fallo || abs((r as Resultado.Exito).valor.valor - 3.0) > 1e-6, "$r")
    }

    @Test
    fun `los puntos ahorran evaluaciones donde hay una esquina`() {
        val g = f { abs(it - 0.3) + abs(it - 0.7) }
        val con = assertIs<Resultado.Exito<Integral>>(pe(MetodoId.INTEG_GK_GLOBAL, g, 0.0, 1.0, doubleArrayOf(0.3, 0.7)))
        val sin = assertIs<Resultado.Exito<Integral>>(GaussKronrodGlobal.integrar(g, 0.0, 1.0, ParametrosIntegral(), ctx()))
        assertEquals(0.58, con.valor.valor, 1e-14) // ∫₀¹|x − 0,3| = ∫₀¹|x − 0,7| = (0,09 + 0,49)/2 = 0,29
        assertEquals(sin.valor.valor, con.valor.valor, 1e-10)
        assertTrue(con.evaluaciones < sin.evaluaciones, "con puntos ${con.evaluaciones}, sin ${sin.evaluaciones}")
    }

    @Test
    fun `una singularidad en el interior se resuelve con tanh-sinh partiendo en ella`() {
        // ∫_{-1}^{1} 1/√|x| dx = 4: tanh-sinh sin partir evalúa en 0 (el punto medio) y falla
        val sinPartir = pe(MetodoId.INTEG_TANH_SINH, f { 1 / sqrt(abs(it)) }, -1.0, 1.0, DoubleArray(0))
        assertIs<ErrorNumerico.FuncionNoDefinida>(assertIs<Resultado.Fallo>(sinPartir).error)
        val e = assertIs<Resultado.Exito<Integral>>(pe(MetodoId.INTEG_TANH_SINH, f { 1 / sqrt(abs(it)) }, -1.0, 1.0, doubleArrayOf(0.0)))
        assertEquals(4.0, e.valor.valor, 1e-12)
    }

    @Test
    fun `un salto, sign(x) en -1 a 2 con el punto 0 vale 1`() {
        val e = assertIs<Resultado.Exito<Integral>>(pe(MetodoId.INTEG_GK_ADAPTATIVO, f { sign(it) }, -1.0, 2.0, doubleArrayOf(0.0)))
        assertEquals(1.0, e.valor.valor, 1e-12)
    }

    @Test
    fun `cumple el contrato comun con una fila por tramo, la particion y la comprobacion de todos`() {
        val e = assertIs<Resultado.Exito<Integral>>(pe(MetodoId.INTEG_GK_GLOBAL, f { sin(it) }, 0.0, 6.0, doubleArrayOf(3.0, 1.0, 3.0)))
        assertEquals(listOf("a", "b", "integral", "error", "evaluaciones"), e.traza!!.columnas)
        assertEquals(3, e.traza.filas.size, "los puntos se ordenan y se quitan los repetidos: tramos [0,1], [1,3] y [3,6]")
        assertEquals(1.0, e.traza.filas[0][1])
        assertEquals(3.0, e.traza.filas[1][1])
        assertEquals(1 - Math.cos(6.0), e.valor.valor, 1e-11)
        assertTrue(e.comprobacion!!.superada)
        val b = e.valor.bordes
        assertTrue(b.first() == 0.0 && b.last() == 6.0 && b.toList().contains(1.0) && b.toList().contains(3.0), b.toList().toString())
        assertTrue(abs(e.valor.valor - (1 - Math.cos(6.0))) <= 20 * e.errorEstimado!!.absoluto!! + 1e-13)
        assertTrue(e.traza.filas.sumOf { it[4] } in 1.0..e.evaluaciones.toDouble(), "las evaluaciones por tramo suman a lo más el total")
    }

    @Test
    fun `con las reglas compuestas cada tramo usa n subintervalos`() {
        val e = assertIs<Resultado.Exito<Integral>>(pe(MetodoId.INTEG_GAUSS_LEGENDRE5, f { it * it }, 0.0, 2.0, doubleArrayOf(1.0), n = 1))
        assertEquals(8.0 / 3, e.valor.valor, 1e-14)
        assertIs<ErrorNumerico.ParametroInvalido>(assertIs<Resultado.Fallo>(pe(MetodoId.INTEG_SIMPSON_13, f { it }, 0.0, 2.0, doubleArrayOf(1.0), n = 3)).error)
    }

    @Test
    fun `los limites al reves cambian el signo`() {
        val g = f { floor(it) }
        assertEquals(-3.0, assertIs<Resultado.Exito<Integral>>(pe(MetodoId.INTEG_GK_ADAPTATIVO, g, 3.0, 0.0, doubleArrayOf(1.0, 2.0))).valor.valor, 1e-12)
    }

    @Test
    fun `sin puntos es el metodo normal y valida los puntos`() {
        val g = f { sin(it) }
        assertEquals(2.0, assertIs<Resultado.Exito<Integral>>(pe(MetodoId.INTEG_GK_ADAPTATIVO, g, 0.0, Math.PI, DoubleArray(0))).valor.valor, 1e-12)
        for (puntos in listOf(doubleArrayOf(-1.0), doubleArrayOf(0.0), doubleArrayOf(Math.PI), doubleArrayOf(4.0), doubleArrayOf(Double.NaN), doubleArrayOf(Double.POSITIVE_INFINITY), doubleArrayOf(1.0, Double.NaN))) {
            val error = assertIs<ErrorNumerico.ParametroInvalido>(assertIs<Resultado.Fallo>(pe(MetodoId.INTEG_GK_ADAPTATIVO, g, 0.0, Math.PI, puntos)).error, puntos.toList().toString())
            assertTrue("puntos" in error.parametro)
        }
        for (m in listOf(MetodoId.INTEG_INFINITOS, MetodoId.INTEG_FILON, MetodoId.INTEG_VALOR_PRINCIPAL, MetodoId.INTEG_ACUMULADA)) {
            assertIs<ErrorNumerico.ParametroInvalido>(assertIs<Resultado.Fallo>(pe(m, g, 0.0, 1.0, doubleArrayOf(0.5))).error, m.name)
        }
    }

    @Test
    fun `si un tramo no converge el fallo dice cual`() {
        val r = pe(MetodoId.INTEG_GK_GLOBAL, f { Math.cos(1 / (it + 1e-9)) }, 0.0, 2.0, doubleArrayOf(1.0), ParametrosIntegral(maxSubdivisiones = 5))
        val fallo = assertIs<Resultado.Fallo>(r)
        val e = assertIs<ErrorNumerico.NoConverge>(fallo.error)
        assertTrue("tramo" in (e.detalle ?: ""), e.detalle)
    }

    @Test
    fun `da lo mismo con f multiplicada por 1e-8 y por 1e8`() {
        for (k in listOf(1e-8, 1e8)) assertEquals(3.0 * k, assertIs<Resultado.Exito<Integral>>(pe(MetodoId.INTEG_GK_ADAPTATIVO, f { k * floor(it) }, 0.0, 3.0, doubleArrayOf(1.0, 2.0))).valor.valor, abs(k) * 1e-12, "k=$k")
    }
}
