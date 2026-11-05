package es.rafael.calcnumerica.core.expr

import es.rafael.calcnumerica.core.common.Exacto
import es.rafael.calcnumerica.core.testutil.assertEnUlps
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

private fun r(n: Long, d: Long = 1) = Exacto.Racional(n, d)
private fun pi(n: Long, d: Long = 1) = Exacto.MultiploDePi(n, d)

class ExactoOpsTest {
    @Test
    fun `suma y resta de racionales y de multiplos de pi`() {
        assertEquals(r(5, 6), ExactoOps.sumar(r(1, 2), r(1, 3)))
        assertEquals(Exacto.CERO, ExactoOps.restar(r(1, 2), r(1, 2)))
        assertEquals(pi(5, 6), ExactoOps.sumar(pi(1, 2), pi(1, 3)))
        assertEquals(Exacto.CERO, ExactoOps.restar(pi(1, 4), pi(1, 4)), "π/4 − π/4 es el número 0")
        assertEquals(pi(1), ExactoOps.sumar(Exacto.CERO, pi(1)), "0 + π = π")
        assertEquals(pi(1), ExactoOps.sumar(pi(1), Exacto.CERO))
        assertNull(ExactoOps.sumar(r(1, 2), pi(1)), "1/2 + π no es ni racional ni múltiplo de π")
        assertNull(ExactoOps.sumar(null, r(1)))
        assertNull(ExactoOps.sumar(r(1), null))
    }

    @Test
    fun `negar`() {
        assertEquals(r(-3, 4), ExactoOps.negar(r(3, 4)))
        assertEquals(pi(-1, 6), ExactoOps.negar(pi(1, 6)))
        assertEquals(Exacto.CERO, ExactoOps.negar(Exacto.CERO))
        assertNull(ExactoOps.negar(null))
    }

    @Test
    fun `producto`() {
        assertEquals(r(1, 3), ExactoOps.multiplicar(r(1, 2), r(2, 3)))
        assertEquals(pi(1, 2), ExactoOps.multiplicar(r(1, 2), pi(1)))
        assertEquals(pi(2, 3), ExactoOps.multiplicar(pi(1), r(2, 3)))
        assertNull(ExactoOps.multiplicar(pi(1), pi(1)), "π² no es un múltiplo racional de π")
        assertEquals(Exacto.CERO, ExactoOps.multiplicar(Exacto.CERO, null), "0 por lo que sea es exactamente 0")
        assertEquals(Exacto.CERO, ExactoOps.multiplicar(null, Exacto.CERO))
        assertEquals(Exacto.CERO, ExactoOps.multiplicar(Exacto.CERO, pi(1)))
        assertNull(ExactoOps.multiplicar(null, r(2)))
    }

    @Test
    fun `division`() {
        assertEquals(r(3, 4), ExactoOps.dividir(r(1, 2), r(2, 3)))
        assertEquals(pi(1, 2), ExactoOps.dividir(pi(1), r(2)))
        assertEquals(Exacto.UNO, ExactoOps.dividir(pi(1), pi(1)), "π/π = 1")
        assertEquals(r(1, 3), ExactoOps.dividir(pi(1, 2), pi(3, 2)))
        assertNull(ExactoOps.dividir(r(1), pi(1)), "1/π no es racional")
        assertNull(ExactoOps.dividir(r(1), Exacto.CERO), "dividir entre cero")
        assertNull(ExactoOps.dividir(pi(1), Exacto.CERO))
        assertEquals(Exacto.CERO, ExactoOps.dividir(Exacto.CERO, pi(1)))
        assertNull(ExactoOps.dividir(null, r(2)))
    }

