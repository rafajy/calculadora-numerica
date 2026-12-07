package es.rafael.calcnumerica.core.plot

import java.lang.Math
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ParametricaPolarTest {
    private val vistaUnidad = Vista(-1.5, 1.5, -1.5, 1.5)

    @Test
    fun `la circunferencia unidad esta cerrada, tiene radio 1 y cuerdas pequenas`() {
        val c = Parametrica.muestrear(Curva2D { t, s -> s[0] = cos(t); s[1] = sin(t) }, 0.0, 2 * PI, vistaUnidad)
        for (i in 0 until c.tamano) assertEquals(1.0, hypot(c.xs[i], c.ys[i]), 1e-12)
        assertEquals(c.xs.first(), c.xs.last(), 1e-12)
        assertEquals(c.ys.first(), c.ys.last(), 1e-12)
        // la sagita de cada cuerda ≤ 0,15 % de la vista: el punto medio de la cuerda está a ≥ 1 − 0,0015·3 del origen
        for (i in 0 until c.tamano - 1) {
            val r = hypot(0.5 * (c.xs[i] + c.xs[i + 1]), 0.5 * (c.ys[i] + c.ys[i + 1]))
            assertTrue(r > 1 - 0.0045 * 1.5, "cuerda hundida en i=$i: $r")
        }
    }

    @Test
    fun `la lemniscata o una curva con un hueco de dominio se corta donde no esta definida`() {
        // (t, sqrt(t)) con t desde -1: no está definida para t < 0
        val c = Parametrica.muestrear(Curva2D { t, s -> s[0] = t; s[1] = Math.sqrt(t) }, -1.0, 4.0, Vista(-1.0, 4.0, -1.0, 3.0))
        val finitos = c.xs.indices.filter { c.ys[it].isFinite() }
        assertTrue(finitos.all { c.xs[it] >= 0.0 })
        assertEquals(0.0, c.xs[finitos.first()], 1e-9)
    }

    @Test
    fun `una parametrica con polo no une las dos ramas`() {
        // (tan t, t) no tiene polo en y, pero (t, tan t) sí: cada rama acaba en un extremo del salto
        val vista = Vista(-3.0, 3.0, -5.0, 5.0)
        val c = Parametrica.muestrear(Curva2D { t, s -> s[0] = t; s[1] = Math.tan(t) }, -3.0, 3.0, vista)
        for (i in 0 until c.tamano - 1) {
            if (c.ys[i].isNaN() || c.ys[i + 1].isNaN()) continue
            val invisible = (c.ys[i] > 5 && c.ys[i + 1] > 5) || (c.ys[i] < -5 && c.ys[i + 1] < -5)
            assertTrue(invisible || abs(c.ys[i + 1] - c.ys[i]) < 0.25 * 10.0, "salto unido en x=${c.xs[i]}")
        }
    }

    @Test
    fun `la rosa r igual a cos de 4t tiene ocho petalos de radio 1`() {
        val c = Polar.muestrear({ cos(4 * it) }, 0.0, 2 * PI, vistaUnidad)
        var maximo = 0.0
        for (i in 0 until c.tamano) {
            val r = hypot(c.xs[i], c.ys[i])
            maximo = maxOf(maximo, r)
            assertTrue(r <= 1.0 + 1e-12)
        }
        assertEquals(1.0, maximo, 1e-6)
        // petalos: los máximos locales de la distancia al origen que superan 0,999
        val d = DoubleArray(c.tamano) { hypot(c.xs[it], c.ys[it]) }
        var picos = 0
        var dentro = false
        for (v in d) {
            if (v > 0.999 && !dentro) { picos++; dentro = true } else if (v < 0.9) dentro = false
        }
        if (d.first() > 0.999 && d.last() > 0.999) picos-- // la curva empieza y acaba en el mismo pétalo
        assertEquals(8, picos)
    }

    @Test
    fun `un radio negativo se dibuja al otro lado del polo y un cardioide pasa por sus puntos`() {
        // r = 1 + cos t: cardioide, en t = 0 vale 2 y en t = π vale 0
        val c = Polar.muestrear({ 1 + cos(it) }, 0.0, 2 * PI, Vista(-2.5, 2.5, -2.5, 2.5))
        assertEquals(2.0, c.xs.first(), 1e-12)
        assertTrue(c.xs.indices.any { hypot(c.xs[it], c.ys[it]) < 1e-3 }, "pasa por el polo")
        // r = -1 es la circunferencia unidad
        val n = Polar.muestrear({ -1.0 }, 0.0, 2 * PI, vistaUnidad)
        for (i in 0 until n.tamano) assertEquals(1.0, hypot(n.xs[i], n.ys[i]), 1e-12)
        assertEquals(-1.0, n.xs.first(), 1e-12)
    }

    @Test
    fun `una polar con polos como r igual a tan t no une las ramas a traves de la vista`() {
        val vista = Vista(-3.0, 3.0, -3.0, 3.0)
        val c = Polar.muestrear({ Math.tan(it) }, 0.0, PI, vista)
        for (i in 0 until c.tamano - 1) {
            if (!c.ys[i].isFinite() || !c.ys[i + 1].isFinite()) continue
            val d = hypot((c.xs[i + 1] - c.xs[i]) / 6.0, (c.ys[i + 1] - c.ys[i]) / 6.0)
            val invisible = (c.ys[i] > 3 && c.ys[i + 1] > 3) || (c.ys[i] < -3 && c.ys[i + 1] < -3)
            assertTrue(invisible || d <= 0.25, "salto unido en i=$i")
        }
    }
}
