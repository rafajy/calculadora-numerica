package es.rafael.calcnumerica.core.plot

import es.rafael.calcnumerica.core.mesh.Malla

/** Gráficas de las mallas (fase 23G) y de los campos sobre ellas (23H): la malla con su frontera, la calidad y un campo nodal en color. */
object GraficosMalla {
    const val COLOR_LADOS = 0xFF9E9E9E.toInt()
    const val COLOR_MALO = 0xFFE53935.toInt()
    const val COLOR_REGULAR = 0xFFFFB300.toInt()
    const val COLOR_BUENO = 0xFF43A047.toInt()

    /** Los ejes con el mismo rango (la malla no se deforma si el gráfico es cuadrado). */
    private fun ejes(m: Malla): Pair<EjeSpec, EjeSpec> {
        val xmin = m.x.minOrNull() ?: 0.0; val xmax = m.x.maxOrNull() ?: 1.0
        val ymin = m.y.minOrNull() ?: 0.0; val ymax = m.y.maxOrNull() ?: 1.0
        val lado = maxOf(xmax - xmin, ymax - ymin, 1e-300) * 0.54
        val cx = 0.5 * (xmin + xmax); val cy = 0.5 * (ymin + ymax)
        return EjeSpec("x", min = cx - lado, max = cx + lado) to EjeSpec("y", min = cy - lado, max = cy + lado)
    }

    /** Las aristas de frontera, cada contorno con su color. */
    private fun frontera(m: Malla): List<Primitiva> = m.fronteras.map { f ->
        Polilinea(doubleArrayOf(m.x[f.a], m.x[f.b]), doubleArrayOf(m.y[f.a], m.y[f.b]), Graficos2D.color(f.frontera.contorno), 2f)
    }

    /** La malla: los lados de los triángulos y la frontera. */
    fun malla(m: Malla): PlotScene {
        val (ex, ey) = ejes(m)
        return PlotScene(listOf(Triangulos(m.x, m.y, m.triangulos(), null, COLOR_LADOS)) + frontera(m), ex, ey)
    }

    /** La calidad: cada triángulo por su ángulo mínimo (rojo < 20°, ámbar 20°–30°, verde ≥ 30°). */
    fun calidad(m: Malla): PlotScene {
        val (ex, ey) = ejes(m)
        val colores = IntArray(m.numTriangulos) { t -> val a = m.anguloMinimo(t); if (a < 20) COLOR_MALO else if (a < 30) COLOR_REGULAR else COLOR_BUENO }
        return PlotScene(listOf(Triangulos(m.x, m.y, m.triangulos(), colores, COLOR_LADOS, 0.4f)), ex, ey)
    }

    /**
     * Un campo nodal [valores] en color (viridis entre su mínimo y su máximo, con el valor medio de cada triángulo) y, si [conLados], los lados.
     * [rango] fija los extremos de la escala (si no, los del campo).
     */
    fun campo(m: Malla, valores: DoubleArray, conLados: Boolean = false, rango: Pair<Double, Double>? = null): PlotScene {
        require(valores.size == m.numNodos) { "un valor por nodo" }
        val (ex, ey) = ejes(m)
        val vmin = rango?.first ?: (valores.minOrNull() ?: 0.0)
        val vmax = rango?.second ?: (valores.maxOrNull() ?: 1.0)
        val ancho = if (vmax > vmin) vmax - vmin else 1.0
        val colores = IntArray(m.numTriangulos) { t ->
            val v = (valores[m.nodo(t, 0)] + valores[m.nodo(t, 1)] + valores[m.nodo(t, 2)]) / 3
            OrdenPintor.color(((v - vmin) / ancho).coerceIn(0.0, 1.0), 1.0)
        }
        return PlotScene(listOf(Triangulos(m.x, m.y, m.triangulos(), colores, if (conLados) COLOR_LADOS else null, 0.3f)) + frontera(m), ex, ey)
    }

    /** Un campo por triángulo (el estimador de error, 23H) en color, de su mínimo a su máximo. */
    fun porTriangulo(m: Malla, valores: DoubleArray): PlotScene {
        require(valores.size == m.numTriangulos) { "un valor por triángulo" }
        val (ex, ey) = ejes(m)
        val vmax = valores.maxOrNull()?.takeIf { it > 0 } ?: 1.0
        val colores = IntArray(m.numTriangulos) { OrdenPintor.color((valores[it] / vmax).coerceIn(0.0, 1.0), 1.0) }
        return PlotScene(listOf(Triangulos(m.x, m.y, m.triangulos(), colores, null)) + frontera(m), ex, ey)
    }
}
