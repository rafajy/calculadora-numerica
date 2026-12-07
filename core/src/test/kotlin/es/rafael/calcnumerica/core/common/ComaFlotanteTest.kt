package es.rafael.calcnumerica.core.common

import java.lang.Math
import es.rafael.calcnumerica.core.expr.Analizado
import es.rafael.calcnumerica.core.expr.CompiladorReal
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.core.expr.Interprete
import es.rafael.calcnumerica.core.plot.GraficosComaFlotante
import es.rafael.calcnumerica.core.roots.FuncionEscalar
import java.math.BigDecimal
import kotlin.math.cos
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Fase 21D: laboratorio de coma flotante. Referencias del plan: 0.1 = 0x3FB999999999999A = 0,1000000000000000055511151231257827021181583404541015625;
 * ulp(1) = 2⁻⁵²; 1 − cos(1e-8) = 0 y 2·sin²(5e-9) = 5e-17; 10⁶ veces 0.1 da 100000,00000133288 sumado de forma ingenua y 100000 compensada.
 */
class ComaFlotanteTest {
    private val ctx get() = ContextoLimitado(Limites.Predeterminados)

    @Test
    fun `0,1 es 0x3FB999999999999A y su decimal exacto`() {
        val a = ComaFlotante.anatomia(0.1)
        assertEquals("0x3FB999999999999A", a.hexadecimal)
        assertEquals("0.1000000000000000055511151231257827021181583404541015625", a.decimalExacto)
        assertEquals(0, a.signo)
        assertEquals(1019, a.campoExponente)
        assertEquals(-4, a.exponente)
        assertEquals(0x999999999999AL, a.fraccion)
        assertEquals(ClaseDouble.NORMAL, a.clase)
        assertEquals("0011111110111001100110011001100110011001100110011001100110011010", a.binario)
        assertEquals(0.1, ComaFlotante.deHex("0x3FB999999999999A"))
        assertEquals(0.1, ComaFlotante.deHex("3fb9 9999 9999 999a"))
        assertNull(ComaFlotante.deHex("0x3FB9"))
        assertNull(ComaFlotante.deHex("0xZZB999999999999A"))
    }

    @Test
    fun `casos limite - MIN_VALUE, MAX_VALUE, menos cero, infinitos, NaN y el menor normal`() {
        val min = ComaFlotante.anatomia(Double.MIN_VALUE)
        assertEquals(ClaseDouble.SUBNORMAL, min.clase)
        assertEquals("0x0000000000000001", min.hexadecimal)
        assertEquals(-1022, min.exponente)
        // 2⁻¹⁰⁷⁴ calculado aparte, como división exacta en decimal
        assertEquals(BigDecimal.ONE.divide(BigDecimal(2).pow(1074)).toPlainString(), min.decimalExacto)
        assertEquals(Double.MIN_VALUE, ComaFlotante.ulp(0.0))
        val max = ComaFlotante.anatomia(Double.MAX_VALUE)
        assertEquals("0x7FEFFFFFFFFFFFFF", max.hexadecimal)
        assertEquals(1023, max.exponente)
        // (2⁵³ − 1)·2⁹⁷¹, con enteros
        assertEquals(java.math.BigInteger.ONE.shiftLeft(53).subtract(java.math.BigInteger.ONE).shiftLeft(971).toString(), max.decimalExacto)
        assertEquals(Double.POSITIVE_INFINITY, ComaFlotante.siguiente(Double.MAX_VALUE))
        val menosCero = ComaFlotante.anatomia(-0.0)
        assertEquals("0x8000000000000000", menosCero.hexadecimal)
        assertEquals(1, menosCero.signo)
        assertEquals(ClaseDouble.CERO, menosCero.clase)
        assertNull(menosCero.exponente)
        assertEquals("-0", menosCero.decimalExacto)
        assertEquals(ClaseDouble.INFINITO, ComaFlotante.anatomia(Double.NEGATIVE_INFINITY).clase)
        assertEquals(ClaseDouble.NAN, ComaFlotante.anatomia(Double.NaN).clase)
        assertNull(ComaFlotante.anatomia(Double.NaN).decimalExacto)
        // el menor normal es 2⁻¹⁰²²; el anterior ya es subnormal
        val minNormal = java.lang.Double.MIN_NORMAL
        assertEquals(ClaseDouble.NORMAL, ComaFlotante.anatomia(minNormal).clase)
        assertEquals(ClaseDouble.SUBNORMAL, ComaFlotante.anatomia(ComaFlotante.anterior(minNormal)).clase)
        assertEquals(-Double.MIN_VALUE, ComaFlotante.anterior(0.0))
        assertEquals(-Double.MIN_VALUE, ComaFlotante.anterior(-0.0))
    }

