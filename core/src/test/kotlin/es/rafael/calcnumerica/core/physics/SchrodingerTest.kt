package es.rafael.calcnumerica.core.physics

import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.testutil.ReferenciasEspectrales
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * Fase 23C (F01): −(ħ²/2m)ψ″ + V(x)ψ = Eψ sobre Sturm–Liouville (23B). Validación del fichero: pozo infinito Eₙ = n²π²ħ²/(2mL²); oscilador Eₙ = ħω(n + ½);
 * la energía mejora al reducir h. Más: el pozo finito y el triangular (mpmath), Morse (forma cerrada), unidades del electrón (nm, eV) y el aviso de
 * dominio demasiado pequeño.
 */
class SchrodingerTest {
    private fun exito(r: Resultado<EstadosSchrodinger>) = assertIs<Resultado.Exito<EstadosSchrodinger>>(r, r.toString())
    private fun resolver(v: (Double) -> Double, a: Double, b: Double, n: Int = 400, k: Int = 4, masa: Double = 1.0, unidades: UnidadesSchrodinger = UnidadesSchrodinger.ADIMENSIONALES, paredA: Boolean = false, paredB: Boolean = false) =
        Schrodinger.resolver(ProblemaSchrodinger(v, masa, unidades, a, b, paredA, paredB), n, k)

    @Test
    fun `pozo infinito - n cuadrado pi cuadrado hbar cuadrado entre 2 m L cuadrado, con n menos 1 nodos y normalizada`() {
        val r = exito(resolver({ 0.0 }, 0.0, 2.0, n = 800, paredA = true, paredB = true, masa = 3.0))
        assertEquals(MetodoId.SCHRODINGER_1D, r.metodo)
        val e = r.valor
        for (n in 1..4) {
            val exacto = n * n * PI * PI / (2 * 3.0 * 4.0)
            // error O(h²): (kh)²/12 ≤ 2e-5 con N = 800 para n ≤ 4; el extrapolado, mucho mejor
            assertEquals(exacto, e.energias[n - 1], 1e-4 * exacto)
            assertEquals(exacto, e.extrapolados[n - 1], 1e-8 * exacto)
            assertEquals(n - 1, e.nodos[n - 1])
            // ∫ ψ² = 1 (trapecio)
            val psi = e.funciones[n - 1]
            var s = 0.0
            for (i in 1 until e.x.size) s += 0.5 * (psi[i] * psi[i] + psi[i - 1] * psi[i - 1]) * (e.x[i] - e.x[i - 1])
            assertEquals(1.0, s, 1e-12)
        }
        assertTrue(r.avisos.none { "dominio" in it.mensaje }, "con paredes no se avisa del dominio: ${r.avisos}")
        assertTrue(e.ortogonalidad < 1e-12)
    }

    @Test
    fun `oscilador armonico - n mas un medio y la energia mejora al reducir h`() {
        val e = exito(resolver({ x -> 0.5 * x * x }, -10.0, 10.0, n = 1600, k = 5)).valor
        for (n in 0..4) assertEquals(n + 0.5, e.energias[n], 1e-4 * (n + 0.5))
        // al reducir h el error baja (orden 2): N = 100, 200, 400
        val errores = listOf(100, 200, 400).map { nn -> abs(exito(resolver({ x -> 0.5 * x * x }, -10.0, 10.0, n = nn, k = 1)).valor.energias[0] - 0.5) }
        assertTrue(errores[0] > 3 * errores[1] && errores[1] > 3 * errores[2], errores.toString())
        // ω = 2: Eₙ = 2(n + ½) (V = ω²x²/2)
        val w2 = exito(resolver({ x -> 2.0 * x * x }, -8.0, 8.0, n = 1600, k = 3)).valor
        for (n in 0..2) {
            assertEquals(2 * (n + 0.5), w2.energias[n], 1e-4 * 2 * (n + 0.5))
            assertEquals(2 * (n + 0.5), w2.extrapolados[n], 1e-7 * 2 * (n + 0.5))
        }
    }

