package es.rafael.calcnumerica.core.plot

/**
 * Construcción de la escena de los gráficos 2D interactivos: las primitivas ya muestreadas (en coordenadas de datos) más los ejes x = 0 e y = 0 y
 * los límites de los ejes FIJADOS a la [Vista]. Como las primitivas están en datos, un zoom o un desplazamiento solo cambia la vista: la escena
 * anterior se redibuja al instante (estirada) mientras en segundo plano se vuelve a muestrear para la vista nueva.
 */
object Graficos2D {
    const val COLOR_EJES = 0xFF9E9E9E.toInt()
    const val COLOR_ASINTOTA = 0xFFBDBDBD.toInt()

    /** Colores de las curvas (los de [GraficosRaiz.COLORES_RAICES], para que todo el programa pinte igual). */
    val COLORES: IntArray get() = GraficosRaiz.COLORES_RAICES

    fun color(indice: Int): Int = COLORES[indice % COLORES.size]

    fun escena(primitivas: List<Primitiva>, vista: Vista, titulo: String? = null): PlotScene {
        val todas = ArrayList<Primitiva>(primitivas.size + 2)
        todas.add(LineaHorizontal(0.0, COLOR_EJES, 1f, false))
        todas.add(LineaVertical(0.0, COLOR_EJES, 1f, false))
        todas.addAll(primitivas)
        return PlotScene(todas, EjeSpec("x", min = vista.xMin, max = vista.xMax), EjeSpec("y", min = vista.yMin, max = vista.yMax), titulo)
    }

    /** Las primitivas de una [curva] muestreada: la línea y, si [conAsintotas], una vertical discontinua en cada polo. */
    fun primitivas(curva: Curva, color: Int, conAsintotas: Boolean = true): List<Primitiva> {
        val lista = ArrayList<Primitiva>()
        if (conAsintotas) for (x in curva.asintotas) lista.add(LineaVertical(x, COLOR_ASINTOTA, 1f, true))
        lista.add(Polilinea(curva.xs, curva.ys, color, 1.8f))
        return lista
    }
}
