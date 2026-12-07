package es.rafael.calcnumerica.core.testutil

import java.lang.Math
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/** Las utilidades de prueba también se prueban: un `assertCercano` laxo daría falsa confianza a todo lo demás. */
class AproximadoTest {
    @Test
    fun `tolerancia relativa a la escala de los datos`() {
        assertCercano(1e8, 1e8 * (1 + 1e-12), tolRel = 1e-11)
        assertCercano(1e-8, 1e-8 * (1 + 1e-12), tolRel = 1e-11)
        assertFailsWith<AssertionError> { assertCercano(1e8, 1e8 * (1 + 1e-9), tolRel = 1e-11) }
        assertFailsWith<AssertionError> { assertCercano(1e-8, 1e-8 * (1 + 1e-9), tolRel = 1e-11) }
    }

    @Test
    fun `esperado cero exige tolerancia absoluta`() {
        assertFailsWith<AssertionError> { assertCercano(0.0, 1e-300, tolRel = 1e-3) }
        assertCercano(0.0, 1e-300, tolRel = 1e-3, tolAbs = 1e-12)
        assertCercano(0.0, 0.0, tolRel = 1e-3)
    }

    @Test
    fun `NaN nunca es cercano ni a otro NaN y los infinitos solo a si mismos`() {
        assertFailsWith<AssertionError> { assertCercano(Double.NaN, Double.NaN, tolRel = 1.0, tolAbs = 1.0) }
        assertFailsWith<AssertionError> { assertCercano(1.0, Double.NaN, tolRel = 1.0, tolAbs = 1.0) }
        assertCercano(Double.POSITIVE_INFINITY, Double.POSITIVE_INFINITY, tolRel = 1e-9)
        assertFailsWith<AssertionError> { assertCercano(Double.POSITIVE_INFINITY, Double.MAX_VALUE, tolRel = 1e-9) }
    }

    @Test
    fun `ulps`() {
        val x = 0.8414709848078965
        assertEnUlps(x, x, 0)
        assertEnUlps(x, Math.nextUp(x), 1)
        assertFailsWith<AssertionError> { assertEnUlps(x, Math.nextUp(Math.nextUp(x)), 1) }
        assertFailsWith<AssertionError> { assertEnUlps(x, Double.NaN, 100) }
    }

    @Test
    fun `paraCadaEscala recorre 1e-8, 1 y 1e8 e indica la escala que falla`() {
        val vistas = mutableListOf<Double>()
        CasosDeEscala.paraCadaEscala { vistas += it }
        assertEquals(listOf(1e-8, 1.0, 1e8), vistas)
        val e = assertFailsWith<AssertionError> {
            CasosDeEscala.paraCadaEscala { s -> if (s > 1.0) throw AssertionError("boom") }
        }
        assertTrue("1.0E8" in e.message!!, e.message)
    }
}