    @Test
    fun `pozo finito y triangular frente a mpmath, y Morse frente a su forma cerrada`() {
        val pf = exito(resolver({ x -> if (abs(x) < 1) 0.0 else 10.0 }, -6.0, 6.0, n = 2400, k = 3)).valor
        for (i in 0 until 3) {
            val ref = ReferenciasEspectrales.POZO_FINITO[i]
            val real = abs(pf.energias[i] - ref)
            assertTrue(real < 2e-3 * ref, "pozo finito E${i + 1} = ${pf.energias[i]} frente a $ref")
            assertTrue(real <= 3 * pf.errores[i], "E${i + 1}: real $real, estimado ${pf.errores[i]}")
        }
        val tri = exito(resolver({ x -> x }, 0.0, 20.0, n = 1600, k = 4, paredA = true)).valor
        for (i in 0 until 4) {
            assertEquals(ReferenciasEspectrales.TRIANGULAR[i], tri.energias[i], 5e-5 * ReferenciasEspectrales.TRIANGULAR[i])
            assertEquals(ReferenciasEspectrales.TRIANGULAR[i], tri.extrapolados[i], 1e-8 * ReferenciasEspectrales.TRIANGULAR[i])
        }
        // Morse D(1 − e^(−αx))², D = 10, α = 1: Eₙ = α√(2D)(n + ½) − α²(n + ½)²/2
        val d = 10.0
        val mo = exito(resolver({ x -> d * (1 - exp(-x)) * (1 - exp(-x)) }, -2.5, 16.0, n = 2000, k = 3)).valor
        for (n in 0..2) {
            val exacto = sqrt(2 * d) * (n + 0.5) - (n + 0.5) * (n + 0.5) / 2
            assertEquals(exacto, mo.energias[n], 1e-4 * exacto)
        }
    }

    @Test
    fun `unidades del electron - pozo de 1 nm con la energia en eV`() {
        val r = exito(resolver({ 0.0 }, 0.0, 1.0, n = 800, k = 2, unidades = UnidadesSchrodinger.ELECTRON_NM_EV, paredA = true, paredB = true)).valor
        // E₁ = π²ħ²/(2mₑL²) con CODATA: ħ = 1,054571817…e-34 J·s, mₑ = 9,1093837139e-31 kg, L = 1e-9 m, 1 eV = 1,602176634e-19 J
        val hbar = 6.62607015e-34 / (2 * PI)
        val e1 = PI * PI * hbar * hbar / (2 * 9.1093837139e-31 * 1e-18) / 1.602176634e-19
        assertEquals(e1, r.energias[0], 1e-5 * e1)
        assertEquals(0.376, r.energias[0], 0.001)
        assertEquals(4 * e1, r.energias[1], 4e-5 * e1)
        // un muón (207 masas del electrón) en el mismo pozo: E/207
        val mu = exito(resolver({ 0.0 }, 0.0, 1.0, n = 800, k = 1, masa = 206.768283, unidades = UnidadesSchrodinger.ELECTRON_NM_EV, paredA = true, paredB = true)).valor
        assertEquals(e1 / 206.768283, mu.energias[0], 1e-5 * e1 / 206.768283)
    }

    @Test
    fun `un dominio demasiado pequeno se avisa y los errores de entrada son tipados`() {
        val r = exito(resolver({ x -> 0.5 * x * x }, -2.0, 2.0, n = 400, k = 3))
        assertTrue(r.avisos.any { "dominio" in it.mensaje }, r.avisos.toString())
        assertTrue(abs(r.valor.energias[2] - 2.5) > 0.01, "el dominio truncado sube la energía")
        fun error(rr: Resultado<EstadosSchrodinger>) = (rr as Resultado.Fallo).error
        assertIs<ErrorNumerico.ParametroInvalido>(error(resolver({ 0.0 }, 0.0, 1.0, masa = 0.0)))
        assertIs<ErrorNumerico.ParametroInvalido>(error(resolver({ 0.0 }, 1.0, 0.0)))
        assertIs<ErrorNumerico.FuncionNoDefinida>(error(resolver({ x -> if (x > 0.5) Double.NaN else 0.0 }, 0.0, 1.0)))
    }
}
