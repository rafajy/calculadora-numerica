package es.rafael.calcnumerica.core.plot

import es.rafael.calcnumerica.core.common.Valor

/**
 * Los puntos de unas curvas dibujadas como una tabla `curva, x, y` (formato largo: una fila por vértice, `curva` desde 1) para exportarla a CSV
 * (SPEC §8). Solo van los vértices finitos: un NaN (un corte de la línea, un polo) no es un dato. Son exactamente los puntos que se dibujan, no una
 * nueva evaluación.
 */
object TablaDeCurvas {
    /** Tope de filas (un CSV de más de un millón de filas no es un dato razonable de un gráfico). */
    const val MAX_FILAS = 1_000_000

    /** `null` si ninguna curva tiene puntos finitos. */
    fun deCurvas(curvas: List<Polilinea>): Valor.Tabla? {
        val filas = ArrayList<DoubleArray>()
        for ((k, c) in curvas.withIndex()) {
            for (i in c.xs.indices) {
                if (!c.xs[i].isFinite() || !c.ys[i].isFinite()) continue
                if (filas.size >= MAX_FILAS) return Valor.Tabla(COLUMNAS, filas)
                filas.add(doubleArrayOf(k + 1.0, c.xs[i], c.ys[i]))
            }
        }
        return if (filas.isEmpty()) null else Valor.Tabla(COLUMNAS, filas)
    }

    val COLUMNAS = listOf("curva", "x", "y")
}
