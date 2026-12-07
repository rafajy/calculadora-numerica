package es.rafael.calcnumerica.core.quad

import java.lang.Math
import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.plot.Camara
import es.rafael.calcnumerica.core.plot.SolidoRevolucion
import es.rafael.calcnumerica.core.plot.SumasRiemann
import es.rafael.calcnumerica.core.plot.TipoRiemann
import es.rafael.calcnumerica.core.roots.FuncionEscalar
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Fase 21G: aplicaciones de la integral. Referencias del plan: área entre x² y x + 2 = 9/2; volumen de √x en [0, 1] alrededor del eje x = π/2;
 * longitud de x^(3/2) en [0, 4] = (8/27)(10^(3/2) − 1); curvatura de una circunferencia de radio R = 1/R; centroide del semicírculo en
 * y = 4R/(3π); volumen por capas de y = x² en [0, 1] alrededor del eje y = π/2.
 */
class AplicacionesIntegralTest {
    private val ctx get() = ContextoLimitado(Limites.Predeterminados)
    private fun f(g: (Double) -> Double) = FuncionEscalar { g(it) }
    private val cero = f { 0.0 }

    @Test
    fun `area entre x cuadrado y x + 2 es 9 medios, con los cortes en -1 y 2`() {
        val r = AplicacionesIntegral.areaEntre(f { it * it }, f { it + 2 }, -3.0, 3.0, ctx)
        // en [−3, 3]: ∫|x² − x − 2| = 26/3 + 9/2 + 11/6 = 15 (H(x) = x³/3 − x²/2 − 2x tramo a tramo)
        assertEquals(listOf(-1.0, 2.0), r.cortes.map { Math.round(it * 1e9) / 1e9 })
        assertEquals(9.0 / 2, r.tramos[1], 1e-12)
        for ((esperado, tramo) in listOf(26.0 / 3, 4.5, 11.0 / 6).zip(r.tramos)) assertEquals(esperado, tramo, 1e-11)
        assertEquals(15.0, r.valor, 1e-11)
        assertTrue(r.error!! < 1e-9)
        // solo entre los cortes: 9/2
        assertEquals(4.5, AplicacionesIntegral.areaEntre(f { it * it }, f { it + 2 }, -1.0, 2.0, ctx).valor, 1e-12)
    }

    @Test
    fun `un corte tangente parte el area igual - x cuadrado y 2x menos 1 en 0, 2`() {
        val r = AplicacionesIntegral.areaEntre(f { it * it }, f { 2 * it - 1 }, 0.0, 2.0, ctx)
        assertEquals(2.0 / 3, r.valor, 1e-10) // ∫(x − 1)² en [0, 2]
        assertEquals(1, r.cortes.size)
        assertEquals(1.0, r.cortes[0], 1e-6) // tangencial: √ε
    }

    @Test
    fun `volumenes por discos, arandelas y capas`() {
        // discos: √x en [0, 1] alrededor del eje x = π/2
        assertEquals(PI / 2, AplicacionesIntegral.volumenDiscos(f { sqrt(it) }, null, 0.0, 1.0, 0.0, ctx).valor, 1e-10)
        // arandelas: entre x y x² en [0, 1] alrededor del eje x = π(1/3 − 1/5)
        assertEquals(PI * (1.0 / 3 - 1.0 / 5), AplicacionesIntegral.volumenDiscos(f { it }, f { it * it }, 0.0, 1.0, 0.0, ctx).valor, 1e-12)
        // alrededor de y = −1: π∫((x+1)² − (x²+1)²) = π(7/3 − 28/15)
        assertEquals(PI * (7.0 / 3 - 28.0 / 15), AplicacionesIntegral.volumenDiscos(f { it }, f { it * it }, 0.0, 1.0, -1.0, ctx).valor, 1e-12)
        // capas: y = x² en [0, 1] alrededor del eje y = π/2
        assertEquals(PI / 2, AplicacionesIntegral.volumenCapas(f { it * it }, null, 0.0, 1.0, 0.0, ctx).valor, 1e-12)
        // capas alrededor de x = 2: 2π∫(2 − x)x² = 2π(2/3 − 1/4)
        assertEquals(2 * PI * (2.0 / 3 - 1.0 / 4), AplicacionesIntegral.volumenCapas(f { it * it }, null, 0.0, 1.0, 2.0, ctx).valor, 1e-12)
    }

    @Test
    fun `longitud de arco cartesiana, parametrica y polar`() {
        val exacta = 8.0 / 27 * (10.0.pow(1.5) - 1)
        val r = AplicacionesIntegral.longitud(Curva.Cartesiana(f { it.pow(1.5) }), 0.0, 4.0, ctx)
        assertEquals(exacta, r.valor, 1e-8)
        // circunferencia de radio 3 como paramétrica y como polar: 6π
        assertEquals(6 * PI, AplicacionesIntegral.longitud(Curva.Parametrica(f { 3 * cos(it) }, f { 3 * sin(it) }), 0.0, 2 * PI, ctx).valor, 1e-9)
        assertEquals(6 * PI, AplicacionesIntegral.longitud(Curva.Polar(f { 3.0 }), 0.0, 2 * PI, ctx).valor, 1e-9)
        // espiral r = θ en [0, 2π]: (1/2)(θ√(1+θ²) + asinh θ)
        val t = 2 * PI
        assertEquals(0.5 * (t * sqrt(1 + t * t) + ln(t + sqrt(1 + t * t))), AplicacionesIntegral.longitud(Curva.Polar(f { it }), 0.0, t, ctx).valor, 1e-8)
    }