    @Test
    fun `ulp, vecinos y distancia en ulps a todas las escalas`() {
        assertEquals(2.220446049250313E-16, ComaFlotante.ulp(1.0))
        assertEquals(1.0 + 2.220446049250313E-16, ComaFlotante.siguiente(1.0))
        assertEquals(1.0 - 1.1102230246251565E-16, ComaFlotante.anterior(1.0))
        assertEquals(1L, ComaFlotante.distanciaUlps(0.3, 0.1 + 0.2))
        assertEquals(0L, ComaFlotante.distanciaUlps(-0.0, 0.0))
        assertEquals(2L, ComaFlotante.distanciaUlps(-Double.MIN_VALUE, Double.MIN_VALUE))
        assertNull(ComaFlotante.distanciaUlps(1.0, Double.NaN))
        // escala: el ulp relativo está entre 2⁻⁵³ y 2⁻⁵² para todo normal, de 1e-300 a 1e300
        var x = 1e-300
        while (x < 1e300) {
            val r = ComaFlotante.ulp(x) / x
            assertTrue(r > 1.1102230246251565E-16 && r <= 2.220446049250313E-16, "ulp relativo de $x: $r")
            assertEquals(1L, ComaFlotante.distanciaUlps(x, ComaFlotante.siguiente(x)))
            assertEquals(-1L, ComaFlotante.distanciaUlps(x, ComaFlotante.anterior(x)))
            x *= 7.3
        }
        // los subnormales tienen todos el mismo ulp, 2⁻¹⁰⁷⁴
        assertEquals(Double.MIN_VALUE, ComaFlotante.ulp(1e-310))
    }

    @Test
    fun `suma de 10 a la 6 veces 0,1 - ingenua, Kahan, Neumaier y exacta`() {
        val s = ComaFlotante.sumar({ 0.1 }, 1_000_000, ctx)
        assertEquals(100000.00000133288, s.ingenua)
        assertEquals(100000.0, s.kahan)
        assertEquals(100000.0, s.neumaier)
        assertEquals(0, BigDecimal("100000.0000000000055511151231257827021181583404541015625").compareTo(s.exacta), "${s.exacta}")
        assertEquals(100000.0, s.exactaRedondeada)
        assertTrue(s.error(s.ingenua) > 1e-11 && s.error(s.ingenua) < 2e-11, "${s.error(s.ingenua)}")
        assertTrue(s.error(s.neumaier) < ComaFlotante.U, "${s.error(s.neumaier)}") // el double más cercano a la exacta: error < u
        // Kahan falla donde Neumaier no: 1 + 1e100 + 1 − 1e100 = 2
        val t = doubleArrayOf(1.0, 1e100, 1.0, -1e100)
        val k = ComaFlotante.sumar({ t[(it - 1).toInt()] }, 4, ctx)
        assertEquals(0.0, k.ingenua)
        assertEquals(0.0, k.kahan)
        assertEquals(2.0, k.neumaier)
        assertEquals(0, BigDecimal(2).compareTo(k.exacta))
    }

