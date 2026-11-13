package es.rafael.calcnumerica.core.plot

import es.rafael.calcnumerica.core.pde.SolucionEvolucion
import es.rafael.calcnumerica.core.pde.SolucionPoisson
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** Las gráficas del módulo EDP (fase 17G): el perfil u(x, t) de un instante (para animarlo) y los mapas de calor x–t y x–y. */
object GraficosEdp {
    const val COLOR_PERFIL = GraficosRaiz.COLOR_CURVA
    const val COLOR_INICIAL = 0xFF9E9E9E.toInt()

    /** Como mucho, celdas por lado de un mapa de calor (se dibujan como rectángulos). */
    const val MAX_CELDAS = 120

    /** El mínimo y el máximo de u en todos los perfiles guardados, con margen: la ventana fija de la animación (no se reescala al avanzar). */
    fun ventana(s: SolucionEvolucion): Pair<Double, Double> {
        var lo = Double.POSITIVE_INFINITY
        var hi = Double.NEGATIVE_INFINITY
        for (p in s.perfiles) for (v in p) { lo = min(lo, v); hi = max(hi, v) }
        if (!lo.isFinite()) return -1.0 to 1.0
        val alto = max(hi - lo, 1e-9 * max(max(abs(lo), abs(hi)), 1e-300))
        return lo - 0.08 * alto to hi + 0.08 * alto
    }

    /** El perfil del instante [k] (azul) sobre el inicial (gris, discontinuo), con la ventana vertical de toda la evolución. */
    fun perfil(s: SolucionEvolucion, k: Int, ventana: Pair<Double, Double> = ventana(s)): PlotScene {
        val i = k.coerceIn(0, s.perfiles.size - 1)
        val prim = ArrayList<Primitiva>()
        if (i > 0) prim.add(Polilinea(s.x, s.perfiles[0], COLOR_INICIAL, 1.5f, discontinua = true))
        prim.add(Polilinea(s.x, s.perfiles[i], COLOR_PERFIL, 2.5f))
        return PlotScene(prim, EjeSpec("x", min = s.x.first(), max = s.x.last()), EjeSpec("u", min = ventana.first, max = ventana.second))
    }

    /** Índices de [n] valores reducidos a como mucho [MAX_CELDAS] (muestreo uniforme, incluidos el primero y el último). */
    private fun muestras(n: Int): IntArray =
        if (n <= MAX_CELDAS) IntArray(n) { it } else IntArray(MAX_CELDAS) { ((it.toLong() * (n - 1)) / (MAX_CELDAS - 1)).toInt() }

    private fun rejilla(xMin: Double, xMax: Double, yMin: Double, yMax: Double, filas: IntArray, columnas: IntArray, valor: (Int, Int) -> Double): Pair<Rejilla, Pair<Double, Double>> {
        var lo = Double.POSITIVE_INFINITY
        var hi = Double.NEGATIVE_INFINITY
        for (f in filas) for (c in columnas) { val v = valor(f, c); if (v.isFinite()) { lo = min(lo, v); hi = max(hi, v) } }
        val ancho = if (hi > lo) hi - lo else 1.0
        val colores = IntArray(filas.size * columnas.size) { q ->
            val v = valor(filas[q / columnas.size], columnas[q % columnas.size])
            if (v.isFinite()) OrdenPintor.color((v - lo) / ancho, 1.0) else 0x00000000
        }
        return Rejilla(xMin, xMax, yMin, yMax, filas.size, columnas.size, colores) to (lo to hi)
    }

    /** Mapa de calor de u(x, t): x en horizontal, t en vertical (el inicio abajo). Devuelve también el mínimo y el máximo de la escala de color. */
    fun espacioTiempo(s: SolucionEvolucion): Pair<PlotScene, Pair<Double, Double>> {
        val (r, rango) = rejilla(s.x.first(), s.x.last(), 0.0, s.tFinal, muestras(s.perfiles.size), muestras(s.x.size)) { f, c -> s.perfiles[f][c] }
        return PlotScene(listOf(r), EjeSpec("x", min = s.x.first(), max = s.x.last()), EjeSpec("t", min = 0.0, max = s.tFinal)) to rango
    }

    /** Mapa de calor de u(x, y). */
    fun mapa(s: SolucionPoisson): Pair<PlotScene, Pair<Double, Double>> {
        val (r, rango) = rejilla(s.x.first(), s.x.last(), s.y.first(), s.y.last(), muestras(s.y.size), muestras(s.x.size)) { f, c -> s.u[f][c] }
        return PlotScene(listOf(r), EjeSpec("x", min = s.x.first(), max = s.x.last()), EjeSpec("y", min = s.y.first(), max = s.y.last())) to rango
    }

    /** El corte u(x, y_j) por la fila central (y_j más cercana al centro). */
    fun corte(s: SolucionPoisson): PlotScene {
        val j = s.y.size / 2
        val fila = s.u[j]
        val lo = fila.min()
        val hi = fila.max()
        val alto = max(hi - lo, 1e-9 * max(max(abs(lo), abs(hi)), 1e-300))
        return PlotScene(listOf(Polilinea(s.x, fila, COLOR_PERFIL, 2.5f)), EjeSpec("x", min = s.x.first(), max = s.x.last()), EjeSpec("u", min = lo - 0.08 * alto, max = hi + 0.08 * alto))
    }
}
