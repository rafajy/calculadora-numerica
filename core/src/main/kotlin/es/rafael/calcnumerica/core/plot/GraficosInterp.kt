package es.rafael.calcnumerica.core.plot

import es.rafael.calcnumerica.core.interp.Interpolante
import es.rafael.calcnumerica.core.interp.ResultadoSuavizado
import es.rafael.calcnumerica.core.interp.SplineCubico
import kotlin.math.max
import kotlin.math.min

/** La gráfica del módulo de interpolación (SPEC §12): los datos, el interpolante y los puntos evaluados. */
object GraficosInterp {
    const val COLOR_CURVA = GraficosRaiz.COLOR_CURVA
    const val COLOR_DATOS = 0xFF202020.toInt()
    const val COLOR_EVALUADOS = 0xFFC62828.toInt()

    /** Como mucho se dibujan estos puntos de datos (con 10⁵ nodos solo se vería una mancha). */
    const val MAX_PUNTOS_DIBUJADOS = 2000

    /**
     * El interpolante muestreado en el intervalo de los datos (ampliado hasta los puntos evaluados, si alguno extrapola), los datos y los
     * puntos evaluados. Si el polinomio oscila muy por encima de los datos (Runge), la ventana vertical se fija a los datos con un margen,
     * para que se vean (la curva sale por arriba o por abajo).
     */
    fun interpolante(interp: Interpolante, x: DoubleArray, y: DoubleArray, puntos: DoubleArray, valores: DoubleArray): PlotScene? {
        if (x.isEmpty()) return null
        var a = x.min()
        var b = x.max()
        if (interp !is SplineCubico) for (p in puntos) { a = min(a, p); b = max(b, p) }
        if (a == b) { a -= 1.0; b += 1.0 }
        val muestras = if (interp is SplineCubico) min(8000, max(600, 8 * x.size)) else 600
        val cx = DoubleArray(muestras + 1) { if (it == muestras) b else a + (b - a) * it / muestras }
        val cy = DoubleArray(cx.size) { interp.evaluar(cx[it]) }
        val prim = ArrayList<Primitiva>()
        prim.add(Polilinea(cx, cy, COLOR_CURVA, 2f))
        val paso = max(1, (x.size + MAX_PUNTOS_DIBUJADOS - 1) / MAX_PUNTOS_DIBUJADOS)
        val ix = x.indices.filter { it % paso == 0 }
        prim.add(Puntos(DoubleArray(ix.size) { x[ix[it]] }, DoubleArray(ix.size) { y[ix[it]] }, COLOR_DATOS, 3.5f))
        if (puntos.isNotEmpty()) prim.add(Puntos(puntos.copyOf(), valores.copyOf(), COLOR_EVALUADOS, 5f))
        // ventana vertical: la de los datos si la curva se dispara (más de 3 veces su altura por encima o por debajo)
        var yMin = y.min()
        var yMax = y.max()
        for (v in valores) if (v.isFinite()) { yMin = min(yMin, v); yMax = max(yMax, v) }
        val alto = max(yMax - yMin, 1e-300 + 1e-12 * max(-yMin, yMax))
        val cyFinitos = cy.filter { it.isFinite() }
        val dispara = cyFinitos.isNotEmpty() && (cyFinitos.max() > yMax + 3 * alto || cyFinitos.min() < yMin - 3 * alto)
        val ejeY = if (dispara) EjeSpec("y", min = yMin - alto, max = yMax + alto) else EjeSpec("y")
        return PlotScene(prim, EjeSpec("x"), ejeY)
    }

    /** Los residuos yᵢ − ŷᵢ frente a x con la línea del cero: un patrón (curvatura, embudo) dice que el modelo no basta. */
    fun residuos(x: DoubleArray, r: DoubleArray): PlotScene? {
        if (x.isEmpty() || x.size != r.size) return null
        val paso = max(1, (x.size + MAX_PUNTOS_DIBUJADOS - 1) / MAX_PUNTOS_DIBUJADOS)
        val ix = x.indices.filter { it % paso == 0 }
        return PlotScene(
            listOf(LineaHorizontal(0.0, COLOR_CURVA, 1f, true), Puntos(DoubleArray(ix.size) { x[ix[it]] }, DoubleArray(ix.size) { r[ix[it]] }, COLOR_DATOS, 3.5f)),
            EjeSpec("x"), EjeSpec("residuo"),
        )
    }

    /**
     * Los datos (puntos) y lo suavizado (línea): el spline de suavizado muestreado entre los nodos; la media móvil y Savitzky–Golay, la poligonal
     * por los valores suavizados (es lo que guarda su función tabulada).
     */
    fun suavizado(r: ResultadoSuavizado): PlotScene? {
        val x = r.x
        if (x.size < 2) return null
        val f = r.funcion
        val linea = if (f.esSpline) {
            val a = x.first()
            val b = x.last()
            val muestras = min(8000, max(600, 8 * x.size))
            val cx = DoubleArray(muestras + 1) { if (it == muestras) b else a + (b - a) * it / muestras }
            Polilinea(cx, DoubleArray(cx.size) { f.evaluar(cx[it]) ?: Double.NaN }, COLOR_CURVA, 2f)
        } else {
            Polilinea(x.copyOf(), r.suavizado.copyOf(), COLOR_CURVA, 2f)
        }
        val paso = max(1, (x.size + MAX_PUNTOS_DIBUJADOS - 1) / MAX_PUNTOS_DIBUJADOS)
        val ix = x.indices.filter { it % paso == 0 }
        return PlotScene(listOf(Puntos(DoubleArray(ix.size) { x[ix[it]] }, DoubleArray(ix.size) { r.y[ix[it]] }, COLOR_DATOS, 3f), linea), EjeSpec("x"), EjeSpec("y"))
    }
}
