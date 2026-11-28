package es.rafael.calcnumerica.core.plot

import es.rafael.calcnumerica.core.bio.AjusteDosis
import es.rafael.calcnumerica.core.bio.AjusteEnzima
import es.rafael.calcnumerica.core.bio.Enzimas
import kotlin.math.exp
import kotlin.math.ln

/** Gráficas de la cinética enzimática y la dosis-respuesta (fase 26C). */
object GraficosEnzimas {
    private const val PUNTOS = 200
    private const val GRIS = 0xFF757575.toInt()

    /** Los niveles de inhibidor distintos (uno solo, 0, sin inhibidor). */
    private fun niveles(a: AjusteEnzima): List<Double> = a.i?.distinct()?.sorted() ?: listOf(0.0)

    /** v frente a S: los datos (un color por nivel de inhibidor) y la curva ajustada de cada nivel, de 0 a 1,1·máx S. */
    fun velocidad(a: AjusteEnzima): PlotScene {
        val prim = ArrayList<Primitiva>()
        val sMax = a.s.max() * 1.1
        val s = a.s
        val v = a.v
        val ii = a.i
        for ((k, nivel) in niveles(a).withIndex()) {
            val xs = DoubleArray(PUNTOS + 1) { sMax * it / PUNTOS }
            prim.add(Polilinea(xs, DoubleArray(xs.size) { Enzimas.velocidad(a.modelo, a.parametros, xs[it], nivel) }, Graficos2D.color(k), 2f))
            val idx = s.indices.filter { (ii?.get(it) ?: 0.0) == nivel }
            prim.add(Puntos(DoubleArray(idx.size) { s[idx[it]] }, DoubleArray(idx.size) { v[idx[it]] }, Graficos2D.color(k), 4f))
        }
        if (!a.modelo.conInhibidor) prim.add(LineaHorizontal(a.parametros[0], GRIS, 1f))
        return PlotScene(prim, EjeSpec("S", min = 0.0), EjeSpec("v", min = 0.0))
    }

    /**
     * Doble recíproca 1/v frente a 1/S: los datos, el ajuste directo transformado y (con Michaelis–Menten) la recta de Lineweaver–Burk, discontinua.
     * Solo los puntos con S y v positivos.
     */
    fun dobleReciproca(a: AjusteEnzima): PlotScene? {
        val s = a.s
        val v = a.v
        val ii = a.i
        val usados = s.indices.filter { s[it] > 0 && v[it] > 0 }
        if (usados.size < 2) return null
        val prim = ArrayList<Primitiva>()
        val xMax = usados.maxOf { 1 / s[it] } * 1.05
        val xMin = usados.minOf { 1 / s[it] }
        for ((k, nivel) in niveles(a).withIndex()) {
            val xs = DoubleArray(PUNTOS + 1) { xMin + (xMax - xMin) * it / PUNTOS }
            prim.add(Polilinea(xs, DoubleArray(xs.size) { 1 / Enzimas.velocidad(a.modelo, a.parametros, 1 / xs[it], nivel) }, Graficos2D.color(k), 2f))
            val idx = usados.filter { (ii?.get(it) ?: 0.0) == nivel }
            prim.add(Puntos(DoubleArray(idx.size) { 1 / s[idx[it]] }, DoubleArray(idx.size) { 1 / v[idx[it]] }, Graficos2D.color(k), 4f))
        }
        a.lineweaverBurk?.let { lb ->
            // 1/v = (Km/Vmax)(1/S) + 1/Vmax, desde el corte con el eje (−1/Km) hasta el mayor 1/S
            val x0 = -1 / lb[1]
            prim.add(Polilinea(doubleArrayOf(x0, xMax), doubleArrayOf(0.0, lb[1] / lb[0] * xMax + 1 / lb[0]), GRIS, 1.5f, discontinua = true))
        }
        return PlotScene(prim, EjeSpec("1/S"), EjeSpec("1/v"))
    }

    /** La respuesta frente a la dosis en escala logarítmica, con la curva ajustada y la EC50 (o IC50) marcada. */
    fun dosis(d: AjusteDosis): PlotScene {
        val x = d.dosis
        val a = ln(x.min()) - 0.5
        val b = ln(x.max()) + 0.5
        val xs = DoubleArray(PUNTOS + 1) { exp(a + (b - a) * it / PUNTOS) }
        val prim = listOf(
            LineaVertical(d.parametros[2], GRIS, 1f),
            Polilinea(xs, DoubleArray(xs.size) { Enzimas.logistica4(d.parametros, xs[it]) }, Graficos2D.color(0), 2f),
            Puntos(x, d.respuesta, Graficos2D.color(1), 4f),
        )
        return PlotScene(prim, EjeSpec("dosis", TipoEscala.LOGARITMICA), EjeSpec("respuesta"))
    }
}
