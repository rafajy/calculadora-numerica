package es.rafael.calcnumerica.core.physics

import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.testutil.ReferenciasFase26
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * Fase 26J (PF03): Schrödinger dependiente del tiempo. Validación del fichero: la norma se conserva a 1e-12; paquete libre
 * σ(t) = σ₀√(1 + (ħt/(2mσ₀²))²); Ehrenfest en un oscilador; transmisión por una barrera frente al promedio de la fórmula analítica sobre el
 * espectro del paquete (mpmath). Más: ⟨p⟩ constante y ⟨x⟩ = x₀ + k₀t/m en el libre, el borde absorbente y los errores.
 */
class SchrodingerTiempoTest {
    private fun exito(r: Resultado<EvolucionSchrodinger>) = assertIs<Resultado.Exito<EvolucionSchrodinger>>(r, r.toString())

    @Test
    fun `la norma se conserva y el paquete libre se ensancha como la formula`() {
        val s0 = 2.0
        val r = exito(SchrodingerTiempo.evolucionar({ 0.0 }, 1.0, -60.0, 60.0, 2400, PaqueteGaussiano(0.0, s0, 0.0), 0.01, 16.0, false, 0.0))
        val v = r.valor
        // 1600 pasos: solo el redondeo acumulado
        assertTrue(v.norma.maxOf { abs(it - 1) } < 2e-12, "norma ${v.norma.maxOf { abs(it - 1) }}")
        assertTrue(r.comprobacion!!.superada)
        for (k in v.t.indices step 100) {
            val t = v.t[k]
            val esperado = s0 * sqrt(1 + (t / (2 * s0 * s0)).let { it * it })
            assertEquals(esperado, v.anchura[k], 5e-4 * esperado, "t = $t")
        }
        assertEquals(MetodoId.FIS_SCHRODINGER_TIEMPO, r.metodo)
    }

    @Test
    fun `paquete libre en movimiento con p constante`() {
        // Δx = 0,02: la velocidad de grupo discreta sin(kΔx)/(mΔx) difiere de k/m en (kΔx)²/6 ≈ 1,5e-4 relativo
        val r = exito(SchrodingerTiempo.evolucionar({ 0.0 }, 2.0, -40.0, 80.0, 6000, PaqueteGaussiano(-10.0, 3.0, 1.5), 0.01, 20.0, false, 0.0))
        val v = r.valor
        for (k in v.t.indices) {
            assertEquals(1.5, v.momento[k], 1e-6, "t = ${v.t[k]}")
            assertEquals(-10.0 + 1.5 * v.t[k] / 2.0, v.posicion[k], 3e-3, "t = ${v.t[k]}")
        }
    }

    @Test
    fun `Ehrenfest en el oscilador armonico`() {
        // ⟨x⟩(t) = x₀cos t con un estado coherente; el error es de orden 2 en Δx y en Δt: al dividir los dos entre 2 baja unas 4 veces
        fun error(n: Int, dt: Double): Pair<Double, EvolucionSchrodinger> {
            val v = exito(SchrodingerTiempo.evolucionar({ x -> 0.5 * x * x }, 1.0, -15.0, 15.0, n, PaqueteGaussiano(3.0, sqrt(0.5), 0.0), dt, 2 * PI, false, 0.0)).valor
            return v.t.indices.maxOf { abs(v.posicion[it] - 3 * cos(v.t[it])) } to v
        }
        val (basto, _) = error(1500, 0.005)
        val (fino, v) = error(3000, 0.0025)
        assertTrue(fino < 2.5e-3, "error $fino")
        assertTrue(basto / fino > 3.0, "cociente ${basto / fino}")
        // un estado coherente no se ensancha
        assertTrue(v.anchura.maxOf { abs(it - sqrt(0.5)) } < 2e-3)
    }

    @Test
    fun `transmision por una barrera frente a mpmath`() {
        for (f in ReferenciasFase26.TRANSMISION_BARRERA) {
            val (v0, w, k0, s0, ref) = listOf(f[0], f[1], f[2], f[3], f[4])
            val tf = 80.0 / k0
            val r = exito(SchrodingerTiempo.evolucionar({ x -> if (x in 0.0..w) v0 else 0.0 }, 1.0, -120.0, 120.0, 4800, PaqueteGaussiano(-40.0, s0, k0), 0.02, tf, false, w))
            assertEquals(ref, r.valor.transmitida, 4e-3, "V₀ = $v0, w = $w, k₀ = $k0")
            assertTrue(r.comprobacion!!.superada)
        }
        // la fórmula de la barrera: límites conocidos
        assertEquals(1.0, SchrodingerTiempo.transmisionBarrera(1e6, 1.0, 1.0, 1.0), 1e-6)
        assertEquals(1 / (1 + 0.5), SchrodingerTiempo.transmisionBarrera(1.0, 1.0, 1.0, 1.0), 1e-12)
    }

    @Test
    fun `el borde absorbente se lleva el paquete sin reflejarlo`() {
        val r = exito(SchrodingerTiempo.evolucionar({ 0.0 }, 1.0, -30.0, 30.0, 1200, PaqueteGaussiano(0.0, 2.0, 2.0), 0.01, 40.0, true, 0.0))
        // el paquete (v = 2) sale del dominio en ~15: al final casi no queda nada
        assertTrue(r.valor.norma.last() < 2e-2, "norma final ${r.valor.norma.last()}")
        assertTrue(r.comprobacion!!.superada)
    }

    @Test
    fun `errores de entrada`() {
        val p = PaqueteGaussiano(0.0, 1.0, 0.0)
        assertIs<ErrorNumerico.ParametroInvalido>((SchrodingerTiempo.evolucionar({ 0.0 }, 0.0, -10.0, 10.0, 500, p, 0.01, 1.0, false, 0.0) as Resultado.Fallo).error)
        assertIs<ErrorNumerico.ParametroInvalido>((SchrodingerTiempo.evolucionar({ 0.0 }, 1.0, -10.0, 10.0, 10, p, 0.01, 1.0, false, 0.0) as Resultado.Fallo).error)
        assertIs<ErrorNumerico.ParametroInvalido>((SchrodingerTiempo.evolucionar({ 0.0 }, 1.0, -2.0, 2.0, 500, p, 0.01, 1.0, false, 0.0) as Resultado.Fallo).error)
        assertIs<ErrorNumerico.ParametroInvalido>((SchrodingerTiempo.evolucionar({ 0.0 }, 1.0, -10.0, 10.0, 60, PaqueteGaussiano(0.0, 0.2, 0.0), 0.01, 1.0, false, 0.0) as Resultado.Fallo).error)
        assertIs<ErrorNumerico.ParametroInvalido>((SchrodingerTiempo.evolucionar({ 0.0 }, 1.0, -10.0, 10.0, 500, p, 1e-6, 1.0, false, 0.0) as Resultado.Fallo).error)
        assertIs<ErrorNumerico.FuncionNoDefinida>((SchrodingerTiempo.evolucionar({ x -> 1 / x - 1 / x }, 1.0, -10.0, 10.0, 499, p, 0.01, 1.0, false, 0.0) as Resultado.Fallo).error)
    }
}
