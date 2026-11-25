package es.rafael.calcnumerica.core.physics

import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.testutil.CasosDeEscala
import es.rafael.calcnumerica.core.testutil.ReferenciasFase26
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * Fase 26D (PF01): mecánica. Validación del fichero: T → 2π√(L/g) cuando θ₀ → 0; T(90°)/T₀ = 1,18034; sin rozamiento el alcance máximo es v²/g
 * a 45°; la energía del doble péndulo se conserva a 1e-8 en 10⁵ pasos. Más: T/T₀ en otras amplitudes contra mpmath, la EDO frente a la elíptica,
 * el rozamiento lineal (cerrado con la W de Lambert) y el cuadrático (EDO) contra mpmath, la separación caótica y la escala de L y g.
 */
class MecanicaTest {
    private fun <V : es.rafael.calcnumerica.core.common.ConSalidas> exito(r: Resultado<V>) = assertIs<Resultado.Exito<V>>(r, r.toString())
    private fun error(r: Resultado<*>): ErrorNumerico = assertIs<Resultado.Fallo>(r, r.toString()).error

    private fun rad(g: Double) = g * PI / 180

    @Test
    fun `el periodo tiende al lineal y a 90 grados es 1,18034 veces`() {
        val r = exito(Mecanica.pendulo(1.0, 9.81, rad(1e-4)))
        assertEquals(2 * PI * sqrt(1 / 9.81), r.valor.periodo, 1e-12)
        assertEquals(1.18034, exito(Mecanica.pendulo(1.0, 9.81, rad(90.0))).valor.cociente, 5e-6)
        assertEquals(MetodoId.FIS_PENDULO, r.metodo)
    }

    @Test
    fun `T sobre T0 frente a mpmath y la EDO coincide con la eliptica`() {
        for (fila in ReferenciasFase26.PENDULO_COCIENTES) {
            val (amp, coc) = fila[0] to fila[1]
            val r = exito(Mecanica.pendulo(2.0, 9.81, rad(amp)))
            assertEquals(coc, r.valor.cociente, 1e-14 * coc, "θ₀ = $amp°")
            assertTrue(r.comprobacion!!.superada, "θ₀ = $amp°: ${r.comprobacion}")
            if (amp >= 170) assertTrue(r.avisos.isNotEmpty())
        }
        // la K por la media aritmético-geométrica coincide con la de las funciones especiales (19D) lejos de 180°
        for (a in listOf(10.0, 60.0, 120.0)) {
            val m = kotlin.math.sin(rad(a) / 2).let { it * it }
            assertEquals(es.rafael.calcnumerica.core.special.Elipticas.k(m), Mecanica.kAmplitud(rad(a)), 1e-14)
        }
        // la serie de amplitud pequeña es buena a 10° y mala a 120°
        val p10 = exito(Mecanica.pendulo(1.0, 9.81, rad(10.0))).valor
        assertTrue(abs(p10.periodoSerie - p10.periodo) / p10.periodo < 1e-6)
        val p120 = exito(Mecanica.pendulo(1.0, 9.81, rad(120.0))).valor
        assertTrue(abs(p120.periodoSerie - p120.periodo) / p120.periodo > 1e-2)
    }

    @Test
    fun `escala de L y g en el pendulo`() {
        CasosDeEscala.paraCadaEscala { c ->
            val r = exito(Mecanica.pendulo(1.0 * c, 9.81, rad(60.0)))
            assertEquals(ReferenciasFase26.PENDULO_COCIENTES[2][1], r.valor.cociente, 1e-14)
            assertEquals(2 * PI * sqrt(c / 9.81), r.valor.periodoLineal, 1e-14 * r.valor.periodoLineal)
            assertTrue(r.comprobacion!!.superada)
        }
    }

    @Test
    fun `errores del pendulo`() {
        assertIs<ErrorNumerico.ParametroInvalido>(error(Mecanica.pendulo(0.0, 9.81, 1.0)))
        assertIs<ErrorNumerico.ParametroInvalido>(error(Mecanica.pendulo(1.0, -1.0, 1.0)))
        assertIs<ErrorNumerico.ParametroInvalido>(error(Mecanica.pendulo(1.0, 9.81, PI)))
        assertIs<ErrorNumerico.ParametroInvalido>(error(Mecanica.pendulo(1.0, 9.81, 0.0)))
    }

    @Test
    fun `la energia del doble pendulo se conserva a 1e-8 en 1e5 pasos`() {
        val p = ParametrosDoblePendulo(1.0, 1.0, 1.0, 1.0, 9.81)
        val r = exito(Mecanica.doblePendulo(p, rad(120.0), rad(-30.0), 0.0, 0.0, 100.0, 1e-3))
        assertEquals(100_000, r.valor.pasos)
        assertTrue(r.valor.derivaMaxima < 1e-8, "deriva ${r.valor.derivaMaxima}")
        assertTrue(r.comprobacion!!.superada)
        // caótico a esta energía: la separación crece y hay exponente positivo
        assertNotNull(r.valor.lyapunov)
        assertTrue(r.valor.lyapunov > 0.3, "λ = ${r.valor.lyapunov}")
        assertTrue(r.valor.separacion.last() > 1e-3)
        assertTrue(r.avisos.any { "caótico" in it.mensaje })
    }

