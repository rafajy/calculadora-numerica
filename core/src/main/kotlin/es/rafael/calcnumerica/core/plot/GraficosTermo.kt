package es.rafael.calcnumerica.core.plot

import es.rafael.calcnumerica.core.physics.CicloTermo
import es.rafael.calcnumerica.core.physics.IsotermasGas
import es.rafael.calcnumerica.core.physics.Proceso
import kotlin.math.max

/** Gráficas de la termodinámica (fase 26L). */
object GraficosTermo {
    private const val ROJO = 0xFFC62828.toInt()
    private const val GRIS = 0xFF424242.toInt()

    /** Las isotermas P(V) (V en escala logarítmica) con la recta de coexistencia de cada una y el punto crítico. */
    fun isotermas(s: IsotermasGas): PlotScene {
        val prim = ArrayList<Primitiva>()
        val v = s.v
        val c = s.critico
        val tope = c?.let { 2.0 * it.p } ?: s.p.maxOf { it[v.size / 5] }
        for ((k, p) in s.p.withIndex()) {
            val color = Graficos2D.color(k)
            prim.add(Polilinea(v, DoubleArray(v.size) { p[it].let { y -> if (y < -0.5 * tope || y > 1.5 * tope) Double.NaN else y } }, color, 1.6f))
            s.saturacion[k]?.let { sat -> prim.add(Polilinea(doubleArrayOf(sat.vLiquido, sat.vGas), doubleArrayOf(sat.presion, sat.presion), color, 2.4f)) }
            val i = v.size - 1
            prim.add(Texto(v[i], p[i], "${s.t[k].toInt()} K", color, 10f, Alineacion.DERECHA))
        }
        c?.let { prim.add(Puntos(doubleArrayOf(it.v), doubleArrayOf(it.p), ROJO, 5f)) }
        return PlotScene(prim, EjeSpec("V (L/mol)", TipoEscala.LOGARITMICA), EjeSpec("P (bar)", min = 0.0, max = tope))
    }

    /** El diagrama P–V del ciclo: cada proceso con su color (isotermo, adiabático, isobaro, isócoro) y los estados numerados. */
    fun ciclo(c: CicloTermo): PlotScene {
        val prim = ArrayList<Primitiva>()
        for (p in c.procesos) prim.add(Polilinea(p.curvaV, p.curvaP, Graficos2D.color(p.proceso.ordinal), 2f))
        val ps = DoubleArray(c.estados.size) { c.estados[it].p }
        val vs = DoubleArray(c.estados.size) { c.estados[it].v }
        prim.add(Puntos(vs, ps, GRIS, 4f))
        val n = if (c.cerrado) c.estados.size - 1 else c.estados.size
        val alto = ps.max()
        for (k in 0 until n) prim.add(Texto(vs[k], ps[k] + 0.03 * alto, "${k + 1}", GRIS, 11f, Alineacion.CENTRO))
        return PlotScene(prim, EjeSpec("V (L)", min = 0.0, max = max(vs.max() * 1.1, 1e-300)), EjeSpec("P (bar)", min = 0.0, max = alto * 1.12))
    }

    /** La leyenda de colores de los procesos. */
    fun colorDe(p: Proceso): Int = Graficos2D.color(p.ordinal)
}
