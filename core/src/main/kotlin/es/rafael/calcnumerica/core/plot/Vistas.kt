package es.rafael.calcnumerica.core.plot

import java.lang.Math
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Operaciones sobre la [Vista] (el rectángulo de datos visible) que usan los gestos: zoom alrededor de un punto, desplazamiento, proporción 1:1 y
 * ajuste automático. Trabajan con FRACCIONES de la zona de dibujo (0 a 1 desde la izquierda y desde ABAJO) para no depender de los píxeles ni del
 * renderizador, y devuelven la vista sin cambios si el resultado no es representable.
 */
object Vistas {
    /** Anchura máxima de una vista y mínima relativa a su posición: más allá, los números de los ejes dejan de distinguirse. */
    private const val ANCHO_MAXIMO = 1e15
    private const val PRECISION_MINIMA = 1e-12

    fun esValida(v: Vista): Boolean =
        v.xMin.isFinite() && v.xMax.isFinite() && v.yMin.isFinite() && v.yMax.isFinite() && v.xMax > v.xMin && v.yMax > v.yMin

    private fun representable(min: Double, max: Double): Boolean {
        val ancho = max - min
        if (!ancho.isFinite() || ancho <= 0.0 || ancho > ANCHO_MAXIMO) return false
        return ancho >= PRECISION_MINIMA * max(abs(min), abs(max))
    }

    /**
     * Zoom de [factor] (> 1 acerca, < 1 aleja) manteniendo fijo el punto de la fracción ([fx], [fy]): ese punto sigue bajo el dedo. Con
     * [factorY] distinto se escala cada eje por separado (por omisión, igual).
     */
    fun zoom(v: Vista, fx: Double, fy: Double, factor: Double, factorY: Double = factor): Vista {
        if (!esValida(v) || !(factor > 0.0) || !(factorY > 0.0) || !factor.isFinite() || !factorY.isFinite()) return v
        val w = v.xMax - v.xMin
        val h = v.yMax - v.yMin
        val w2 = w / factor
        val h2 = h / factorY
        val x0 = v.xMin + fx * (w - w2)
        val y0 = v.yMin + fy * (h - h2)
        val nueva = Vista(x0, x0 + w2, y0, y0 + h2)
        return if (representable(nueva.xMin, nueva.xMax) && representable(nueva.yMin, nueva.yMax)) nueva else v
    }

    /** Desplaza la vista [dx] veces su anchura y [dy] veces su altura (positivo: hacia la derecha y hacia arriba en los datos). */
    fun desplazar(v: Vista, dx: Double, dy: Double): Vista {
        if (!esValida(v) || !dx.isFinite() || !dy.isFinite()) return v
        val w = v.xMax - v.xMin
        val h = v.yMax - v.yMin
        val nueva = Vista(v.xMin + dx * w, v.xMax + dx * w, v.yMin + dy * h, v.yMax + dy * h)
        return if (representable(nueva.xMin, nueva.xMax) && representable(nueva.yMin, nueva.yMax)) nueva else v
    }

    /**
     * Iguala la escala de los dos ejes (1 unidad de x mide lo mismo que 1 de y en pantalla) para una zona de dibujo de [proporcion] = ancho/alto
     * en píxeles: conserva el centro y amplía el eje que haga falta, nunca recorta.
     */
    fun igualar(v: Vista, proporcion: Double): Vista {
        if (!esValida(v) || !(proporcion > 0.0) || !proporcion.isFinite()) return v
        val cx = 0.5 * (v.xMin + v.xMax)
        val cy = 0.5 * (v.yMin + v.yMax)
        var w = v.xMax - v.xMin
        var h = v.yMax - v.yMin
        if (w / h < proporcion) w = h * proporcion else h = w / proporcion
        val nueva = Vista(cx - 0.5 * w, cx + 0.5 * w, cy - 0.5 * h, cy + 0.5 * h)
        return if (representable(nueva.xMin, nueva.xMax) && representable(nueva.yMin, nueva.yMax)) nueva else v
    }

    /**
     * La vista que contiene los puntos finitos de ([xs], [ys]) con un [margen] relativo; `null` si no hay ninguno. Con [robusto], si unos pocos
     * puntos lejanos (un polo de `r = tan t`) multiplican por más de 6 el tamaño del 96 % central, la vista abarca solo ese 96 % central.
     */
    fun ajustarPuntos(xs: DoubleArray, ys: DoubleArray, margen: Double = 0.08, robusto: Boolean = false): Vista? {
        val px = ArrayList<Double>()
        val py = ArrayList<Double>()
        for (i in xs.indices) {
            if (!xs[i].isFinite() || !ys[i].isFinite()) continue
            px.add(xs[i]); py.add(ys[i])
        }
        if (px.isEmpty()) return null
        fun limites(v: List<Double>): Pair<Double, Double> {
            val o = v.sorted()
            var a = o.first()
            var b = o.last()
            if (robusto && o.size >= 8) {
                val q02 = o[(0.02 * (o.size - 1)).toInt()]
                val q98 = o[(0.98 * (o.size - 1)).toInt()]
                if (q98 > q02 && b - a > 6.0 * (q98 - q02)) { a = q02; b = q98 }
            }
            return a to b
        }
        val (x0, x1) = limites(px)
        val (y0, y1) = limites(py)
        return ensanchar(x0, x1, y0, y1, margen)
    }