    @Test
    fun `potencia entera`() {
        assertEquals(r(8, 27), ExactoOps.potenciaEntera(r(2, 3), 3))
        assertEquals(r(9, 4), ExactoOps.potenciaEntera(r(2, 3), -2))
        assertEquals(Exacto.UNO, ExactoOps.potenciaEntera(r(5, 7), 0))
        assertEquals(Exacto.UNO, ExactoOps.potenciaEntera(Exacto.CERO, 0), "0^0 = 1")
        assertNull(ExactoOps.potenciaEntera(Exacto.CERO, -1))
        assertEquals(pi(1), ExactoOps.potenciaEntera(pi(1), 1))
        assertEquals(Exacto.UNO, ExactoOps.potenciaEntera(pi(1), 0))
        assertNull(ExactoOps.potenciaEntera(pi(1), 2))
        assertNull(ExactoOps.potenciaEntera(pi(1), -1))
        assertEquals(r(1L shl 62), ExactoOps.potenciaEntera(r(2), 62))
        assertNull(ExactoOps.potenciaEntera(r(2), 63), "2^63 desborda Long: se pierde la etiqueta, nunca el valor")
        assertNull(ExactoOps.potenciaEntera(r(10), 19))
        assertNull(ExactoOps.potenciaEntera(null, 2))
    }

    @Test
    fun `los desbordamientos de Long pierden la etiqueta`() {
        assertNull(ExactoOps.sumar(r(Long.MAX_VALUE), r(1)))
        assertNull(ExactoOps.multiplicar(r(Long.MAX_VALUE / 2 + 1), r(2)))
        assertNull(ExactoOps.sumar(r(1, Long.MAX_VALUE), r(1, Long.MAX_VALUE - 1)))
    }

    @Test
    fun `literales decimales a racional exacto`() {
        val casos = mapOf(
            "0.5" to r(1, 2), "0.1" to r(1, 10), "1e3" to r(1000), "2E2" to r(200), ".5" to r(1, 2), "5." to r(5),
            "1e-3" to r(1, 1000), "1.5e-3" to r(3, 2000), "007" to r(7), "1e-18" to r(1, 1_000_000_000_000_000_000L),
            "1.5707963267948966" to r(7853981633974483L, 5_000_000_000_000_000L), "0.0" to Exacto.CERO, "1e0" to Exacto.UNO,
            "9223372036854775807" to r(Long.MAX_VALUE),
        )
        for ((t, e) in casos) assertEquals(e, ExactoOps.deTexto(t), t)
    }

    @Test
    fun `literales que no caben en Long no tienen etiqueta`() {
        for (t in listOf("1e19", "1e-19", "1e300", "12345678901234567890", "0.000000000000000000001", "9223372036854775808", "1e999999999", "no es un numero")) {
            assertNull(ExactoOps.deTexto(t), t)
        }
    }

    @Test
    fun `el valor de un racional es el double mas cercano`() {
        assertEquals(0.5, ExactoOps.valor(r(1, 2)))
        assertEquals(0.1, ExactoOps.valor(r(1, 10)))
        assertEquals(1.0 / 3.0, ExactoOps.valor(r(1, 3)))
        assertEquals(-7.0, ExactoOps.valor(r(-7)))
        // el numerador no cabe exacto en un double: se calcula con BigDecimal y un solo redondeo
        assertEquals(0.7853981633974483, ExactoOps.valor(r(7853981633974483L, 10_000_000_000_000_000L)))
    }

    @Test
    fun `el valor de un multiplo de pi sale del pi de 50 digitos con un solo redondeo (mpmath)`() {
        val referencias = listOf(
            pi(1) to 3.141592653589793, pi(1, 2) to 1.5707963267948966, pi(1, 3) to 1.0471975511965979,
            pi(1, 4) to 0.7853981633974483, pi(1, 6) to 0.5235987755982989, pi(2, 3) to 2.0943951023931957,
            pi(5, 12) to 1.3089969389957472, pi(3, 4) to 2.356194490192345, pi(11, 12) to 2.879793265790644,
            pi(-1, 6) to -0.5235987755982989, pi(7) to 21.991148575128552, pi(1, 180) to 0.017453292519943295,
            pi(1, 1_000_000_007) to 3.141592631598645e-09,
        )
        for ((e, v) in referencias) assertEnUlps(v, ExactoOps.valor(e), 0, mensaje = e.aTexto())
    }
}
