package es.rafael.calcnumerica.core.plot

import es.rafael.calcnumerica.core.expr.Analizado
import es.rafael.calcnumerica.core.expr.CompiladorReal
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.tan
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ContornoTest {
    private fun g(texto: String): (Double, Double) -> Double {
        val fr = (CompiladorReal.compilar(texto, listOf("x", "y")) as Analizado.Ok).valor
        return { x, y -> fr.evaluar(doubleArrayOf(x, y)) }
    }

    private fun maxErrorCircunferencia(celdas: Int): Double {
        val t = Contorno.implicita(g("x^2+y^2-4"), Vista(-3.0, 3.0, -3.0, 3.0), celdas, celdas)
        var e = 0.0
        var n = 0
        for (i in t.xs.indices) if (t.xs[i].isFinite()) { e = maxOf(e, abs(hypot(t.xs[i], t.ys[i]) - 2.0)); n++ }
        assertTrue(n > celdas, "sólo $n vértices con $celdas celdas")
        return e
    }

    @Test
    fun `los vertices de x2 mas y2 igual a 4 estan sobre la circunferencia con error segun la celda`() {
        val e50 = maxErrorCircunferencia(50)
        val e100 = maxErrorCircunferencia(100)
        val e200 = maxErrorCircunferencia(200)
        // error de interpolación lineal sobre una arista h: ≤ h²/(8R) ≈ h²/16 (con margen)
        assertTrue(e50 < (6.0 / 50) * (6.0 / 50) / 8, "e50 = $e50")
        assertTrue(e100 < (6.0 / 100) * (6.0 / 100) / 8, "e100 = $e100")
        assertTrue(e200 < (6.0 / 200) * (6.0 / 200) / 8, "e200 = $e200")
        // segundo orden: duplicar las celdas divide el error por ~4 (entre 3 y 5,5 por redondeo)
        assertTrue(e50 / e100 in 2.5..6.0, "e50/e100 = ${e50 / e100}")
        assertTrue(e100 / e200 in 2.5..6.0, "e100/e200 = ${e100 / e200}")
    }

    @Test
    fun `la circunferencia es una unica linea cerrada`() {
        val t = Contorno.implicita(g("x^2+y^2-4"), Vista(-3.0, 3.0, -3.0, 3.0), 60, 60)
        assertEquals(0, t.xs.count { it.isNaN() }, "una sola polilínea, sin separadores")
        assertEquals(t.xs.first(), t.xs.last(), 1e-12)
        assertEquals(t.ys.first(), t.ys.last(), 1e-12)
    }

    @Test
    fun `la hiperbola xy igual a 1 da dos ramas separadas`() {
        val t = Contorno.implicita(g("x*y-1"), Vista(-4.0, 4.0, -4.0, 4.0), 120, 120)
        assertEquals(1, t.xs.count { it.isNaN() }, "dos polilíneas")
        for (i in t.xs.indices) if (t.xs[i].isFinite()) assertEquals(1.0, t.xs[i] * t.ys[i], 0.02)
    }

    @Test
    fun `celda ambigua x por y cruza en forma de aspa por el centro`() {
        // 21 celdas en [-1,1]: el origen cae en el centro de una celda (todas sus esquinas ± con el mismo módulo)
        val t = Contorno.implicita(g("x*y"), Vista(-1.0, 1.0, -1.0, 1.0), 21, 21)
        for (i in t.xs.indices) if (t.xs[i].isFinite()) assertTrue(abs(t.xs[i]) < 1e-9 || abs(t.ys[i]) < 1e-9, "vértice fuera de los ejes: (${t.xs[i]}, ${t.ys[i]})")
        assertTrue(t.xs.indices.any { abs(t.xs[it]) < 1e-9 && abs(t.ys[it]) > 0.8 }, "rama vertical")
        assertTrue(t.xs.indices.any { abs(t.ys[it]) < 1e-9 && abs(t.xs[it]) > 0.8 }, "rama horizontal")
    }

    @Test
    fun `y igual a tan x no dibuja la vertical falsa de los polos`() {
        val vista = Vista(-2.0, 2.0, -3.0, 3.0)
        val conPolos = Contorno.implicita({ x, y -> y - tan(x) }, vista, 160, 160)
        for (i in conPolos.xs.indices) if (conPolos.xs[i].isFinite()) assertEquals(0.0, conPolos.ys[i] - tan(conPolos.xs[i]), 0.02, "vértice (${conPolos.xs[i]}, ${conPolos.ys[i]})")
        // sin la verificación sí aparecen: lo que demuestra que la comprobación hace falta
        val malla = Malla.evaluar({ x, y -> y - tan(x) }, vista, 160, 160)
        val sin = MarchingSquares.curvaNivel(malla, 0.0, null)
        val falsos = sin.xs.indices.count { sin.xs[it].isFinite() && abs(sin.ys[it] - tan(sin.xs[it])) > 0.5 }
        assertTrue(falsos > 0, "la prueba debería detectar vértices falsos sin verificar")
    }

    @Test
    fun `una malla con nan omite las celdas sin definir`() {
        val t = Contorno.implicita({ x, y -> if (x < 0) Double.NaN else x * x + y * y - 1 }, Vista(-2.0, 2.0, -2.0, 2.0), 80, 80)
        for (i in t.xs.indices) if (t.xs[i].isFinite()) assertTrue(t.xs[i] >= -0.05, "x=${t.xs[i]}")
        assertTrue(t.xs.any { it.isFinite() })
    }

    @Test
    fun `los niveles de x2 mas y2 son redondos y cada vertice cumple su nivel`() {
        val niveles = Contorno.niveles(g("x^2+y^2"), Vista(-3.0, 3.0, -3.0, 3.0), 6, 100, 100)
        assertTrue(niveles.size in 3..10, "niveles: ${niveles.map { it.nivel }}")
        for (n in niveles) {
            assertTrue(n.nivel > 0.0 || n.nivel == 0.0)
            for (i in n.trazado.xs.indices) if (n.trazado.xs[i].isFinite()) {
                assertEquals(n.nivel, n.trazado.xs[i] * n.trazado.xs[i] + n.trazado.ys[i] * n.trazado.ys[i], 0.05 * maxOf(1.0, n.nivel), "nivel ${n.nivel}")
            }
        }
        // los niveles son múltiplos «redondos» del paso
        val pasos = niveles.zipWithNext { a, b -> b.nivel - a.nivel }
        assertTrue(pasos.all { abs(it - pasos[0]) < 1e-9 })
    }

    @Test
    fun `los niveles ignoran el pico de un polo`() {
        val m = Malla.evaluar(g("1/(x^2+y^2)"), Vista(-3.0, 3.0, -3.0, 3.0), 100, 100)
        val niveles = Contorno.nivelesDe(m, 8)
        assertTrue(niveles.isNotEmpty() && niveles.max() < 1e4)
    }

    @Test
    fun `una estructura menor que la celda puede perderse y con celdas mas finas aparece`() {
        // circunferencia de radio 0,05 en [-3,3]²: con 30 celdas (h = 0,2) no se ve; con 300 (h = 0,02) sí
        val f = g("x^2+y^2-0.0025")
        assertEquals(0, Contorno.implicita(f, Vista(-3.0, 3.0, -3.0, 3.0), 30, 30).xs.count { it.isFinite() } - 0, "no se ve")
        assertTrue(Contorno.implicita(f, Vista(-3.0, 3.0, -3.0, 3.0), 300, 300).xs.count { it.isFinite() } > 8)
    }

    @Test
    fun `celdasPara limita entre 40 y 400`() {
        assertEquals(40, Contorno.celdasPara(10))
        assertEquals(250, Contorno.celdasPara(1000))
        assertEquals(400, Contorno.celdasPara(100000))
    }
}
