package es.rafael.calcnumerica.core.plot

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.signal.Espectro
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.max

/** Las gráficas del módulo Fourier (fase 17F): la señal (y la filtrada) en el tiempo y el espectro de amplitud. */
object GraficosSenal {
    const val COLOR_ORIGINAL = 0xFF808080.toInt()
    const val COLOR_SENAL = GraficosRaiz.COLOR_CURVA
    const val COLOR_PICO = 0xFFC62828.toInt()

    /** Como mucho, puntos por curva: más no se distinguen en un móvil y harían lento el dibujo. */
    const val MAX_PUNTOS = 4000

    /**
     * Reduce (x, y) a como mucho [MAX_PUNTOS] puntos SIN perder picos: cada tramo de muestras consecutivas se sustituye por su mínimo y su
     * máximo, en el orden en que aparecen (el dibujo de una señal larga se ve igual que con todas las muestras).
     */
    fun reducir(xs: DoubleArray, ys: DoubleArray): Pair<DoubleArray, DoubleArray> {
        val n = xs.size
        if (n <= MAX_PUNTOS) return xs to ys
        val tramo = ceil(n / (MAX_PUNTOS / 2.0)).toInt()
        val rx = ArrayList<Double>(MAX_PUNTOS + 2)
        val ry = ArrayList<Double>(MAX_PUNTOS + 2)
        var i = 0
        while (i < n) {
            val fin = minOf(n, i + tramo)
            var iMin = i
            var iMax = i
            for (j in i until fin) {
                if (ys[j] < ys[iMin]) iMin = j
                if (ys[j] > ys[iMax]) iMax = j
            }
            for (j in listOf(minOf(iMin, iMax), maxOf(iMin, iMax)).distinct()) { rx.add(xs[j]); ry.add(ys[j]) }
            i = fin
        }
        return rx.toDoubleArray() to ry.toDoubleArray()
    }

    private fun ventanaY(vararg series: DoubleArray): EjeSpec {
        val todos = series.flatMap { s -> s.filter { it.isFinite() } }
        val lo = todos.minOrNull() ?: 0.0
        val hi = todos.maxOrNull() ?: 1.0
        val alto = max(hi - lo, 1e-9 * max(max(abs(hi), abs(lo)), 1e-300))
        return EjeSpec("y", min = lo - 0.08 * alto, max = hi + 0.08 * alto)
    }

    /** La señal y_k en t₀ + k/fs; con [filtrada], la original en gris y la filtrada encima. */
    fun senal(t0: Double, fs: Double, y: DoubleArray, filtrada: DoubleArray? = null): PlotScene? {
        if (y.size < 2) return null
        val t = DoubleArray(y.size) { t0 + it / fs }
        val prim = ArrayList<Primitiva>()
        val (rx, ry) = reducir(t, y)
        prim.add(Polilinea(rx, ry, if (filtrada != null) COLOR_ORIGINAL else COLOR_SENAL, if (filtrada != null) 3f else 2f))
        filtrada?.let { val (fx, fy) = reducir(t, it); prim.add(Polilinea(fx, fy, COLOR_SENAL, 2f)) }
        return PlotScene(prim, EjeSpec("t", min = t.first(), max = t.last()), if (filtrada != null) ventanaY(y, filtrada) else ventanaY(y))
    }

    /** Amplitud frente a la frecuencia, con la frecuencia dominante marcada. */
    fun espectro(e: Espectro, marcarPico: Boolean = true): PlotScene {
        val (rx, ry) = reducir(e.frecuencias, e.amplitud)
        val prim = ArrayList<Primitiva>()
        prim.add(Polilinea(rx, ry, COLOR_SENAL, 2f))
        if (marcarPico && e.frecuenciaDominante > 0) {
            prim.add(LineaVertical(e.frecuenciaDominante, COLOR_PICO, 1f, true))
            prim.add(Puntos(doubleArrayOf(e.frecuenciaDominante), doubleArrayOf(e.amplitudDominante), COLOR_PICO, 4f))
        }
        val maxA = max(e.amplitud.max(), e.amplitudDominante).let { if (it > 0) it else 1.0 }
        return PlotScene(prim, EjeSpec("f", min = 0.0, max = e.frecuencias.last()), EjeSpec("amplitud", min = 0.0, max = 1.1 * maxA))
    }

    /** El espectro de la señal original (gris) y el de la filtrada (azul), para ver qué banda quita el filtro. */
    fun espectros(antes: Espectro, despues: Espectro): PlotScene {
        val (ax, ay) = reducir(antes.frecuencias, antes.amplitud)
        val (dx, dy) = reducir(despues.frecuencias, despues.amplitud)
        val maxA = max(antes.amplitud.max(), despues.amplitud.max()).let { if (it > 0) it else 1.0 }
        return PlotScene(
            listOf(Polilinea(ax, ay, COLOR_ORIGINAL, 3f), Polilinea(dx, dy, COLOR_SENAL, 2f)),
            EjeSpec("f", min = 0.0, max = antes.frecuencias.last()), EjeSpec("amplitud", min = 0.0, max = 1.1 * maxA),
        )
    }

    /** |X_k| frente a k (la DFT completa). */
    fun moduloDft(re: DoubleArray, im: DoubleArray): PlotScene? {
        if (re.isEmpty()) return null
        val k = DoubleArray(re.size) { it.toDouble() }
        val m = DoubleArray(re.size) { hypot(re[it], im[it]) }
        val (rx, ry) = reducir(k, m)
        val maxM = m.max().let { if (it > 0) it else 1.0 }
        val prim = listOfNotNull(Polilinea(rx, ry, COLOR_SENAL, 2f), if (re.size <= 64) Puntos(rx, ry, COLOR_SENAL, 3f) else null)
        return PlotScene(prim, EjeSpec("k", min = 0.0, max = max(1.0, re.size - 1.0)), EjeSpec("|X|", min = 0.0, max = 1.1 * maxM))
    }
}