    @Test
    fun `cancelacion - 1 menos cos(1e-8) es 0 y 2 sin cuadrado de 5e-9 es 5e-17`() {
        assertEquals(0.0, 1.0 - cos(1e-8))
        assertEquals(5e-17, 2 * sin(5e-9) * sin(5e-9), 1e-32)
        val f1 = FuncionEscalar { x -> 1 - cos(x) }
        val f2 = FuncionEscalar { x -> 2 * sin(x / 2) * sin(x / 2) }
        val ref = FuncionEscalar { x -> x * x / 2 - x * x * x * x / 24 }
        val xs = ComaFlotante.barridoLogaritmico(1e-10, 1e-2, 41)
        assertEquals(1e-10, xs.first())
        assertEquals(1e-2, xs.last())
        val filas = ComaFlotante.comparar(f1, f2, ref, xs, ctx)
        val pequeno = filas.first()
        assertEquals(1.0, pequeno.error1) // 1 − cos(1e-10) = 0: el 100 % del valor se pierde
        assertTrue(pequeno.error2 < 1e-15)
        // con x = 1e-4 la fórmula ingenua pierde unas 8 cifras; la reescrita, ninguna
        val medio = ComaFlotante.comparar(f1, f2, ref, doubleArrayOf(1e-4), ctx).single()
        assertTrue(medio.error1 > 1e-10 && medio.error1 < 1e-7, "${medio.error1}")
        assertTrue(medio.error2 < 1e-15, "${medio.error2}")
        val escena = assertNotNull(GraficosComaFlotante.errores(filas, logaritmicaX = true))
        assertEquals(3, escena.primitivas.size)
    }

    @Test
    fun `condicion kappa = x f prima entre f, con la derivada de la 4A`() {
        // exp: κ = |x|; ln cerca de 1: κ = 1/|ln x| enorme; 1 − cos x cerca de 0: κ ≈ 2 (bien condicionada: la culpa es del algoritmo)
        assertEquals(3.0, ComaFlotante.condicion({ Math.exp(it) }, 3.0, ctx)!!, 1e-8)
        assertEquals(1.0 / Math.log(1.0001), ComaFlotante.condicion({ Math.log(it) }, 1.0001, ctx)!!, 1e-6 * 10001)
        assertEquals(2.0, ComaFlotante.condicion({ 2 * sin(it / 2) * sin(it / 2) }, 1e-3, ctx)!!, 1e-6)
        assertNull(ComaFlotante.condicion({ it - 1 }, 1.0, ctx), "f(x) = 0")
        // escala: κ de x² es 2 en 1e-8 y en 1e8
        assertEquals(2.0, ComaFlotante.condicion({ it * it }, 1e-8, ctx)!!, 1e-8)
        assertEquals(2.0, ComaFlotante.condicion({ it * it }, 1e8, ctx)!!, 1e-8)
    }

    @Test
    fun `ulp, nextup y nextdown en el lenguaje y compiladas`() {
        val i = Interprete()
        fun v(t: String) = (assertIs<Resultado.Exito<Valor>>(i.ejecutar(t)).valor as Valor.Escalar).valor
        assertEquals(2.220446049250313E-16, v("ulp(1)"))
        assertEquals(1.0000000000000002, v("nextup(1)"))
        assertEquals(0.9999999999999999, v("nextdown(1)"))
        assertEquals(0.30000000000000004, v("nextup(0.3)"))
        assertContains(assertIs<Resultado.Fallo>(i.ejecutar("nextup(1.7976931348623157e308)")).error.mensaje, "")
        val f = (CompiladorReal.compilar("ulp(x)/x", listOf("x"), Contexto()) as Analizado.Ok).valor
        assertEquals(2.220446049250313E-16, f.evaluar(1.0))
        assertTrue((CompiladorReal.compilar("nextup(x)", listOf("x"), Contexto()) as Analizado.Ok).valor.evaluar(Double.MAX_VALUE).isNaN())
    }
}
