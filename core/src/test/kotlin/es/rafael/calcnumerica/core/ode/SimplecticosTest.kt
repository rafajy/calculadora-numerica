package es.rafael.calcnumerica.core.ode

import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.expr.Analizado
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.core.testutil.CasosDeEscala
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * Fase 23D (T5): integradores geométricos. Validación del fichero: Kepler circular durante 10⁶ pasos con el error de energía acotado (Verlet, Yoshida)
 * frente a la deriva lineal de RK4; órdenes observados 2 y 4; reversibilidad a 1e-12. Más: el punto medio implícito conserva los invariantes
 * cuadráticos, un sistema con velocidades se rechaza en Verlet y la escala.
 */
class SimplecticosTest {
    private fun sistema(texto: String) = (ParserSistema.analizar(texto, Contexto()) as Analizado.Ok).valor
    private fun resolver(m: MetodoId, s: SistemaEdo, t1: Double, y0: DoubleArray, h: Double, t0: Double = 0.0, comprobar: Boolean = false) =
        Integrador.resolver(m, s, t0, t1, y0, OpcionesEdo(paso = h, comprobar = comprobar, maxPasos = 3_000_000L))
    private fun exito(r: Resultado<SolucionEdo>) = assertIs<Resultado.Exito<SolucionEdo>>(r, r.toString()).valor

    /** Kepler con μ = 1: estados x, x′, y, y′. */
    private val kepler = "x'' = -x/(x^2 + y^2)^1.5\ny'' = -y/(x^2 + y^2)^1.5"
    private fun energia(y: DoubleArray) = 0.5 * (y[1] * y[1] + y[3] * y[3]) - 1 / sqrt(y[0] * y[0] + y[2] * y[2])

    @Test
    fun `el analizador reconoce un sistema mecanico separable`() {
        assertTrue(sistema(kepler).mecanico)
        assertTrue(sistema("x'' = -sin(x) + cos(t)").mecanico)
        assertFalse(sistema("x'' = -x - 0.1*x'").mecanico, "depende de la velocidad")
        assertFalse(sistema("x' = y\ny' = -x").mecanico, "primer orden")
        assertFalse(sistema("x'' = -x\ny' = -y").mecanico, "mezcla de órdenes")
    }

    @Test
    fun `Kepler circular durante un millon de pasos - Verlet y Yoshida sin deriva de energia, RK4 con deriva lineal`() {
        val s = sistema(kepler)
        val y0 = doubleArrayOf(1.0, 0.0, 0.0, 1.0)
        val e0 = energia(y0)
        val h = 0.05
        val t1 = h * 1_000_000
        fun derivas(m: MetodoId): Pair<Double, Double> {
            val sol = exito(resolver(m, s, t1, y0, h))
            val ys = sol.y
            val mitad = ys.size / 2
            var primera = 0.0
            var segunda = 0.0
            for (k in ys.indices) { val d = abs(energia(ys[k]) - e0); if (k < mitad) primera = max(primera, d) else segunda = max(segunda, d) }
            return primera to segunda
        }
        val (v1, v2) = derivas(MetodoId.EDO_VERLET)
        assertTrue(v2 < 1.5 * v1 && v2 < 1e-3, "Verlet: el error de energía no crece (${v1}, ${v2})")
        val (y1, y2) = derivas(MetodoId.EDO_YOSHIDA4)
        assertTrue(y2 < 1.5 * y1 && y2 < 1e-5, "Yoshida: el error de energía no crece (${y1}, ${y2})")
        val (r1, r2) = derivas(MetodoId.EDO_RK4)
        assertTrue(r2 > 1.7 * r1, "RK4: la energía deriva de forma lineal (${r1}, ${r2})")
        // al final, RK4 se ha ido más lejos que Verlet aunque su orden sea mayor
        assertTrue(r2 > v2, "RK4 ${r2} frente a Verlet ${v2}")
    }

    @Test
    fun `ordenes observados 2, 4 y 2 en el oscilador`() {
        val s = sistema("x'' = -x")
        val y0 = doubleArrayOf(1.0, 0.0)
        for ((m, p) in listOf(MetodoId.EDO_VERLET to 2.0, MetodoId.EDO_YOSHIDA4 to 4.0, MetodoId.EDO_PUNTO_MEDIO_IMPLICITO to 2.0)) {
            val e = listOf(0.1, 0.05, 0.025).map { h -> abs(exito(resolver(m, s, 10.0, y0, h)).final()[0] - cos(10.0)) }
            for (i in 1 until e.size) assertEquals(p, ln(e[i - 1] / e[i]) / ln(2.0), 0.15, "$m: $e")
            assertEquals(p.toInt(), Integrador.orden(m))
        }
    }

