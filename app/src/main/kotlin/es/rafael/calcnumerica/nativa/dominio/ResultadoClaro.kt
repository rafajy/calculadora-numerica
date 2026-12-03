package es.rafael.calcnumerica.nativa.dominio

/**
 * Fase 30E (usabilidad, U9): el título de la pestaña de una gráfica del carrusel, corto para que quepa en una línea sin cortarse ni apilar las
 * pestañas («La función y las iteraciones»). La leyenda (lo que va entre paréntesis o tras los dos puntos) y el resto se dicen en el título
 * completo, encima de la gráfica: no se pierde nada.
 */
object TituloGrafica {
    /** Lo más largo que se escribe en una pestaña. */
    const val MAX = 28

    /** El título corto de [titulo]: hasta su leyenda y, si aún es largo, cortado en una palabra con «…». */
    fun corto(titulo: String): String {
        val t = titulo.trim()
        val corte = listOf(t.indexOf(" ("), t.indexOf(": ")).filter { it > 0 }.minOrNull()
        val base = (if (corte != null) t.substring(0, corte) else t).trim()
        if (base.length <= MAX) return base
        val espacio = base.lastIndexOf(' ', MAX - 1)
        return (if (espacio > 0) base.substring(0, espacio) else base.substring(0, MAX - 1)).trimEnd(',', ';', ' ') + "…"
    }

    /** ¿Dice el título corto menos que [titulo]? (entonces el completo se escribe encima de la gráfica). */
    fun recortado(titulo: String): Boolean = corto(titulo) != titulo.trim()
}
