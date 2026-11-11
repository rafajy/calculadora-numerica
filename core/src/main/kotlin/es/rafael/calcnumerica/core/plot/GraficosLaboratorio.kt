package es.rafael.calcnumerica.core.plot

import es.rafael.calcnumerica.core.common.EstudioConvergencia
import es.rafael.calcnumerica.core.common.Sensibilidad
import kotlin.math.pow

/** Las gráficas del módulo Comparaciones (SPEC §15): la curva de convergencia y la de sensibilidad. */
object GraficosLaboratorio {
    /**
     * Error frente a h en ejes logarítmicos (la pendiente es el orden), con la recta de pendiente teórica (discontinua) que pasa por el
     * primer punto. `null` si hay menos de dos errores positivos.
     */
    fun convergencia(e: EstudioConvergencia): PlotScene? {
        val puntos = e.niveles.filter { (it.error ?: 0.0) > 0.0 && it.h > 0.0 }
        if (puntos.size < 2) return null
        val hs = DoubleArray(puntos.size) { puntos[it].h }
        val err = DoubleArray(puntos.size) { puntos[it].error!! }
        val prim = arrayListOf<Primitiva>(Polilinea(hs, err, Graficos2D.color(0), 2f), Puntos(hs, err, Graficos2D.color(0), 4f))
        e.ordenTeorico?.let { p ->
            val teorica = DoubleArray(hs.size) { err[0] * (hs[it] / hs[0]).pow(p) }
            prim.add(Polilinea(hs, teorica, Graficos2D.color(1), 1.5f, discontinua = true))
        }
        return PlotScene(prim, EjeSpec("h", TipoEscala.LOGARITMICA), EjeSpec(if (e.referencia != null) "error real" else "error estimado", TipoEscala.LOGARITMICA))
    }

    /** El resultado frente al parámetro. `null` si hay menos de dos puntos con valor. */
    fun sensibilidad(s: Sensibilidad): PlotScene? {
        val puntos = s.puntos.filter { it.valor != null }
        if (puntos.size < 2) return null
        val ps = DoubleArray(puntos.size) { puntos[it].p }
        val vs = DoubleArray(puntos.size) { puntos[it].valor!! }
        return PlotScene(listOf(Polilinea(ps, vs, Graficos2D.color(0), 2f), Puntos(ps, vs, Graficos2D.color(0), 4f)), EjeSpec(s.parametro), EjeSpec("valor"))
    }
}
