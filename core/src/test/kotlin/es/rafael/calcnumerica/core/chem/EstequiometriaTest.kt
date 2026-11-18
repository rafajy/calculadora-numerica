package es.rafael.calcnumerica.core.chem

import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.Limites
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * Fase 21I: estequiometría. Referencias del plan: C₃H₈ + 5 O₂ → 3 CO₂ + 4 H₂O; 4 Fe + 3 O₂ → 2 Fe₂O₃; 2 KMnO₄ + 16 HCl → 2 KCl + 2 MnCl₂ + 8 H₂O + 5 Cl₂;
 * M(H₂O) = 18,015 g/mol; H₂ + O₂ + H₂O₂ + H₂O tiene un núcleo de dimensión 2, sin ajuste único.
 */
class EstequiometriaTest {
    private val ctx get() = ContextoLimitado(Limites.Predeterminados)
    private fun ajustar(t: String) = AjusteReaccion.ajustar(Reaccion.leer(t), ctx)

    @Test
    fun `formulas con parentesis, corchetes, hidratos y cargas`() {
        assertEquals(mapOf("H" to 2, "O" to 1), Formula.leer("H2O").atomos)
        assertEquals(mapOf("Ca" to 3, "P" to 2, "O" to 8), Formula.leer("Ca3(PO4)2").atomos)
        assertEquals(mapOf("K" to 4, "Fe" to 1, "C" to 6, "N" to 6), Formula.leer("K4[Fe(CN)6]").atomos)
        val hidrato = mapOf("Cu" to 1, "S" to 1, "O" to 9, "H" to 10)
        assertEquals(hidrato, Formula.leer("CuSO4·5H2O").atomos)
        assertEquals(hidrato, Formula.leer("CuSO4*5H2O").atomos)
        assertEquals(3, Formula.leer("Fe+3").carga)
        assertEquals(-2, Formula.leer("SO4-2").carga)
        assertEquals(-1, Formula.leer("e-").carga)
        assertTrue(Formula.leer("e-").atomos.isEmpty())
        assertEquals(1, Formula.leer("NH4+").carga)
    }

    @Test
    fun `formulas mal escritas dicen donde y que elementos no existen`() {
        val e1 = assertFailsWith<FormulaInvalida> { Formula.leer("H2O)") }
        assertEquals(3, e1.posicion)
        val e2 = assertFailsWith<FormulaInvalida> { Formula.leer("Ca3(PO4") }
        assertTrue("paréntesis" in e2.message!!)
        val e3 = assertFailsWith<FormulaInvalida> { Formula.leer("Xx2O") }
        assertEquals(0, e3.posicion)
        assertTrue("Xx" in e3.message!!)
        assertFailsWith<FormulaInvalida> { Formula.leer("h2o") } // los símbolos empiezan en mayúscula
        assertFailsWith<FormulaInvalida> { Formula.leer("") }
    }

    @Test
    fun `masas molares con los pesos atomicos de IUPAC`() {
        assertEquals(18.015, Formula.leer("H2O").masaMolar, 1e-9)
        assertEquals(44.097, Formula.leer("C3H8").masaMolar, 1e-9) // 3·12,011 + 8·1,008
        assertEquals(249.677, Formula.leer("CuSO4·5H2O").masaMolar, 1e-3)
        assertEquals(103, TablaPeriodica.elementos.size)
        assertEquals(1.008, TablaPeriodica.masa("H"))
        assertEquals(12.011, TablaPeriodica.masa("C"))
        assertEquals(262.0, TablaPeriodica.masa("Lr"))
    }

    @Test
    fun `los ajustes del plan`() {
        assertEquals("C3H8 + 5 O2 → 3 CO2 + 4 H2O", ajustar("C3H8 + O2 -> CO2 + H2O").texto())
        assertEquals("4 Fe + 3 O2 → 2 Fe2O3", ajustar("Fe + O2 = Fe2O3").texto())
        assertEquals("2 KMnO4 + 16 HCl → 2 KCl + 2 MnCl2 + 8 H2O + 5 Cl2", ajustar("KMnO4 + HCl → KCl + MnCl2 + H2O + Cl2").texto())
        // con cargas: la carga se ajusta como un elemento más
        assertEquals("Fe+3 + e- → Fe+2", ajustar("Fe+3 + e- -> Fe+2").texto())
        assertEquals("2 MnO4- + 5 C2O4-2 + 16 H+ → 2 Mn+2 + 10 CO2 + 8 H2O", ajustar("MnO4- + C2O4-2 + H+ -> Mn+2 + CO2 + H2O").texto())
    }

    @Test
    fun `sin ajuste unico o imposible lo dice`() {
        val dos = assertFailsWith<SinAjusteUnico> { ajustar("H2 + O2 -> H2O2 + H2O") }
        assertEquals(2, dos.dimension)
        assertFailsWith<ReaccionImposible> { ajustar("H2 -> O2") }
        assertFailsWith<ReaccionImposible> { ajustar("NaCl -> Na + Cl2 + O2") } // el O2 tendría coeficiente 0
        assertFailsWith<FormulaInvalida> { Reaccion.leer("H2 + O2") } // sin flecha
        assertFailsWith<FormulaInvalida> { Reaccion.leer("2 H2 + O2 -> H2O") } // los coeficientes se calculan
    }

    @Test
    fun `reactivo limitante, rendimiento y la tabla de moles y gramos`() {
        val r = ajustar("C3H8 + O2 -> CO2 + H2O")
        // 44,097 g de propano (1 mol) y 127,992 g de O2 (4 mol < 5): limita el O2
        val e = Estequiometria.calcular(r, listOf(Cantidad.Gramos(44.097), Cantidad.Gramos(127.992)), rendimiento = 1.0)
        assertEquals(1, e.limitante)
        assertEquals(0.8, e.avance, 1e-12)
        assertEquals(0.2, e.filas[0].molesFinales, 1e-12) // sobra propano
        assertEquals(0.0, e.filas[1].molesFinales, 1e-12)
        assertEquals(2.4, e.filas[2].molesFinales, 1e-12) // 3·0,8 de CO2
        assertEquals(3.2 * 18.015, e.filas[3].gramosFinales, 1e-9)
        // con un rendimiento del 80 %
        val r80 = Estequiometria.calcular(r, listOf(Cantidad.Moles(1.0), Cantidad.Moles(10.0)), rendimiento = 0.8)
        assertEquals(0, r80.limitante)
        assertEquals(2.4, r80.filas[2].molesFinales, 1e-12)
        // escala: 1e-8 y 1e8 moles
        for (s in doubleArrayOf(1e-8, 1e8)) assertEquals(3 * s, Estequiometria.calcular(r, listOf(Cantidad.Moles(s), Cantidad.Moles(10 * s)), 1.0).filas[2].molesFinales, 1e-12 * s)
        assertIs<IllegalArgumentException>(assertFailsWith<IllegalArgumentException> { Estequiometria.calcular(r, listOf(Cantidad.Moles(1.0)), 1.0) })
    }
}