    @Test
    fun `oscilaciones pequenas del doble pendulo son regulares y siguen los modos normales`() {
        // m₁ = m₂, l₁ = l₂: ω² = (g/l)(2 ∓ √2); con amplitud 1e-4 en el modo lento (θ₂ = √2·θ₁) vuelve al inicio tras un período del modo
        val p = ParametrosDoblePendulo(1.0, 1.0, 1.0, 1.0, 9.81)
        val w = sqrt(9.81 * (2 - sqrt(2.0)))
        val periodo = 2 * PI / w
        val r = exito(Mecanica.doblePendulo(p, 1e-4, sqrt(2.0) * 1e-4, 0.0, 0.0, periodo, periodo / 4000))
        val m = r.valor
        assertEquals(1e-4, m.theta1.last(), 1e-4 * 1e-6)
        assertEquals(sqrt(2.0) * 1e-4, m.theta2.last(), 1e-4 * 1e-6)
        // regular: la separación no crece exponencialmente
        assertTrue(m.separacion.max() < 1e-7, "separación ${m.separacion.max()}")
    }

    @Test
    fun `errores del doble pendulo`() {
        val p = ParametrosDoblePendulo(1.0, 1.0, 1.0, 1.0, 9.81)
        assertIs<ErrorNumerico.ParametroInvalido>(error(Mecanica.doblePendulo(p.copy(m2 = 0.0), 1.0, 1.0, 0.0, 0.0, 1.0, 0.01)))
        assertIs<ErrorNumerico.ParametroInvalido>(error(Mecanica.doblePendulo(p, 1.0, 1.0, 0.0, 0.0, 1.0, 2.0)))
        assertIs<ErrorNumerico.ParametroInvalido>(error(Mecanica.doblePendulo(p, 1.0, 1.0, 0.0, 0.0, 1e4, 1e-6)))
        // un paso enorme: las etapas no convergen y es un fallo, no un número
        val r = Mecanica.doblePendulo(p, 3.0, -3.0, 20.0, -20.0, 10.0, 0.5)
        assertIs<Resultado.Fallo>(r)
    }

    @Test
    fun `sin rozamiento el alcance maximo es v2 entre g a 45 grados`() {
        val r = exito(Mecanica.proyectil(20.0, rad(30.0), 9.81, Rozamiento.NINGUNO, 0.0))
        val v = r.valor
        assertEquals(400 * sin60() / 9.81, v.alcance, 1e-12)
        assertEquals(400 / 9.81, v.alcanceMaximo, 1e-9)
        assertEquals(PI / 4, v.anguloOptimo, 1e-6)
        assertEquals(20 * 20 * 0.25 / (2 * 9.81), v.alturaMaxima, 1e-12)
        assertTrue(r.comprobacion!!.superada, r.comprobacion.toString())
    }

    private fun sin60() = sqrt(3.0) / 2

    @Test
    fun `rozamiento lineal con la W de Lambert frente a findroot de mpmath`() {
        for (f in ReferenciasFase26.PROYECTIL_LINEAL) {
            val r = exito(Mecanica.proyectil(f[0], rad(f[1]), f[2], Rozamiento.LINEAL, f[3]))
            assertEquals(f[4], r.valor.tiempoVuelo, 1e-13 * f[4])
            assertEquals(f[5], r.valor.alcance, 1e-13 * f[5])
            assertTrue(r.comprobacion!!.superada, r.comprobacion.toString())
            // con rozamiento el ángulo óptimo es menor que 45°
            assertTrue(r.valor.anguloOptimo < PI / 4)
        }
    }

    @Test
    fun `rozamiento cuadratico por la EDO frente a mpmath`() {
        for (f in ReferenciasFase26.PROYECTIL_CUADRATICO) {
            val r = exito(Mecanica.proyectil(f[0], rad(f[1]), f[2], Rozamiento.CUADRATICO, f[3]))
            assertEquals(f[4], r.valor.tiempoVuelo, 1e-9 * f[4])
            assertEquals(f[5], r.valor.alcance, 1e-9 * f[5])
            assertTrue(r.valor.anguloOptimo < PI / 4)
            // el óptimo es un máximo local de verdad
            val m = r.valor.anguloOptimo
            val antes = exito(Mecanica.proyectil(f[0], m - 0.01, f[2], Rozamiento.CUADRATICO, f[3])).valor.alcance
            val despues = exito(Mecanica.proyectil(f[0], m + 0.01, f[2], Rozamiento.CUADRATICO, f[3])).valor.alcance
            assertTrue(r.valor.alcanceMaximo >= antes && r.valor.alcanceMaximo >= despues)
        }
    }

    @Test
    fun `escala de la rapidez sin rozamiento`() {
        CasosDeEscala.paraCadaEscala { c ->
            val r = exito(Mecanica.proyectil(c, rad(45.0), 9.81, Rozamiento.NINGUNO, 0.0))
            assertEquals(c * c / 9.81, r.valor.alcance, 1e-13 * c * c / 9.81)
        }
    }

    @Test
    fun `errores del proyectil`() {
        assertIs<ErrorNumerico.ParametroInvalido>(error(Mecanica.proyectil(0.0, 0.5, 9.81, Rozamiento.NINGUNO, 0.0)))
        assertIs<ErrorNumerico.ParametroInvalido>(error(Mecanica.proyectil(10.0, PI / 2, 9.81, Rozamiento.NINGUNO, 0.0)))
        assertIs<ErrorNumerico.ParametroInvalido>(error(Mecanica.proyectil(10.0, 0.5, 9.81, Rozamiento.LINEAL, -1.0)))
    }
}