    private fun ensanchar(x0: Double, x1: Double, y0: Double, y1: Double, margen: Double): Vista {
        fun rango(a: Double, b: Double): Pair<Double, Double> {
            val ancho = if (b > a) b - a else max(abs(a) * 0.5, 1.0)
            val m = ancho * margen
            return if (b > a) (a - m) to (b + m) else (a - ancho / 2) to (b + ancho / 2)
        }
        val (xa, xb) = rango(x0, x1)
        val (ya, yb) = rango(y0, y1)
        return Vista(xa, xb, ya, yb)
    }

    /**
     * La ventana vertical para dibujar varias funciones de x en [xMin, xMax]: muestrea cada una, usa la ventana robusta de
     * [GraficosRaiz] si hay polos que aplastarían el dibujo y, si no, el rango completo, con margen. Sin ningún valor finito, [-10, 10].
     */
    fun ajustarCartesianas(funciones: List<(Double) -> Double>, xMin: Double, xMax: Double, muestras: Int = 800): Vista {
        var lo = Double.POSITIVE_INFINITY
        var hi = Double.NEGATIVE_INFINITY
        for (f in funciones) {
            val ys = DoubleArray(muestras) { val y = f(xMin + (xMax - xMin) * it / (muestras - 1)); if (y.isFinite()) y else Double.NaN }
            val finitos = ys.filter { it.isFinite() }.sorted()
            if (finitos.isEmpty()) continue
            var a = finitos.first()
            var b = finitos.last()
            if (finitos.size >= 8) {
                // con polos (tan x, 1/x) el rango completo aplasta el dibujo: se usa el 96 % central
                val q02 = finitos[(0.02 * (finitos.size - 1)).toInt()]
                val q98 = finitos[(0.98 * (finitos.size - 1)).toInt()]
                if (q98 > q02 && b - a > 6.0 * (q98 - q02)) {
                    val margen = 0.25 * (q98 - q02)
                    a = q02 - margen
                    b = q98 + margen
                }
            }
            lo = min(lo, a)
            hi = max(hi, b)
        }
        if (!lo.isFinite() || !hi.isFinite()) return Vista(xMin, xMax, -10.0, 10.0)
        val (ya, yb) = if (hi > lo) {
            val m = (hi - lo) * 0.08
            (lo - m) to (hi + m)
        } else {
            val a = max(abs(lo) * 0.5, 1.0)
            (lo - a) to (hi + a)
        }
        return Vista(xMin, xMax, ya, yb)
    }
}

/** El punto de una curva más cercano a un toque. [distancia] va en las mismas unidades que `radioMax` de [Toque.masCercano] (píxeles). */
class PuntoCercano(val curva: Int, val x: Double, val y: Double, val distancia: Double)

/** Búsqueda del punto de las curvas más cercano al dedo («coordenadas al tocar»). */
object Toque {
    /**
     * El punto, sobre alguna de las [curvas] (proyectando sobre cada segmento), más cercano a (x, y), midiendo en píxeles: [unidadX] y [unidadY]
     * son las unidades de datos por píxel de cada eje. `null` si ninguno está a menos de [radioMax] píxeles.
     */
    fun masCercano(curvas: List<Polilinea>, x: Double, y: Double, unidadX: Double, unidadY: Double, radioMax: Double): PuntoCercano? {
        if (!(unidadX > 0.0) || !(unidadY > 0.0)) return null
        var mejor: PuntoCercano? = null
        for ((k, p) in curvas.withIndex()) {
            for (i in 0 until p.xs.size - 1) {
                val ax = p.xs[i]; val ay = p.ys[i]; val bx = p.xs[i + 1]; val by = p.ys[i + 1]
                if (!ax.isFinite() || !ay.isFinite() || !bx.isFinite() || !by.isFinite()) continue
                val dx = (bx - ax) / unidadX
                val dy = (by - ay) / unidadY
                val px = (x - ax) / unidadX
                val py = (y - ay) / unidadY
                val l2 = dx * dx + dy * dy
                val u = if (l2 == 0.0) 0.0 else ((px * dx + py * dy) / l2).coerceIn(0.0, 1.0)
                val d = Math.hypot(px - u * dx, py - u * dy)
                if (d <= radioMax && (mejor == null || d < mejor.distancia)) mejor = PuntoCercano(k, ax + u * (bx - ax), ay + u * (by - ay), d)
            }
            if (p.xs.size == 1 && p.xs[0].isFinite() && p.ys[0].isFinite()) {
                val d = Math.hypot((x - p.xs[0]) / unidadX, (y - p.ys[0]) / unidadY)
                if (d <= radioMax && (mejor == null || d < mejor.distancia)) mejor = PuntoCercano(k, p.xs[0], p.ys[0], d)
            }
        }
        return mejor
    }
}
