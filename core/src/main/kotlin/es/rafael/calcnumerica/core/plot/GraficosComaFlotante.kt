package es.rafael.calcnumerica.core.plot

import es.rafael.calcnumerica.core.common.ComaFlotante
import es.rafael.calcnumerica.core.common.FilaFormulas

/** La gráfica del laboratorio de coma flotante (fase 21D): el error relativo de las dos fórmulas frente a x, en escala log-log. */
object GraficosComaFlotante {
    const val COLOR_F1 = GraficosRaiz.COLOR_CURVA
    const val COLOR_F2 = 0xFFE65100.toInt()
    const val COLOR_U = 0xFF757575.toInt()

    /**
     * Error relativo de f₁ (continua) y f₂ (discontinua) frente a la referencia; un error 0 se dibuja en [ComaFlotante.SUELO_GRAFICA] y la
     * línea gris es u = 2⁻⁵³ (lo mejor que puede dar un double). `null` si no hay al menos dos puntos con valor.
     */
    fun errores(filas: List<FilaFormulas>, logaritmicaX: Boolean): PlotScene? {
        if (filas.size < 2) return null
        val xs = DoubleArray(filas.size) { filas[it].x }
        fun ys(e: (FilaFormulas) -> Double) = DoubleArray(filas.size) { i -> e(filas[i]).let { if (it.isNaN()) Double.NaN else maxOf(it, ComaFlotante.SUELO_GRAFICA) } }
        val e1 = ys { it.error1 }
        val e2 = ys { it.error2 }
        if (e1.all { it.isNaN() } && e2.all { it.isNaN() }) return null
        val u = Polilinea(doubleArrayOf(xs.first(), xs.last()), doubleArrayOf(ComaFlotante.U, ComaFlotante.U), COLOR_U, 1f, discontinua = true)
        return PlotScene(
            listOf(u, Polilinea(xs, e1, COLOR_F1, 2f), Polilinea(xs.copyOf(), e2, COLOR_F2, 2f, discontinua = true)),
            EjeSpec("x", if (logaritmicaX) TipoEscala.LOGARITMICA else TipoEscala.LINEAL),
            EjeSpec("error relativo", TipoEscala.LOGARITMICA),
        )
    }
}
