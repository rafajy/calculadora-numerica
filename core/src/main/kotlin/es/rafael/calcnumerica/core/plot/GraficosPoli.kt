package es.rafael.calcnumerica.core.plot

import es.rafael.calcnumerica.core.poly.Polinomio
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** Las gráficas del módulo Polinomios (fase 17B): p(x) con sus raíces reales, y todas las raíces en el plano complejo. */
object GraficosPoli {
    const val COLOR_CURVA = GraficosRaiz.COLOR_CURVA
    const val COLOR_RAIZ = 0xFFC62828.toInt()
    const val COLOR_EJE = 0xFF808080.toInt()

    /**
     * p(x) en un intervalo que contiene las partes reales de todas las raíces (con un margen), y las raíces reales marcadas. La ventana vertical se
     * ajusta a los valores entre las raíces (un polinomio de grado alto se dispara fuera de ellas y aplastaría lo interesante).
     */
    fun funcion(p: Polinomio, raicesRe: DoubleArray, raicesIm: DoubleArray): PlotScene? {
        if (p.grado < 1) return null
        var a = raicesRe.minOrNull() ?: -1.0
        var b = raicesRe.maxOrNull() ?: 1.0
        val ancho = max(b - a, max(1e-12 * max(abs(a), abs(b)), if (a == b && a == 0.0) 1.0 else 0.0))
        val margen = max(0.25 * ancho, if (ancho == 0.0) max(1.0, 0.5 * abs(a)) else 0.0)
        a -= margen
        b += margen
        val n = 600
        val xs = DoubleArray(n + 1) { if (it == n) b else a + (b - a) * it / n }
        val ys = DoubleArray(xs.size) { p.evaluar(xs[it]) }
        val finitos = ys.filter { it.isFinite() }
        if (finitos.isEmpty()) return null
        // ventana vertical: lo que toma p dentro del tramo de las raíces (más un margen), no en los extremos, donde crece como xⁿ
        val dentro = xs.indices.filter { xs[it] >= a + 0.5 * margen && xs[it] <= b - 0.5 * margen }.map { ys[it] }.filter { it.isFinite() }
        val base = dentro.ifEmpty { finitos }
        val yMin = min(base.min(), 0.0)
        val yMax = max(base.max(), 0.0)
        val alto = max(yMax - yMin, 1e-300)
        val reales = raicesRe.indices.filter { raicesIm[it] == 0.0 }
        val prim = ArrayList<Primitiva>()
        prim.add(LineaHorizontal(0.0, COLOR_EJE, 1f, true))
        prim.add(Polilinea(xs, ys, COLOR_CURVA, 2f))
        if (reales.isNotEmpty()) prim.add(Puntos(DoubleArray(reales.size) { raicesRe[reales[it]] }, DoubleArray(reales.size) { 0.0 }, COLOR_RAIZ, 5f))
        return PlotScene(prim, EjeSpec("x", min = a, max = b), EjeSpec("p(x)", min = yMin - 0.1 * alto, max = yMax + 0.1 * alto))
    }

    /** Las raíces como puntos del plano complejo (parte real, parte imaginaria), con los ejes. */
    fun planoComplejo(raicesRe: DoubleArray, raicesIm: DoubleArray): PlotScene? {
        if (raicesRe.isEmpty()) return null
        val r = max(raicesRe.indices.maxOf { max(abs(raicesRe[it]), abs(raicesIm[it])) } * 1.2, 1e-300)
        return PlotScene(
            listOf(LineaHorizontal(0.0, COLOR_EJE, 1f, true), LineaVertical(0.0, COLOR_EJE, 1f, true), Puntos(raicesRe.copyOf(), raicesIm.copyOf(), COLOR_RAIZ, 5f)),
            EjeSpec("Re", min = -r, max = r), EjeSpec("Im", min = -r, max = r),
        )
    }
}
