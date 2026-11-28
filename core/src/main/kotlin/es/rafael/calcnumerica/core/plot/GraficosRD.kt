package es.rafael.calcnumerica.core.plot

import es.rafael.calcnumerica.core.bio.DispersionTuring
import es.rafael.calcnumerica.core.bio.SimulacionRD

/** Gráficas de la reacción-difusión (fase 26I). */
object GraficosRD {
    private const val GRIS = 0xFF757575.toInt()
    private const val ROJO = 0xFFC62828.toInt()

    /** El fotograma [k]: u(x) en 1D (con la misma escala vertical en todos) o el mapa de color de u(x, y) en 2D. */
    fun fotograma(s: SimulacionRD, k: Int): PlotScene {
        val p = s.problema
        val u = s.fotogramas[k]
        val lo = s.minimo
        val hi = s.maximo
        if (p.dimension == 1) {
            val h = p.longitud / p.celdas
            val x = DoubleArray(u.size) { (it + 0.5) * h }
            val margen = 0.05 * (hi - lo).let { if (it > 0) it else 1.0 }
            return PlotScene(listOf(Polilinea(x, u, Graficos2D.color(0), 2f)), EjeSpec("x", min = 0.0, max = p.longitud), EjeSpec("u", min = lo - margen, max = hi + margen))
        }
        val ancho = if (hi > lo) hi - lo else 1.0
        val n = p.celdas
        // la fila 0 de la rejilla se pinta abajo (y = 0), como la fila 0 de u
        val colores = IntArray(n * n) { q -> OrdenPintor.color((u[q] - lo) / ancho, 1.0) }
        return PlotScene(listOf(Rejilla(0.0, p.longitud, 0.0, p.longitud, n, n, colores)), EjeSpec("x", min = 0.0, max = p.longitud), EjeSpec("y", min = 0.0, max = p.longitud))
    }

    /** La posición del frente frente al tiempo, con la recta de la velocidad medida (pendiente) y la teórica 2√(rD) desde el mismo punto. */
    fun frente(s: SimulacionRD, teorica: Double?): PlotScene? {
        val (t, x) = s.frente ?: return null
        val prim = arrayListOf<Primitiva>(Polilinea(t, x, Graficos2D.color(0), 2f))
        if (teorica != null && t.size > 1) {
            val m = t.size / 2
            prim.add(Polilinea(doubleArrayOf(t[m], t.last()), doubleArrayOf(x[m], x[m] + teorica * (t.last() - t[m])), ROJO, 1.2f, discontinua = true))
        }
        return PlotScene(prim, EjeSpec("t"), EjeSpec("posición del frente (u = ½)"))
    }

    /** Re λ(k) con el cero y la banda inestable marcada. */
    fun dispersion(d: DispersionTuring): PlotScene {
        val prim = arrayListOf<Primitiva>(LineaHorizontal(0.0, GRIS, 1f))
        d.banda?.let { (a, b) -> prim.add(LineaVertical(a, ROJO, 1f)); prim.add(LineaVertical(b, ROJO, 1f)) }
        prim.add(Polilinea(d.k, d.reLambda, Graficos2D.color(0), 2f))
        val lo = d.reLambda.min()
        val hi = d.reLambda.max()
        return PlotScene(prim, EjeSpec("k (número de onda)"), EjeSpec("Re λ", min = maxOf(lo, -3 * kotlin.math.abs(hi) - 1e-12), max = hi + 0.1 * (hi - lo)))
    }
}
