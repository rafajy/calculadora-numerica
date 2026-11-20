package es.rafael.calcnumerica.core.plot

import es.rafael.calcnumerica.core.ode.EsquemaEde
import es.rafael.calcnumerica.core.ode.OrdenesEde
import es.rafael.calcnumerica.core.ode.SimulacionEde
import es.rafael.calcnumerica.core.ode.SolucionRetardo

/** Fase 25F: los dibujos de las ecuaciones con retardo (con sus discontinuidades) y de las estocásticas (muestras, media, banda, histograma, órdenes). */
object GraficosEstocasticos {
    const val COLOR_MUESTRA = 0xFFB0BEC5.toInt()
    const val COLOR_BANDA = 0x331F4E8C

    /** Cada componente de la solución con retardo y una vertical discontinua en cada discontinuidad propagada. */
    fun retardo(s: SolucionRetardo, nombres: List<String>): PlotScene {
        val prim = ArrayList<Primitiva>()
        for (d in s.discontinuidades.take(50)) prim.add(LineaVertical(d, Graficos2D.COLOR_ASINTOTA, 1f, true))
        for (i in s.ys[0].indices) prim.add(Polilinea(s.ts, DoubleArray(s.ts.size) { s.ys[it][i] }, Graficos2D.color(i), 2f))
        return PlotScene(prim, EjeSpec("t"), EjeSpec(nombres.joinToString(", ")))
    }

    /** La componente [i]: hasta 20 trayectorias de muestra, la banda del 5 % al 95 % y la media. */
    fun trayectorias(s: SimulacionEde, i: Int, nombre: String): PlotScene {
        val prim = ArrayList<Primitiva>()
        val ts = s.ts
        prim.add(Relleno(ts + ts.reversedArray(), DoubleArray(ts.size) { s.p05[it][i] } + DoubleArray(ts.size) { s.p95[ts.size - 1 - it][i] }, COLOR_BANDA))
        for (m in s.muestras) prim.add(Polilinea(ts, DoubleArray(ts.size) { m[it][i] }, COLOR_MUESTRA, 0.8f))
        prim.add(Polilinea(ts, DoubleArray(ts.size) { s.media[it][i] }, Graficos2D.color(0), 2.4f))
        return PlotScene(prim, EjeSpec("t"), EjeSpec(nombre))
    }

    /** El histograma de los valores finales de la componente [i] con [barras] barras (densidad: el área total es 1). */
    fun histograma(s: SimulacionEde, i: Int, nombre: String, barras: Int = 30): PlotScene {
        val v = s.finales.map { it[i] }
        val lo = v.min(); val hi = v.max()
        val ancho = if (hi > lo) (hi - lo) / barras else 1.0
        val cuenta = IntArray(barras)
        for (x in v) cuenta[((x - lo) / ancho).toInt().coerceIn(0, barras - 1)]++
        val prim = ArrayList<Primitiva>()
        for (b in 0 until barras) {
            val x0 = lo + b * ancho; val x1 = x0 + ancho
            val y = cuenta[b] / (v.size * ancho)
            prim.add(Relleno(doubleArrayOf(x0, x1, x1, x0), doubleArrayOf(0.0, 0.0, y, y), Graficos2D.color(0) and 0x00FFFFFF or 0x99000000.toInt()))
        }
        return PlotScene(prim, EjeSpec(nombre), EjeSpec("densidad"))
    }

    /** Errores fuertes de los dos esquemas frente al paso, en log-log. */
    fun ordenes(o: OrdenesEde): PlotScene {
        val prim = ArrayList<Primitiva>()
        for ((k, e) in EsquemaEde.entries.withIndex()) {
            prim.add(Polilinea(o.pasos, o.errores[e]!!, Graficos2D.color(k), 2f))
            prim.add(Puntos(o.pasos, o.errores[e]!!, Graficos2D.color(k), 3.5f))
        }
        return PlotScene(prim, EjeSpec("dt", TipoEscala.LOGARITMICA), EjeSpec("error fuerte", TipoEscala.LOGARITMICA))
    }
}
