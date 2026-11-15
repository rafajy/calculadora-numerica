package es.rafael.calcnumerica.core.common

import kotlin.test.Test
import kotlin.test.assertEquals

/** Fase 19G: la incertidumbre con 2 cifras significativas y el valor redondeado a la misma posición (JCGM 100:2008, §7.2.6). */
class RedondeoIncertidumbreTest {
    private fun r(x: Double, u: Double) = RedondeoIncertidumbre.redondear(x, u)

    @Test
    fun `dos cifras en la incertidumbre y el valor a la misma posicion`() {
        assertEquals(Redondeo("9.810", "0.020", null), r(9.81, 0.02))
        // JCGM 100:2008, §7.2.2: mₛ = 100,021 47 g con u = 0,35 mg
        assertEquals(Redondeo("100.02147", "0.00035", null), r(100.02147, 0.00035))
        // la incertidumbre se redondea y puede ganar una cifra: 0,0996 → 0,10
        assertEquals(Redondeo("1234.57", "0.10", null), r(1234.567, 0.0996))
        assertEquals(Redondeo("1234.6", "1.0", null), r(1234.567, 0.996))
        // una incertidumbre grande: las cifras del valor más allá de ella sobran
        assertEquals(Redondeo("1235", "56", null), r(1234.5, 56.0))
        assertEquals(Redondeo("0.0", "2.0", null), r(0.001, 2.0))
        assertEquals(Redondeo("-3.142", "0.011", null), r(-3.14159, 0.0111))
    }

    @Test
    fun `fuera de 1e-4 a 1e7 con exponente comun`() {
        // G = (6,674 30 ± 0,000 15)·10⁻¹¹ (CODATA 2018)
        assertEquals(Redondeo("6.67430", "0.00015", -11), r(6.6743e-11, 1.5e-15))
        assertEquals(Redondeo("2.998", "0.012", 8), r(2.998e8, 1.2e6))
        assertEquals(Redondeo("0.0", "1.5", -9), r(1e-11, 1.5e-9))
    }

    @Test
    fun `incertidumbre nula o no finita`() {
        assertEquals(Redondeo("2.5", "0", null), r(2.5, 0.0))
        assertEquals(Redondeo("0.1", "0", null), r(0.1, 0.0))
    }
}
