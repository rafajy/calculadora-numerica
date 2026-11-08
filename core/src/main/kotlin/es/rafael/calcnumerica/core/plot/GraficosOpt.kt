package es.rafael.calcnumerica.core.plot

import kotlin.math.abs
import kotlin.math.max

/**
 * Escenas de la optimización (SPEC §11): las **curvas de nivel con la trayectoria** de las iteraciones (y las curvas de las restricciones y otras marcas), el **frente de
 * Pareto** y una serie (p, valor) de la sensibilidad. Se calculan en `:core` (en segundo plano) y las dibuja el renderizador común.
 */
object GraficosOpt {
    const val COLOR_CAMINO = 0xFF202020.toInt()
    const val COLOR_INICIO = 0xFF2E7D32.toInt()
    const val COLOR_FINAL = 0xFFC62828.toInt()
    const val COLOR_RESTRICCION = 0xFF6A1B9A.toInt()
    const val COLOR_MARCA = 0xFFEF6C00.toInt()
    const val COLOR_SERIE = 0xFF1F4E8C.toInt()

    /**
     * Las curvas de nivel de f(x, y) en una vista que abarca la [trayectoria] y las [marcas] (con margen), con niveles que pasan por los iterados (cada iterado queda sobre
     * su curva) y unos niveles «redondos» más; las [restricciones] se dibujan como su curva c(x, y) = 0; el camino con su inicio (verde) y su final (rojo).
     */
    fun curvasConTrayectoria(
        f: (Double, Double) -> Double, trayectoria: List<DoubleArray>, restricciones: List<(Double, Double) -> Double> = emptyList(), marcas: List<DoubleArray> = emptyList(),
        celdas: Int = 90, etiquetaX: String = "x₁", etiquetaY: String = "x₂",
    ): PlotScene {
        val todos = trayectoria + marcas
        val vista = vistaQueAbarca(todos)
        val malla = Malla.evaluar(f, vista, celdas, celdas, null)
        val porIterados = trayectoria.map { f(it[0], it[1]) }.filter { it.isFinite() }.distinct().let { v -> if (v.size <= 10) v else List(10) { k -> v[k * (v.size - 1) / 9] } }
        val niveles = (porIterados + Contorno.nivelesDe(malla, 6)).distinct().sorted()
        val prim = ArrayList<Primitiva>()
        val lo = niveles.firstOrNull() ?: 0.0
        val hi = niveles.lastOrNull() ?: 1.0
        for (nivel in niveles) {
            val t = MarchingSquares.curvaNivel(malla, nivel, f)
            if (t.vacio) continue
            val pos = if (hi > lo) (nivel - lo) / (hi - lo) else 0.5
            prim.add(Polilinea(t.xs, t.ys, Contorno.colorNivel(pos), 1f))
        }
        for (c in restricciones) {
            val t = Contorno.implicita(c, vista, celdas, celdas)
            if (!t.vacio) prim.add(Polilinea(t.xs, t.ys, COLOR_RESTRICCION, 2.5f, discontinua = true))
        }
        if (trayectoria.isNotEmpty()) {
            val xs = DoubleArray(trayectoria.size) { trayectoria[it][0] }
            val ys = DoubleArray(trayectoria.size) { trayectoria[it][1] }
            prim.add(Polilinea(xs, ys, COLOR_CAMINO, 2f))
            prim.add(Puntos(xs, ys, COLOR_CAMINO, 2f))
            prim.add(Puntos(doubleArrayOf(xs.first()), doubleArrayOf(ys.first()), COLOR_INICIO, 5f))
            prim.add(Puntos(doubleArrayOf(xs.last()), doubleArrayOf(ys.last()), COLOR_FINAL, 5f))
        }
        if (marcas.isNotEmpty()) prim.add(Puntos(DoubleArray(marcas.size) { marcas[it][0] }, DoubleArray(marcas.size) { marcas[it][1] }, COLOR_MARCA, 5f))
        return PlotScene(prim, EjeSpec(etiquetaX, min = vista.xMin, max = vista.xMax), EjeSpec(etiquetaY, min = vista.yMin, max = vista.yMax))
    }

    /** El frente de Pareto (f₁, f₂): los puntos y la línea que los une, en orden de f₁. */
    fun frentePareto(puntos: List<Pair<Double, Double>>, etiquetaX: String = "f₁", etiquetaY: String = "f₂"): PlotScene {
        val orden = puntos.sortedBy { it.first }
        val xs = DoubleArray(orden.size) { orden[it].first }
        val ys = DoubleArray(orden.size) { orden[it].second }
        return PlotScene(listOf(Polilinea(xs, ys, COLOR_SERIE, 1.5f), Puntos(xs, ys, COLOR_FINAL, 3.5f)), EjeSpec(etiquetaX), EjeSpec(etiquetaY))
    }

    /** Una serie y(p) (la sensibilidad f*(p) o x*(p)). */
    fun serie(ps: DoubleArray, valores: DoubleArray, etiquetaX: String, etiquetaY: String): PlotScene =
        PlotScene(listOf(Polilinea(ps, valores, COLOR_SERIE, 2f), Puntos(ps, valores, COLOR_SERIE, 2.5f)), EjeSpec(etiquetaX), EjeSpec(etiquetaY))

    /** Un cuadrado (misma escala en los dos ejes) que contiene los puntos con un 40 % de margen. */
    private fun vistaQueAbarca(puntos: List<DoubleArray>): Vista {
        if (puntos.isEmpty()) return Vista(-1.0, 1.0, -1.0, 1.0)
        val xMin = puntos.minOf { it[0] }; val xMax = puntos.maxOf { it[0] }
        val yMin = puntos.minOf { it[1] }; val yMax = puntos.maxOf { it[1] }
        val cx = 0.5 * (xMin + xMax); val cy = 0.5 * (yMin + yMax)
        val lado = max(max(xMax - xMin, yMax - yMin), 1e-3 * max(1.0, max(abs(cx), abs(cy))))
        val medio = 0.7 * lado + 1e-12
        return Vista(cx - medio, cx + medio, cy - medio, cy + medio)
    }
}
