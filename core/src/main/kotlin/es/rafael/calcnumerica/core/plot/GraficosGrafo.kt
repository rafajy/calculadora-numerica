package es.rafael.calcnumerica.core.plot

import es.rafael.calcnumerica.core.graph.Grafo
import es.rafael.calcnumerica.core.interp.FormulaLegible
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Fase 25E: el dibujo de un grafo con los nodos en una circunferencia, las aristas (con flecha si es dirigido y su peso si hay pocas) y las
 * [resaltadas] (un camino, un árbol, un corte) en color y más gruesas; [valores] por nodo (distancias, PageRank) se escriben junto a su nombre.
 */
object GraficosGrafo {
    const val COLOR_ARISTA = 0xFF90A4AE.toInt()
    const val COLOR_RESALTADA = 0xFFE65100.toInt()
    const val COLOR_NODO = 0xFF1F4E8C.toInt()

    /** La posición del nodo [i] de [n] (el primero arriba, en sentido horario). */
    fun posicion(i: Int, n: Int): Pair<Double, Double> {
        if (n == 1) return 0.0 to 0.0
        val t = PI / 2 - 2 * PI * i / n
        return cos(t) to sin(t)
    }

    fun dibujo(g: Grafo, nombres: List<String>, resaltadas: Set<Int> = emptySet(), valores: DoubleArray? = null, nodosResaltados: Set<Int> = emptySet()): PlotScene {
        val prim = ArrayList<Primitiva>()
        val pos = (0 until g.n).map { posicion(it, g.n) }
        val conPesos = g.aristas.size <= 30 && g.aristas.any { it.peso != 1.0 }
        for (fase in 0..1) for ((k, a) in g.aristas.withIndex()) {
            val resaltada = k in resaltadas
            if ((fase == 1) != resaltada) continue // las resaltadas, encima
            val color = if (resaltada) COLOR_RESALTADA else COLOR_ARISTA
            val (x0, y0) = pos[a.desde]
            val (x1, y1) = pos[a.hasta]
            if (a.desde == a.hasta) {
                // un lazo: un círculo pequeño fuera
                val r = 0.12
                val cx = x0 * (1 + r); val cy = y0 * (1 + r)
                prim.add(Polilinea(DoubleArray(33) { cx + r * cos(2 * PI * it / 32) }, DoubleArray(33) { cy + r * sin(2 * PI * it / 32) }, color, if (resaltada) 3f else 1.3f))
                continue
            }
            // se acorta para no tapar los nodos
            val d = hypot(x1 - x0, y1 - y0)
            val ux = (x1 - x0) / d; val uy = (y1 - y0) / d
            val ax = x0 + 0.07 * ux; val ay = y0 + 0.07 * uy
            val bx = x1 - 0.07 * ux; val by = y1 - 0.07 * uy
            val xs = ArrayList<Double>(); val ys = ArrayList<Double>()
            xs.add(ax); ys.add(ay); xs.add(bx); ys.add(by)
            if (g.dirigido) for (s in doubleArrayOf(1.0, -1.0)) {
                val c = cos(0.4); val sn = s * sin(0.4)
                xs.add(Double.NaN); ys.add(Double.NaN)
                xs.add(bx - 0.08 * (ux * c - uy * sn)); ys.add(by - 0.08 * (ux * sn + uy * c))
                xs.add(bx); ys.add(by)
            }
            prim.add(Polilinea(xs.toDoubleArray(), ys.toDoubleArray(), color, if (resaltada) 3f else 1.3f))
            if (conPesos) prim.add(Texto((ax + bx) / 2 - 0.04 * uy, (ay + by) / 2 + 0.04 * ux, FormulaLegible.corto(a.peso), color, 10f, Alineacion.CENTRO))
        }
        val normales = (0 until g.n).filter { it !in nodosResaltados }
        prim.add(Puntos(DoubleArray(normales.size) { pos[normales[it]].first }, DoubleArray(normales.size) { pos[normales[it]].second }, COLOR_NODO, 6f))
        val marcados = nodosResaltados.toList()
        if (marcados.isNotEmpty()) prim.add(Puntos(DoubleArray(marcados.size) { pos[marcados[it]].first }, DoubleArray(marcados.size) { pos[marcados[it]].second }, COLOR_RESALTADA, 7f))
        for (i in 0 until g.n) {
            val (x, y) = pos[i]
            val etiqueta = nombres.getOrElse(i) { "${i + 1}" } + (valores?.get(i)?.let { if (it.isFinite()) " (${FormulaLegible.corto(it)})" else " (∞)" } ?: "")
            prim.add(Texto(x * 1.18, y * 1.18 - 0.03, etiqueta, COLOR_NODO, 11f, Alineacion.CENTRO))
        }
        return PlotScene(prim, EjeSpec("", min = -1.5, max = 1.5), EjeSpec("", min = -1.4, max = 1.4))
    }
}
