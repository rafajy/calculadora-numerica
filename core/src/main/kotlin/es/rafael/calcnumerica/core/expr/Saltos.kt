package es.rafael.calcnumerica.core.expr

import kotlin.math.abs

/**
 * Fase 21A: dónde saltan las condiciones de una función a trozos. Cada indicador g (los dos lados de una comparación restados, el argumento de
 * `heaviside`, una condición que no es una comparación) cambia de verdadero a falso donde g cambia de signo: esos ceros se buscan en una malla
 * uniforme de [MUESTRAS] celdas y cada cambio de signo se refina por bisección hasta dos doubles contiguos (o un cero exacto). Un cero exacto en un
 * nodo también cuenta. Dos saltos dentro de la misma celda (una condición que entra y sale) no se ven: como en cualquier malla (3B, decisión 2).
 */
object Saltos {
    const val MUESTRAS = 2000
    private const val MAX_BISECCIONES = 1100

    /** Los saltos de [indicadores] estrictamente dentro de (a, b), ordenados y sin repetir. */
    fun hallar(indicadores: List<(Double) -> Double>, a: Double, b: Double, muestras: Int = MUESTRAS): DoubleArray {
        if (!(a < b) || !a.isFinite() || !b.isFinite() || indicadores.isEmpty()) return DoubleArray(0)
        val n = muestras.coerceAtLeast(2)
        val puntos = ArrayList<Double>()
        for (g in indicadores) {
            var x0 = a
            var g0 = g(a)
            for (j in 1..n) {
                val x1 = if (j == n) b else a + (b - a) * j / n
                val g1 = g(x1)
                if (g0 == 0.0 && j > 1) puntos.add(x0)
                else if (g0.isFinite() && g1.isFinite() && ((g0 < 0.0 && g1 > 0.0) || (g0 > 0.0 && g1 < 0.0))) puntos.add(biseccion(g, x0, g0, x1))
                x0 = x1
                g0 = g1
            }
        }
        val dentro = puntos.filter { it > a && it < b }.sorted()
        val r = ArrayList<Double>()
        val tol = 1e-12 * (b - a)
        for (x in dentro) if (r.isEmpty() || x - r.last() > tol) r.add(x)
        return r.toDoubleArray()
    }

    /** El cero de g en [lo, hi] (g(lo) y g(hi) de signo contrario): bisección hasta que no cabe ningún double entre los dos extremos. */
    private fun biseccion(g: (Double) -> Double, lo0: Double, glo0: Double, hi0: Double): Double {
        var lo = lo0
        var hi = hi0
        var glo = glo0
        var ghi = g(hi0)
        repeat(MAX_BISECCIONES) {
            val m = lo + 0.5 * (hi - lo)
            if (m <= lo || m >= hi) return@repeat
            val gm = g(m)
            if (gm == 0.0) return m
            if (gm.isNaN()) return if (abs(glo) <= abs(ghi)) lo else hi
            if ((gm < 0.0) == (glo < 0.0)) { lo = m; glo = gm } else { hi = m; ghi = gm }
        }
        return if (abs(glo) <= abs(ghi)) lo else hi
    }
}
