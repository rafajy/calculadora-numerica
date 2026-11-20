package es.rafael.calcnumerica.core.plot

import es.rafael.calcnumerica.core.deriv.CampoVectorial
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Fase 25B: los dibujos del cálculo vectorial (flechas, curva y malla); un campo no definido en un punto no rompe nada. */
class GraficosVectorialTest {
    private val giro = CampoVectorial { x -> doubleArrayOf(-x[1], x[0]) }

    @Test
    fun `plano con el campo y la circunferencia`() {
        val c = GraficosVectorial.muestrearCurva({ t -> doubleArrayOf(cos(t), sin(t)) }, 0.0, 2 * PI)
        assertEquals(201, c.size)
        val w = GraficosVectorial.ventana(c)
        assertTrue(w.xMin < -1 && w.xMax > 1 && w.yMin < -1 && w.yMax > 1)
        assertEquals(w.xMax - w.xMin, w.yMax - w.yMin, 1e-12) // cuadrada: la circunferencia no se deforma
        val e = GraficosVectorial.plano(giro, listOf(c), w, n = 10)
        val flechas = e.primitivas.first() as Polilinea
        assertEquals(GraficosVectorial.COLOR_CAMPO, flechas.color)
        // 100 nodos, ninguno con el campo nulo: 3 trazos por flecha, 3 puntos por trazo
        assertEquals(100 * 9, flechas.xs.size)
        val curva = e.primitivas[1] as Polilinea
        assertEquals(201, curva.xs.size)
        assertEquals(1.0, curva.xs[0], 1e-15)
    }

    @Test
    fun `un campo no definido se salta y una curva no definida se corta`() {
        val raro = CampoVectorial { x -> if (x[0] > 0) doubleArrayOf(Double.NaN, 0.0) else doubleArrayOf(1.0, 0.0) }
        val c = GraficosVectorial.muestrearCurva({ t -> doubleArrayOf(t, kotlin.math.sqrt(t)) }, -1.0, 1.0, 20)
        assertTrue(c.take(10).all { it[0].isNaN() })
        val e = GraficosVectorial.plano(raro, listOf(c), Vista(-1.0, 1.0, -1.0, 1.0), n = 10)
        assertEquals(50 * 9, (e.primitivas.first() as Polilinea).xs.size)
    }

    @Test
    fun `espacio con la esfera, la curva y el campo`() {
        val m = GraficosVectorial.mallaSuperficie({ u, v -> doubleArrayOf(sin(u) * cos(v), sin(u) * sin(v), cos(u)) }, 0.0, PI, 0.0, 2 * PI, 6)
        assertEquals(14, m.size)
        assertEquals(25, m[0].size)
        val curva = GraficosVectorial.muestrearCurva({ t -> doubleArrayOf(cos(t), sin(t), 0.0) }, 0.0, 2 * PI)
        val e = GraficosVectorial.espacio(CampoVectorial { x -> x.copyOf() }, curva, m)
        val lineas = e.primitivas.filterIsInstance<Polilinea>()
        assertTrue(lineas.count { it.color == GraficosVectorial.COLOR_SUPERFICIE } == 14)
        assertTrue(lineas.any { it.color == GraficosVectorial.COLOR_CURVA })
        assertTrue(lineas.any { it.color == GraficosVectorial.COLOR_FLECHA_3D })
        // todo cabe en la ventana
        for (l in lineas) for (x in l.xs) if (x.isFinite()) assertTrue(kotlin.math.abs(x) <= 1.9)
    }
}
