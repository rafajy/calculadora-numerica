package es.rafael.calcnumerica.core.plot

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.signal.FiltroDigital
import es.rafael.calcnumerica.core.signal.ResultadoEspectrograma
import es.rafael.calcnumerica.core.signal.TransformadaOndiculas
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

/** Fase 25H: diagrama de polos (×) y ceros (○) con la circunferencia unidad, espectrograma como mapa de calor, secuencias y coeficientes de ondícula. */
object GraficosFiltros {
    const val COLOR_POLO = 0xFFC62828.toInt()
    const val COLOR_CERO = 0xFF1F4E8C.toInt()

    fun polosCeros(f: FiltroDigital): PlotScene {
        val prim = ArrayList<Primitiva>()
        prim.add(Polilinea(DoubleArray(181) { cos(2 * PI * it / 180) }, DoubleArray(181) { sin(2 * PI * it / 180) }, Graficos2D.COLOR_EJES, 1f, discontinua = true))
        prim.add(LineaHorizontal(0.0, Graficos2D.COLOR_EJES, 0.8f, false))
        prim.add(LineaVertical(0.0, Graficos2D.COLOR_EJES, 0.8f, false))
        // ceros: circunferencias pequeñas
        val r = 0.04
        val zx = ArrayList<Double>(); val zy = ArrayList<Double>()
        for (k in f.cerosRe.indices) {
            for (j in 0..16) { zx.add(f.cerosRe[k] + r * cos(2 * PI * j / 16)); zy.add(f.cerosIm[k] + r * sin(2 * PI * j / 16)) }
            zx.add(Double.NaN); zy.add(Double.NaN)
        }
        if (zx.isNotEmpty()) prim.add(Polilinea(zx.toDoubleArray(), zy.toDoubleArray(), COLOR_CERO, 1.6f))
        // polos: aspas
        val px = ArrayList<Double>(); val py = ArrayList<Double>()
        for (k in f.polosRe.indices) {
            val x = f.polosRe[k]; val y = f.polosIm[k]
            px.addAll(listOf(x - r, x + r, Double.NaN, x - r, x + r, Double.NaN)); py.addAll(listOf(y - r, y + r, Double.NaN, y + r, y - r, Double.NaN))
        }
        if (px.isNotEmpty()) prim.add(Polilinea(px.toDoubleArray(), py.toDoubleArray(), COLOR_POLO, 1.8f))
        val lim = max(1.3, (f.cerosRe.indices.map { maxOf(kotlin.math.abs(f.cerosRe[it]), kotlin.math.abs(f.cerosIm[it])) } + 0.0).maxOrNull()!! * 1.1).coerceAtMost(4.0)
        return PlotScene(prim, EjeSpec("Re z", min = -lim, max = lim), EjeSpec("Im z", min = -lim, max = lim))
    }

    /** El espectrograma: tiempo en x, frecuencia en y, nivel (−80…0 dB) en color (de azul oscuro a amarillo). */
    fun espectrograma(e: ResultadoEspectrograma): PlotScene {
        val filas = e.frecuencias.size; val cols = e.tiempos.size
        val colores = IntArray(filas * cols) { p ->
            val fila = p / cols; val col = p % cols
            val t = ((e.db[col][fila] + 80) / 80).coerceIn(0.0, 1.0)
            val r = (255 * minOf(1.0, 1.6 * t)).roundToInt(); val g = (255 * t * t).roundToInt(); val b = (255 * (0.35 + 0.65 * (1 - t)) * (1 - t * t)).roundToInt().coerceIn(0, 255)
            (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        }
        val dt = if (cols > 1) e.tiempos[1] - e.tiempos[0] else 1.0
        val df = if (filas > 1) e.frecuencias[1] - e.frecuencias[0] else 1.0
        return PlotScene(
            listOf(Rejilla(e.tiempos.first() - dt / 2, e.tiempos.last() + dt / 2, -df / 2, e.frecuencias.last() + df / 2, filas, cols, colores)),
            EjeSpec("t"), EjeSpec("f"),
        )
    }

    /** Una secuencia frente a su índice (convolución, correlación). */
    fun secuencia(k: IntArray, v: DoubleArray, etiqueta: String): PlotScene =
        PlotScene(listOf(Polilinea(DoubleArray(k.size) { k[it].toDouble() }, v, Graficos2D.color(0), 1.6f), Puntos(DoubleArray(k.size) { k[it].toDouble() }, v, Graficos2D.color(0), 2f)), EjeSpec("k"), EjeSpec(etiqueta))

    /** Los coeficientes de detalle de cada nivel, uno encima de otro (el más fino arriba). */
    fun coeficientes(t: TransformadaOndiculas): PlotScene {
        val prim = ArrayList<Primitiva>()
        val maximo = t.detalles.maxOf { d -> d.maxOfOrNull { kotlin.math.abs(it) } ?: 0.0 }.coerceAtLeast(1e-300)
        for ((nivel, d) in t.detalles.withIndex()) {
            val base = -nivel.toDouble()
            val xs = ArrayList<Double>(); val ys = ArrayList<Double>()
            for (k in d.indices) { val x = (k + 0.5) / d.size; xs.addAll(listOf(x, x, Double.NaN)); ys.addAll(listOf(base, base + 0.45 * d[k] / maximo, Double.NaN)) }
            prim.add(Polilinea(xs.toDoubleArray(), ys.toDoubleArray(), Graficos2D.color(nivel), 1.2f))
            prim.add(LineaHorizontal(base, Graficos2D.COLOR_EJES, 0.6f, false))
        }
        return PlotScene(prim, EjeSpec("posición"), EjeSpec("nivel (0 = fino)"))
    }
}
