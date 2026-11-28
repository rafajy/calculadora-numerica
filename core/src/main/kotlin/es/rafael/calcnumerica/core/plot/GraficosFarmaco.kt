package es.rafael.calcnumerica.core.plot

import es.rafael.calcnumerica.core.bio.AjustePK
import es.rafael.calcnumerica.core.bio.Farmacocinetica
import es.rafael.calcnumerica.core.bio.PautaPK
import es.rafael.calcnumerica.core.bio.SimulacionPK

/** Gráficas de la farmacocinética (fase 26A). */
object GraficosFarmaco {
    private const val GRIS = 0xFF757575.toInt()
    private const val ROJO = 0xFFC62828.toInt()

    /**
     * C(t) con las dosis marcadas (líneas verticales), Cmax, y con dosis repetidas el máximo y el mínimo del estado estacionario (horizontales).
     * Con [logaritmica], en escala semilogarítmica (la fase terminal es una recta).
     */
    fun curva(s: SimulacionPK, logaritmica: Boolean = false): PlotScene {
        val prim = ArrayList<Primitiva>()
        for (t in s.tiemposDosis) prim.add(LineaVertical(t, GRIS, 1f))
        s.estacionario?.let { prim.add(LineaHorizontal(it.cmax, ROJO, 1f)); prim.add(LineaHorizontal(it.cmin, ROJO, 1f)) }
        val c = s.concentraciones
        val y = if (logaritmica) DoubleArray(c.size) { if (c[it] > 0) c[it] else Double.NaN } else c
        prim.add(Polilinea(s.tiempos, y, Graficos2D.color(0), 2f))
        prim.add(Puntos(doubleArrayOf(s.tmax), doubleArrayOf(s.cmax), ROJO, 5f))
        return PlotScene(prim, EjeSpec("t"), EjeSpec("C", if (logaritmica) TipoEscala.LOGARITMICA else TipoEscala.LINEAL, min = if (logaritmica) null else 0.0))
    }

    /** Los datos y la curva ajustada (lineal o semilogarítmica). */
    fun ajuste(a: AjustePK, pauta: PautaPK, logaritmica: Boolean): PlotScene {
        val fin = a.t.max() * 1.05
        val n = 400
        val ts = DoubleArray(n + 1) { fin * it / n }
        val ys = DoubleArray(ts.size) { Farmacocinetica.concentracion(a.pk, pauta, ts[it]).let { v -> if (logaritmica && v <= 0) Double.NaN else v } }
        val c = a.c
        val idx = c.indices.filter { !logaritmica || c[it] > 0 }
        val prim = listOf(
            Polilinea(ts, ys, Graficos2D.color(0), 2f),
            Puntos(DoubleArray(idx.size) { a.t[idx[it]] }, DoubleArray(idx.size) { c[idx[it]] }, Graficos2D.color(1), 4f),
        )
        return PlotScene(prim, EjeSpec("t"), EjeSpec("C", if (logaritmica) TipoEscala.LOGARITMICA else TipoEscala.LINEAL))
    }
}