    @Test
    fun `reversibilidad - adelante y atras devuelve el estado inicial`() {
        val s = sistema(kepler)
        val y0 = doubleArrayOf(1.0, 0.0, 0.0, 1.2) // órbita elíptica
        for ((m, tol) in listOf(MetodoId.EDO_VERLET to 1e-12, MetodoId.EDO_YOSHIDA4 to 1e-12, MetodoId.EDO_PUNTO_MEDIO_IMPLICITO to 1e-10)) {
            val ida = exito(resolver(m, s, 10.0, y0, 0.01)).final()
            val vuelta = exito(resolver(m, s, 0.0, ida, 0.01, t0 = 10.0)).final()
            for (i in 0 until 4) assertEquals(y0[i], vuelta[i], tol, "$m, componente $i")
        }
    }

    @Test
    fun `el punto medio implicito conserva los invariantes cuadraticos y vale con velocidades`() {
        // oscilador: x² + x′² se conserva exactamente (salvo el Newton y el redondeo)
        val sol = exito(resolver(MetodoId.EDO_PUNTO_MEDIO_IMPLICITO, sistema("x'' = -x"), 100.0, doubleArrayOf(1.0, 0.0), 0.1))
        for (y in sol.y) assertEquals(1.0, y[0] * y[0] + y[1] * y[1], 1e-12)
        // con rozamiento (depende de x′): Verlet no vale (error tipado), el punto medio sí y la energía baja
        val amort = sistema("x'' = -x - 0.1*x'")
        val r = resolver(MetodoId.EDO_VERLET, amort, 10.0, doubleArrayOf(1.0, 0.0), 0.01)
        assertIs<ErrorNumerico.ProblemaIncompatible>((r as Resultado.Fallo).error)
        assertTrue("punto medio" in r.error.mensaje, r.error.mensaje)
        val pm = exito(resolver(MetodoId.EDO_PUNTO_MEDIO_IMPLICITO, amort, 10.0, doubleArrayOf(1.0, 0.0), 0.01)).final()
        assertTrue(pm[0] * pm[0] + pm[1] * pm[1] < 0.5)
        // también un sistema de primer orden cualquiera
        val lv = exito(resolver(MetodoId.EDO_PUNTO_MEDIO_IMPLICITO, sistema("x' = x - x*y\ny' = x*y - y"), 5.0, doubleArrayOf(2.0, 1.0), 0.01))
        assertTrue(lv.final().all { it.isFinite() && it > 0 })
    }

    @Test
    fun `la deriva de una cantidad conservada y la escala`() {
        val s = sistema("x'' = -x")
        val e = (ParserSistema.analizarEvento("x^2/2 + x'^2/2", "x'' = -x", Contexto()) as Analizado.Ok).valor
        val v = exito(resolver(MetodoId.EDO_VERLET, s, 50.0, doubleArrayOf(1.0, 0.0), 0.1))
        val d = DerivaConservada.de(v, e)!!
        assertEquals(v.t.size, d.deriva.size)
        assertEquals(0.0, d.deriva[0], 0.0)
        assertTrue(d.maxima > 0 && d.maxima < 0.01 * 0.5, "Verlet: oscila poco (${d.maxima})")
        assertTrue(d.relativa!! < 0.01)
        // escala: x₀ = s da x(t)·s
        CasosDeEscala.paraCadaEscala { esc ->
            val f = exito(resolver(MetodoId.EDO_YOSHIDA4, s, 3.0, doubleArrayOf(esc, 0.0), 0.01)).final()
            assertEquals(esc * cos(3.0), f[0], 1e-9 * esc)
        }
        // con el error estimado de Richardson (orden 4 en Yoshida)
        val r = resolver(MetodoId.EDO_YOSHIDA4, s, 3.0, doubleArrayOf(1.0, 0.0), 0.05, comprobar = true) as Resultado.Exito
        assertTrue(abs(r.valor.final()[0] - cos(3.0)) <= 3 * r.errorEstimado!!.absoluto!!)
    }
}
