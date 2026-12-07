package es.rafael.calcnumerica.core.plot

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.grid.EvolucionRejilla

/** Gráficas de las rejillas (fase 24G): un fotograma como mapa de colores y los recuentos por estado frente al paso. */
object GraficosRejilla {
    /** Los colores por omisión: 0 claro (vacío o muerto) y los demás estados con la paleta común. */
    fun paleta(estados: Int): IntArray = IntArray(estados) { if (it == 0) 0xFFF4F4F4.toInt() else Graficos2D.color(it - 1) }

    /** El fotograma [k] (la fila 0 arriba, como se lee una rejilla), con [colores] por estado. */
    fun fotograma(e: EvolucionRejilla, k: Int, colores: IntArray = paleta(e.estados)): PlotScene {
        val f = e.fotogramas[k.coerceIn(0, e.fotogramas.size - 1)]
        val c = e.columnas
        val filas = e.filas
        // la primitiva Rejilla pone la fila 0 abajo: se invierte el orden de las filas
        val cs = IntArray(filas * c) { q -> val fila = filas - 1 - q / c; colores[f[fila * c + q % c].toInt()] }
        return PlotScene(listOf(Rejilla(0.0, c.toDouble(), 0.0, filas.toDouble(), filas, c, cs)), EjeSpec("", min = 0.0, max = c.toDouble()), EjeSpec("", min = 0.0, max = filas.toDouble()))
    }

    /** El número de celdas de cada estado (sin el 0 si [sinCero]) frente al paso. */
    fun recuentos(e: EvolucionRejilla, sinCero: Boolean = true, colores: IntArray = paleta(e.estados)): PlotScene {
        val pasos = DoubleArray(e.recuentos.size) { it.toDouble() }
        val prim = (if (sinCero) 1 until e.estados else 0 until e.estados).map { s -> Polilinea(pasos, DoubleArray(pasos.size) { e.recuentos[it][s].toDouble() }, if (s == 0) Graficos2D.COLOR_EJES else colores[s], 2f) }
        return PlotScene(prim, EjeSpec("paso"), EjeSpec("celdas"))
    }
}
