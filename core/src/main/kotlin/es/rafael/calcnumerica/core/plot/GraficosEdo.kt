package es.rafael.calcnumerica.core.plot

import es.rafael.calcnumerica.core.ode.SolucionEdo

/** Las gráficas del módulo de EDO (SPEC §13): cada estado frente a t, con el color de [Graficos2D.color] (el mismo que su leyenda en la app). */
object GraficosEdo {
    /** Como mucho se dibujan tantos estados (los demás siguen en la tabla). */
    const val MAX_ESTADOS = 6

    fun estados(s: SolucionEdo): PlotScene? {
        val t = s.t
        if (t.size < 2) return null
        val y = s.y
        val prim = (0 until minOf(s.nombres.size, MAX_ESTADOS)).map { i ->
            Polilinea(t, DoubleArray(t.size) { y[it][i] }, Graficos2D.color(i), 2f)
        }
        return PlotScene(prim, EjeSpec("t"), EjeSpec(if (s.nombres.size == 1) s.nombres[0] else "estados"))
    }

    /** El **diagrama de fases**: el estado [j] frente al [i] (el inicio, un punto verde; el final, uno rojo). */
    fun fases(s: SolucionEdo, i: Int, j: Int): PlotScene? {
        val y = s.y
        if (y.size < 2 || i !in s.nombres.indices || j !in s.nombres.indices) return null
        val xs = DoubleArray(y.size) { y[it][i] }
        val ys = DoubleArray(y.size) { y[it][j] }
        return PlotScene(
            listOf(
                Polilinea(xs, ys, Graficos2D.color(0), 2f),
                Puntos(doubleArrayOf(xs.first()), doubleArrayOf(ys.first()), GraficosOpt.COLOR_INICIO, 5f),
                Puntos(doubleArrayOf(xs.last()), doubleArrayOf(ys.last()), GraficosOpt.COLOR_FINAL, 5f),
            ),
            EjeSpec(s.nombres[i]), EjeSpec(s.nombres[j]),
        )
    }
}