    @Test
    fun `curvatura 1 entre R y el circulo osculador`() {
        for (radio in doubleArrayOf(1e-3, 1.0, 5.0, 1e3)) {
            val c = AplicacionesIntegral.curvatura(Curva.Parametrica(f { radio * cos(it) }, f { radio * sin(it) }), 0.7, ctx)
            assertEquals(1 / radio, c.kappa, 1e-7 / radio)
            assertEquals(0.0, c.centroX, 1e-6 * radio)
            assertEquals(0.0, c.centroY, 1e-6 * radio)
            val p = AplicacionesIntegral.curvatura(Curva.Polar(f { radio }), 1.1, ctx)
            assertEquals(1 / radio, p.kappa, 1e-7 / radio)
        }
        // la semicircunferencia de arriba como cartesiana, y una recta: κ = 0 y sin círculo
        val s = AplicacionesIntegral.curvatura(Curva.Cartesiana(f { sqrt(4 - it * it) }), 0.5, ctx)
        assertEquals(0.5, s.kappa, 1e-7)
        val recta = AplicacionesIntegral.curvatura(Curva.Cartesiana(f { 3 * it + 1 }), 0.5, ctx)
        assertEquals(0.0, recta.kappa, 1e-6)
        assertTrue(recta.radio.isInfinite())
    }

    @Test
    fun `centroide del semicirculo en 4R entre 3 pi y escala`() {
        for (radio in doubleArrayOf(1e-8, 1.0, 1e8)) {
            val c = AplicacionesIntegral.centroide(f { sqrt(maxOf(0.0, radio * radio - it * it)) }, cero, -radio, radio, ctx)
            assertEquals(PI * radio * radio / 2, c.area, 1e-8 * radio * radio)
            assertEquals(0.0, c.x, 1e-8 * radio)
            assertEquals(4 * radio / (3 * PI), c.y, 1e-8 * radio)
        }
        // escala de las funciones en el área: 1e-8 y 1e8
        for (s in doubleArrayOf(1e-8, 1e8)) assertEquals(4.5 * s, AplicacionesIntegral.areaEntre(f { s * it * it }, f { s * (it + 2) }, -1.0, 2.0, ctx).valor, 1e-11 * s)
    }

    @Test
    fun `area de una parametrica y de una polar`() {
        // elipse x = 2cos t, y = sin t: π·2·1
        assertEquals(2 * PI, AplicacionesIntegral.areaParametrica(f { 2 * cos(it) }, f { sin(it) }, 0.0, 2 * PI, ctx).valor, 1e-10)
        // cardioide r = 1 + cos θ: 3π/2
        assertEquals(1.5 * PI, AplicacionesIntegral.areaPolar(f { 1 + cos(it) }, 0.0, 2 * PI, ctx).valor, 1e-10)
    }

    @Test
    fun `sumas de Riemann - orden 1 por la izquierda y la derecha, 2 en el punto medio y los trapecios`() {
        val g = f { Math.exp(it) }
        val exacta = Math.E - 1
        for ((tipo, orden) in listOf(TipoRiemann.IZQUIERDA to 1.0, TipoRiemann.DERECHA to 1.0, TipoRiemann.PUNTO_MEDIO to 2.0, TipoRiemann.TRAPECIOS to 2.0)) {
            val e1 = abs(SumasRiemann.suma(g, 0.0, 1.0, 50, tipo) - exacta)
            val e2 = abs(SumasRiemann.suma(g, 0.0, 1.0, 400, tipo) - exacta)
            val pendiente = ln(e1 / e2) / ln(8.0)
            assertEquals(orden, pendiente, 0.05, "$tipo")
        }
        // los rectángulos dibujados: n polígonos más la curva
        val escena = SumasRiemann.escena(g, 0.0, 1.0, 10, TipoRiemann.PUNTO_MEDIO)
        assertEquals(11, escena.primitivas.size)
    }

    @Test
    fun `el solido de revolucion se dibuja con la malla y el orden del pintor`() {
        val s = SolidoRevolucion.discos(f { sqrt(it) }, null, 0.0, 1.0, 0.0, 24, 32)
        val fot = s.fotograma(Camara.Inicial)
        assertEquals(24 * 32, fot.ordenCeldas.size)
        assertEquals(24 * 32 * 12, fot.vertices.size)
        assertTrue(fot.vertices.all { it.isFinite() && abs(it) < 3 })
        val capas = SolidoRevolucion.capas(f { it * it }, null, 0.0, 1.0, 0.0, 24, 32)
        assertEquals(24 * 32, capas.fotograma(Camara.Inicial).ordenCeldas.size)
    }
}
