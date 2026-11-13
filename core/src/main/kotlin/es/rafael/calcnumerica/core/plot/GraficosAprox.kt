package es.rafael.calcnumerica.core.plot

import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.max

/** Las gráficas del módulo Aproximación (fase 17E): f frente a su aproximación, y el error |f − p| en escala logarítmica. */
object GraficosAprox {
    const val COLOR_F = 0xFF808080.toInt()
    const val COLOR_APROX = GraficosRaiz.COLOR_CURVA
    const val COLOR_ERROR = 0xFFC62828.toInt()

    /** f (gris, gruesa) y la aproximación (azul) en [a, b]; la ventana vertical es la de f (una aproximación que se dispara no la aplasta). */
    fun comparacion(f: (Double) -> Double, p: (Double) -> Double, a: Double, b: Double, marca: Double? = null): PlotScene? {
        val n = 600
        val xs = DoubleArray(n + 1) { a + (b - a) * it / n }
        val fs = DoubleArray(xs.size) { f(xs[it]).let { y -> if (y.isFinite()) y else Double.NaN } }
        val ps = DoubleArray(xs.size) { p(xs[it]).let { y -> if (y.isFinite()) y else Double.NaN } }
        val finitos = fs.filter { it.isFinite() }
        if (finitos.isEmpty()) return null
        val lo = finitos.min()
        val hi = finitos.max()
        val alto = max(hi - lo, 1e-9 * max(abs(hi), 1.0))
        val prim = ArrayList<Primitiva>()
        prim.add(Polilinea(xs, fs, COLOR_F, 4f))
        prim.add(Polilinea(xs, ps, COLOR_APROX, 2f))
        marca?.let { prim.add(LineaVertical(it, COLOR_ERROR, 1f, true)) }
        return PlotScene(prim, EjeSpec("x", min = a, max = b), EjeSpec("y", min = lo - 0.15 * alto, max = hi + 0.15 * alto))
    }

    /** log₁₀|f(x) − p(x)| en [a, b] (los ceros exactos, en 10⁻¹⁷). */
    fun error(f: (Double) -> Double, p: (Double) -> Double, a: Double, b: Double): PlotScene? {
        val n = 600
        val xs = DoubleArray(n + 1) { a + (b - a) * it / n }
        val es = DoubleArray(xs.size) { val d = abs(f(xs[it]) - p(xs[it])); if (d.isFinite()) log10(max(d, 1e-17)) else Double.NaN }
        if (es.none { it.isFinite() }) return null
        return PlotScene(listOf(Polilinea(xs, es, COLOR_ERROR, 2f)), EjeSpec("x", min = a, max = b), EjeSpec("log₁₀|f − p|"))
    }
}
