package es.rafael.calcnumerica.core.plot

import es.rafael.calcnumerica.core.common.Traza
import kotlin.math.abs
import kotlin.math.max

/** Las gráficas del módulo Series y límites (fase 17D). */
object GraficosSeries {
    const val COLOR_CURVA = GraficosRaiz.COLOR_CURVA
    const val COLOR_LIMITE = 0xFFC62828.toInt()
    const val COLOR_ESTIMACION = 0xFF2E7D32.toInt()

    /** Las sumas parciales y las estimaciones aceleradas frente a n (de la tabla del método), con la línea del valor final. */
    fun sumasParciales(traza: Traza, valor: Double): PlotScene? {
        val filas = traza.filas.filter { it.size >= 3 && it[1].isFinite() && it[2].isFinite() }
        if (filas.size < 2) return null
        val n = DoubleArray(filas.size) { filas[it][0] }
        val prim = listOf(
            LineaHorizontal(valor, COLOR_LIMITE, 1.5f, true),
            Puntos(n, DoubleArray(filas.size) { filas[it][1] }, COLOR_CURVA, 3f),
            Polilinea(n, DoubleArray(filas.size) { filas[it][2] }, COLOR_ESTIMACION, 2f),
        )
        val escala = if (n.last() / max(n.first(), 1.0) > 100) TipoEscala.LOGARITMICA else TipoEscala.LINEAL
        return PlotScene(prim, EjeSpec("n", escala), EjeSpec("suma"))
    }

    /** f cerca del punto c (en ±∞, en x de 1 a 1000 o de −1000 a −1), con la línea del límite. */
    fun cercaDelPunto(f: (Double) -> Double, c: Double, limite: Double): PlotScene? {
        val (a, b) = when {
            c == Double.POSITIVE_INFINITY -> 1.0 to 1000.0
            c == Double.NEGATIVE_INFINITY -> -1000.0 to -1.0
            else -> { val r = 0.5 * max(1.0, abs(c)); (c - r) to (c + r) }
        }
        val n = 401
        val xs = DoubleArray(n) { a + (b - a) * it / (n - 1) }
        // el propio punto no se evalúa (ahí f puede no estar definida): NaN corta la línea
        val ys = DoubleArray(n) { val x = xs[it]; if (x == c) Double.NaN else f(x).let { y -> if (y.isFinite()) y else Double.NaN } }
        val finitos = ys.filter { it.isFinite() }
        if (finitos.isEmpty()) return null
        // ventana vertical alrededor del límite y del grueso de los valores (sin dejar que un polo lo aplaste)
        val orden = finitos.sorted()
        val lo = minOf(orden[(orden.size * 0.05).toInt()], limite)
        val hi = maxOf(orden[(orden.size * 0.95).toInt().coerceAtMost(orden.size - 1)], limite)
        val alto = max(hi - lo, 1e-9 * max(abs(limite), 1.0))
        return PlotScene(
            listOf(LineaHorizontal(limite, COLOR_LIMITE, 1.5f, true), Polilinea(xs, ys, COLOR_CURVA, 2f)),
            EjeSpec("x", min = a, max = b), EjeSpec("f(x)", min = lo - 0.15 * alto, max = hi + 0.15 * alto),
        )
    }
}
