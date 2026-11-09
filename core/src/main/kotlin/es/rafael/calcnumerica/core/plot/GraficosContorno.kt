package es.rafael.calcnumerica.core.plot

import es.rafael.calcnumerica.core.bvp.SolucionContorno

/** La gráfica de un problema de contorno (SPEC §14): y(t) y, discontinua, y′(t), con los colores de [Graficos2D.color] 0 y 1. */
object GraficosContorno {
    fun solucion(s: SolucionContorno): PlotScene? {
        val t = s.t
        if (t.size < 2) return null
        val prim = arrayListOf<Primitiva>(
            Polilinea(t, s.y, Graficos2D.color(0), 2f),
            Polilinea(t, s.dy, Graficos2D.color(1), 1.5f, discontinua = true),
        )
        if (s.puntos.isNotEmpty()) prim.add(Puntos(s.puntos, s.valores, GraficosInterp.COLOR_EVALUADOS, 5f))
        return PlotScene(prim, EjeSpec("t"), EjeSpec("y, y′"))
    }
}
