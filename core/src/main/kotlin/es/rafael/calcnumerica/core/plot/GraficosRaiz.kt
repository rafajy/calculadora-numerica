package es.rafael.calcnumerica.core.plot

import es.rafael.calcnumerica.core.common.Traza
import es.rafael.calcnumerica.core.roots.FuncionEscalar
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** Las gráficas del módulo de raíces (SPEC §4: «gráfica del residuo»). */
object GraficosRaiz {
    const val COLOR_CURVA = 0xFF1F4E8C.toInt()
    const val COLOR_PUNTOS = 0xFFC62828.toInt()
    const val COLOR_RAIZ = 0xFF2E7D32.toInt()
    const val COLOR_EJE = 0xFF9E9E9E.toInt()

    /**
     * |f(xₖ)| frente a la iteración k, con el eje vertical LOGARÍTMICO: se ve cuánto baja el residuo y a qué ritmo (una recta = convergencia
     * lineal; una curva que se acelera = superlineal). Los residuos exactamente 0 no se pueden dibujar en escala logarítmica y se omiten.
     * `null` si la traza no tiene las columnas `k` y `f(x)`.
     */
    fun residuo(traza: Traza): PlotScene? {
        val columnaK = traza.columnas.indexOf("k")
        val columnaF = traza.columnas.indexOf("f(x)")
        if (columnaK < 0 || columnaF < 0 || traza.filas.isEmpty()) return null
        val ks = DoubleArray(traza.filas.size) { traza.filas[it][columnaK] }
        val residuos = DoubleArray(traza.filas.size) { abs(traza.filas[it][columnaF]) }
        val validos = residuos.indices.filter { residuos[it] > 0.0 && residuos[it].isFinite() }
        val x = DoubleArray(validos.size) { ks[validos[it]] }
        val y = DoubleArray(validos.size) { residuos[validos[it]] }
        return PlotScene(
            listOf(Polilinea(x, y, COLOR_CURVA), Puntos(x, y, COLOR_PUNTOS)),
            ejeX = EjeSpec("iteración k"),
            ejeY = EjeSpec("|f(x)|", TipoEscala.LOGARITMICA),
            titulo = "Residuo",
        )
    }

    /**
     * La función f en [a, b] (muestreo uniforme de [muestras] puntos; donde no está definida, la línea se corta), el eje y = 0, los puntos de
     * las iteraciones (columnas `x` y `f(x)` de la [traza]) y la raíz marcada.
     */
    fun funcion(f: FuncionEscalar, a: Double, b: Double, traza: Traza?, raiz: Double?, muestras: Int = 400): PlotScene {
        val n = muestras.coerceAtLeast(2)
        val xs = DoubleArray(n) { a + (b - a) * it / (n - 1) }
        val ys = DoubleArray(n) { val v = f.evaluar(xs[it]); if (v.isFinite()) v else Double.NaN }
        val primitivas = ArrayList<Primitiva>()
        primitivas.add(LineaHorizontal(0.0, COLOR_EJE, 1f, false))
        primitivas.add(Polilinea(xs, ys, COLOR_CURVA))
        if (traza != null) {
            val cx = traza.columnas.indexOf("x")
            val cf = traza.columnas.indexOf("f(x)")
            if (cx >= 0 && cf >= 0) {
                val px = DoubleArray(traza.filas.size) { traza.filas[it][cx] }
                val py = DoubleArray(traza.filas.size) { traza.filas[it][cf] }
                primitivas.add(Puntos(px, py, COLOR_PUNTOS, 3f))
            }
        }
        if (raiz != null) primitivas.add(LineaVertical(raiz, COLOR_RAIZ))
        return PlotScene(primitivas, EjeSpec("x"), EjeSpec("f(x)"), "f(x)")
    }

    /** La ventana [a, b] para dibujar f: alrededor de las iteraciones de la [traza] con un margen, o alrededor de [raiz]. */
    fun ventana(traza: Traza?, raiz: Double?, intervalo: Pair<Double, Double>?): Pair<Double, Double> {
        var lo = Double.POSITIVE_INFINITY
        var hi = Double.NEGATIVE_INFINITY
        intervalo?.let { lo = min(lo, it.first); hi = max(hi, it.second) }
        val cx = traza?.columnas?.indexOf("x") ?: -1
        if (traza != null && cx >= 0) traza.filas.forEach { if (it[cx].isFinite()) { lo = min(lo, it[cx]); hi = max(hi, it[cx]) } }
        raiz?.takeIf { it.isFinite() }?.let { lo = min(lo, it); hi = max(hi, it) }
        if (!lo.isFinite() || !hi.isFinite()) return -1.0 to 1.0
        val ancho = if (hi > lo) hi - lo else max(abs(lo), 1.0) * 0.5
        return (lo - 0.15 * ancho) to (hi + 0.15 * ancho + if (hi > lo) 0.0 else ancho)
    }
}
