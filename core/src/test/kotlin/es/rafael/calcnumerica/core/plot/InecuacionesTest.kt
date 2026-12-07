package es.rafael.calcnumerica.core.plot

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.stats.Descriptiva
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Fase 27H (PH08): regiones de inecuaciones y gráficos estadísticos. Referencias: el disco x² + y² ≤ 4 (área 4π, frontera = la circunferencia
 * implícita), un sistema lineal (triángulo de área 2), los cuartiles de la 17C y la recta exacta de una nube alineada.
 */
class InecuacionesTest {
    private val ctx get() = ContextoLimitado(Limites.Predeterminados)

    @Test
    fun `el disco sombreado coincide con la implicita`() {
        val g = listOf({ x: Double, y: Double -> x * x + y * y - 4 })
        val r = Inecuaciones.region(g, Vista(-3.0, 3.0, -3.0, 3.0), 40, 40, ctx)
        assertEquals(4 * PI, r.area(), 0.02 * 4 * PI)
        // todo rectángulo sombreado está dentro del disco salvo, como mucho, la diagonal del rectángulo mínimo
        val tol = hypot(r.hMinX, r.hMinY)
        for (k in 0 until r.numRectangulos) {
            val x0 = r.rectangulos[4 * k]; val y0 = r.rectangulos[4 * k + 1]; val x1 = r.rectangulos[4 * k + 2]; val y1 = r.rectangulos[4 * k + 3]
            for ((x, y) in listOf(x0 to y0, x1 to y0, x0 to y1, x1 to y1)) assertTrue(hypot(x, y) <= 2 + tol, "rectángulo $k fuera")
        }
        // la frontera dibujada es la circunferencia de radio 2
        val f = r.frontera.single()
        for (i in f.xs.indices) if (f.xs[i].isFinite()) assertEquals(2.0, hypot(f.xs[i], f.ys[i]), 1e-2)
        // el error del área está acotado por el perímetro por el lado mínimo (también al refinar)
        val fina = Inecuaciones.region(g, Vista(-3.0, 3.0, -3.0, 3.0), 80, 80, ctx)
        for (q in listOf(r, fina)) assertTrue(abs(q.area() - 4 * PI) <= 4 * PI * maxOf(q.hMinX, q.hMinY), "${q.area()}")
    }

    @Test
    fun `sistema de inecuaciones`() {
        // y ≥ 0, x ≥ 0, x + y ≤ 2: triángulo de área 2
        val g = listOf(Inecuaciones.normalizar("y >= 0")!!, Inecuaciones.normalizar("x ≥ 0")!!, Inecuaciones.normalizar("x + y <= 2")!!)
        assertEquals(listOf("(0)-(y)", "(0)-(x)", "(x + y)-(2)"), g)
        val fs = listOf({ _: Double, y: Double -> -y }, { x: Double, _: Double -> -x }, { x: Double, y: Double -> x + y - 2 })
        val r = Inecuaciones.region(fs, Vista(-1.0, 3.0, -1.0, 3.0), 40, 40, ctx)
        assertEquals(2.0, r.area(), 0.02)
        // la frontera solo conserva los trozos que cumplen las demás: ningún punto con x < 0 o y < 0
        for (t in r.frontera) for (i in t.xs.indices) if (t.xs[i].isFinite()) assertTrue(t.xs[i] >= -1e-6 && t.ys[i] >= -1e-6 && t.xs[i] + t.ys[i] <= 2 + 1e-6)
        assertNull(Inecuaciones.normalizar("x = 2"))
        assertNull(Inecuaciones.normalizar("x < y < 2"))
        // sin solución
        assertTrue(Inecuaciones.region(listOf({ x: Double, _: Double -> x * x + 1 }), Vista(-1.0, 1.0, -1.0, 1.0), 10, 10, ctx).vacia)
        assertTrue(r.primitivas(0x403F7FBF, 0xFF1F4E8C.toInt()).any { it is Triangulos })
    }

    @Test
    fun `diagrama de caja con los cuartiles de la 17C`() {
        val datos = doubleArrayOf(1.0, 2.0, 3.0, 4.0, 5.0, 6.0, 7.0, 8.0, 9.0, 40.0)
        val c = assertNotNull(GraficosEstadisticos.caja("A", datos))
        val d = (Descriptiva.de(datos) as Resultado.Exito).valor
        assertEquals(d.q1, c.q1, 0.0); assertEquals(d.mediana, c.mediana, 0.0); assertEquals(d.q3, c.q3, 0.0)
        assertEquals(3.25, c.q1, 1e-15); assertEquals(5.5, c.mediana, 1e-15); assertEquals(7.75, c.q3, 1e-15) // tipo 7
        assertEquals(listOf(40.0), c.atipicos.toList()) // 40 > Q3 + 1,5·RIC = 14,5
        assertEquals(9.0, c.bigoteSuperior, 0.0); assertEquals(1.0, c.bigoteInferior, 0.0)
        assertNull(GraficosEstadisticos.caja("B", doubleArrayOf(1.0)))
        val e = GraficosEstadisticos.escenaCajas(listOf(c))
        assertTrue(e.primitivas.any { it is Puntos })
    }

    @Test
    fun `dispersion con su recta`() {
        val x = DoubleArray(10) { it.toDouble() }
        val y = DoubleArray(10) { 3 - 2 * x[it] }
        val r = assertNotNull(GraficosEstadisticos.recta(x, y))
        assertEquals(3.0, r.a, 1e-13); assertEquals(-2.0, r.b, 1e-14); assertEquals(-1.0, r.r, 1e-14)
        // escala
        val r8 = assertNotNull(GraficosEstadisticos.recta(DoubleArray(10) { 1e8 + x[it] }, y))
        assertEquals(-2.0, r8.b, 1e-6)
        assertNull(GraficosEstadisticos.recta(doubleArrayOf(1.0, 1.0), doubleArrayOf(2.0, 3.0)))
        assertEquals(2, GraficosEstadisticos.escenaDispersion(x, y, true).primitivas.size)
    }
}
