package es.rafael.calcnumerica.core.plot

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.series.Bifurcacion
import es.rafael.calcnumerica.core.series.Estabilidad
import es.rafael.calcnumerica.core.series.Orbita
import kotlin.math.max
import kotlin.math.min

/** Las gráficas del módulo Iteraciones (fase 19H): telaraña, serie temporal, diagrama de bifurcación y λ(r). */
object GraficosIteraciones {
    const val COLOR_CURVA = GraficosRaiz.COLOR_CURVA
    const val COLOR_DIAGONAL = GraficosRaiz.COLOR_EJE
    const val COLOR_CAMINO = 0xFFC62828.toInt()
    const val COLOR_ESTABLE = 0xFF2E7D32.toInt()
    const val COLOR_INESTABLE = 0xFF6A1B9A.toInt()
    const val COLOR_CICLO = 0xFFEF6C00.toInt()
    const val MAX_PASOS_TELARANA = 200
    private const val MUESTRAS_CURVA = 401

    /**
     * **Diagrama de telaraña**: y = g(x) e y = x en la ventana de la órbita, y el camino (x₀, x₀) → (x₀, x₁) → (x₁, x₁) → (x₁, x₂) … de los
     * primeros [MAX_PASOS_TELARANA] pasos; los puntos fijos sobre la diagonal (verde si son estables) y los del ciclo en naranja.
     */
    fun telarana(g: (Double) -> Double, o: Orbita): PlotScene {
        val a = o.a
        val b = o.b
        val xs = DoubleArray(MUESTRAS_CURVA) { a + (b - a) * it / (MUESTRAS_CURVA - 1) }
        val ys = DoubleArray(MUESTRAS_CURVA) { g(xs[it]).let { y -> if (y.isFinite()) y else Double.NaN } }
        val it = o.iterados
        val pasos = min(o.n, MAX_PASOS_TELARANA)
        val cx = DoubleArray(1 + 2 * pasos)
        val cy = DoubleArray(1 + 2 * pasos)
        cx[0] = it[0]; cy[0] = it[0]
        for (k in 1..pasos) {
            cx[2 * k - 1] = it[k - 1]; cy[2 * k - 1] = it[k]
            cx[2 * k] = it[k]; cy[2 * k] = it[k]
        }
        // la ventana vertical: la de x y el grueso de g (sin que un polo la aplaste)
        val finitos = ys.filter { it.isFinite() }.sorted()
        val lo = min(a, finitos.getOrNull((finitos.size * 0.02).toInt()) ?: a)
        val hi = max(b, finitos.getOrNull((finitos.size * 0.98).toInt().coerceAtMost(finitos.size - 1)) ?: b)
        val margen = 0.05 * (hi - lo)
        val prim = ArrayList<Primitiva>()
        prim.add(Polilinea(xs, ys, COLOR_CURVA, 2f))
        prim.add(Polilinea(doubleArrayOf(a, b), doubleArrayOf(a, b), COLOR_DIAGONAL, 1.2f, discontinua = true))
        prim.add(Polilinea(cx, cy, COLOR_CAMINO, 1.2f))
        val estables = o.puntosFijos.filter { it.estabilidad == Estabilidad.ESTABLE }
        val otros = o.puntosFijos.filter { it.estabilidad != Estabilidad.ESTABLE }
        if (otros.isNotEmpty()) prim.add(Puntos(DoubleArray(otros.size) { otros[it].x }, DoubleArray(otros.size) { otros[it].x }, COLOR_INESTABLE, 4f))
        if (estables.isNotEmpty()) prim.add(Puntos(DoubleArray(estables.size) { estables[it].x }, DoubleArray(estables.size) { estables[it].x }, COLOR_ESTABLE, 4.5f))
        o.ciclo?.takeIf { it.periodo > 1 }?.let { c -> prim.add(Puntos(c.puntos, c.puntos, COLOR_CICLO, 4f)) }
        return PlotScene(prim, EjeSpec("x", min = a, max = b), EjeSpec("g(x)", min = lo - margen, max = hi + margen))
    }

    /** xₙ frente a n: los iterados como puntos unidos por una línea fina. */
    fun serieTemporal(o: Orbita): PlotScene {
        val ys = o.iterados
        val ns = DoubleArray(ys.size) { it.toDouble() }
        return PlotScene(listOf(Polilinea(ns, ys, COLOR_CURVA, 1f), Puntos(ns, ys, COLOR_CAMINO, 2.5f)), EjeSpec("n"), EjeSpec("x(n)"))
    }

    /**
     * Fase 28E: xₙ frente a n, una línea por componente (hasta 2000 términos). Si crece como ρⁿ y todos los valores son positivos, en escala
     * logarítmica (Fibonacci se ve como una recta de pendiente log φ).
     */
    fun recurrencia(r: es.rafael.calcnumerica.core.series.Recurrencia): PlotScene {
        val filas = r.orbita.take(2001)
        val ns = DoubleArray(filas.size) { it.toDouble() }
        val prims = ArrayList<Primitiva>()
        for (j in 0 until r.dimension) {
            val ys = DoubleArray(filas.size) { filas[it][j] }
            val color = Graficos2D.color(j)
            prims.add(Polilinea(ns, ys, color, 1.2f))
            if (filas.size <= 200) prims.add(Puntos(ns, ys, color, 2.5f))
        }
        val logaritmica = r.comportamiento == es.rafael.calcnumerica.core.series.ComportamientoRecurrencia.DIVERGE && filas.all { f -> f.all { it > 0 && it.isFinite() } }
        return PlotScene(prims, EjeSpec("n"), EjeSpec("x(n)", if (logaritmica) TipoEscala.LOGARITMICA else TipoEscala.LINEAL))
    }

    /** El diagrama de bifurcación: un punto pequeño por cada (r, x) dibujado. */
    fun bifurcacion(d: Bifurcacion): PlotScene =
        PlotScene(listOf(Puntos(d.puntosR, d.puntosX, COLOR_CURVA, 0.8f)), EjeSpec("r", min = d.rs.first(), max = d.rs.last()), EjeSpec("x"))

    /** λ(r) con la línea λ = 0 (por encima, caos); −∞ (superestable) queda bajo el borde inferior y un NaN corta la línea. */
    fun lyapunov(d: Bifurcacion): PlotScene? {
        val finitos = d.lyapunov.filter { it.isFinite() }
        if (finitos.isEmpty()) return null
        val suelo = max(finitos.min(), -5.0)
        val techo = max(finitos.max(), 0.5)
        val ys = DoubleArray(d.lyapunov.size) { val l = d.lyapunov[it]; if (l == Double.NEGATIVE_INFINITY || l < suelo) suelo - 1 else l }
        val margen = 0.05 * (techo - suelo)
        return PlotScene(
            listOf(LineaHorizontal(0.0, COLOR_DIAGONAL, 1.2f, true), Polilinea(d.rs, ys, COLOR_CAMINO, 1.5f)),
            EjeSpec("r", min = d.rs.first(), max = d.rs.last()), EjeSpec("λ", min = suelo - margen, max = techo + margen),
        )
    }
}
