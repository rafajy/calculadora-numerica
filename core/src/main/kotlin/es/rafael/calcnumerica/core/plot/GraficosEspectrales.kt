package es.rafael.calcnumerica.core.plot

import kotlin.math.abs
import kotlin.math.max

/**
 * Gráficas de los problemas espectrales (fase 23): las autofunciones de Sturm–Liouville y, para Schrödinger, el potencial con cada ψₙ desplazada a su
 * energía Eₙ (la imagen de los libros de mecánica cuántica).
 */
object GraficosEspectrales {
    /** Como mucho este número de curvas (más no se distinguen en un móvil). */
    const val MAX_CURVAS = 6

    /** Las primeras [MAX_CURVAS] autofunciones sobre la malla [x], cada una con el color [Graficos2D.color] de su índice. */
    fun autofunciones(x: DoubleArray, funciones: List<DoubleArray>): PlotScene? {
        if (x.size < 2 || funciones.isEmpty()) return null
        val prim = ArrayList<Primitiva>()
        for ((k, y) in funciones.take(MAX_CURVAS).withIndex()) prim.add(Polilinea(x, y, Graficos2D.color(k), 2f))
        prim.add(LineaHorizontal(0.0, COLOR_EJE, 1f, discontinua = false))
        return PlotScene(prim, EjeSpec("x"), EjeSpec("y"))
    }

    /**
     * El potencial [v] (gris) y cada ψₙ (o |ψₙ|² si [densidad]) escalada para que su altura máxima sea [fraccion] de la separación media entre niveles
     * y desplazada a su energía Eₙ (con la línea discontinua del nivel). La ventana vertical recorta V donde se dispara (paredes): va de un poco por
     * debajo del mínimo de V a un poco por encima de la última energía.
     */
    fun schrodinger(x: DoubleArray, v: DoubleArray, energias: DoubleArray, funciones: List<DoubleArray>, densidad: Boolean, fraccion: Double = 0.4): PlotScene? {
        if (x.size < 2 || energias.isEmpty()) return null
        val k = minOf(MAX_CURVAS, energias.size, funciones.size)
        val vMin = v.filter { it.isFinite() }.minOrNull() ?: energias[0]
        val separacion = if (k > 1) (energias[k - 1] - energias[0]) / (k - 1) else max(abs(energias[0] - vMin), 1.0)
        val alto = fraccion * (if (separacion > 0) separacion else 1.0)
        val prim = ArrayList<Primitiva>()
        val techo = energias[k - 1] + 1.5 * alto + 0.2 * (energias[k - 1] - vMin)
        val suelo = vMin - 0.1 * (techo - vMin)
        // V recortado a la ventana (un NaN corta la línea donde se sale)
        prim.add(Polilinea(x, DoubleArray(v.size) { if (v[it].isFinite() && v[it] <= techo) v[it] else Double.NaN }, COLOR_POTENCIAL, 2f))
        for (n in 0 until k) {
            val y = funciones[n]
            val f = if (densidad) DoubleArray(y.size) { y[it] * y[it] } else y
            var m = 0.0
            for (t in f) m = max(m, abs(t))
            val s = if (m > 0) alto / m else 0.0
            prim.add(LineaHorizontal(energias[n], Graficos2D.color(n), 1f, discontinua = true))
            prim.add(Polilinea(x, DoubleArray(f.size) { energias[n] + s * f[it] }, Graficos2D.color(n), 2f))
        }
        return PlotScene(prim, EjeSpec("x"), EjeSpec(if (densidad) "E, |ψ|²" else "E, ψ", min = suelo, max = techo))
    }

    const val COLOR_EJE = 0xFF9E9E9E.toInt()
    /** Gris medio: se ve sobre el fondo claro y sobre el oscuro. */
    const val COLOR_POTENCIAL = 0xFF808080.toInt()
}
