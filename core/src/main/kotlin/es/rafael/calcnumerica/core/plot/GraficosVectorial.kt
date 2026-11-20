package es.rafael.calcnumerica.core.plot

import es.rafael.calcnumerica.core.deriv.CampoVectorial
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Fase 25B: los dibujos del cálculo vectorial. En el plano, el campo como flechas de la misma longitud (su dirección) en una rejilla y encima las
 * curvas; en el espacio, una proyección fija (la cámara de la 12B, ortográfica) de la superficie en malla, la curva y flechas del campo sobre ellas.
 */
object GraficosVectorial {
    const val COLOR_CAMPO = 0xFF90A4AE.toInt()
    const val COLOR_CURVA = 0xFF1F4E8C.toInt()
    const val COLOR_SUPERFICIE = 0xFF7CB342.toInt()
    const val COLOR_FLECHA_3D = 0xFFE65100.toInt()

    /** La curva r(t) en [n] + 1 puntos (los no definidos quedan como NaN: cortan la línea). */
    fun muestrearCurva(r: (Double) -> DoubleArray, a: Double, b: Double, n: Int = 200): List<DoubleArray> = (0..n).map { k ->
        val p = r(a + (b - a) * k / n)
        if (p.all { it.isFinite() }) p else DoubleArray(p.size) { Double.NaN }
    }

    /** La malla de la superficie: [n] + 1 líneas de u constante y [n] + 1 de v constante, de [n]·4 + 1 puntos cada una. */
    fun mallaSuperficie(s: (Double, Double) -> DoubleArray, u0: Double, u1: Double, v0: Double, v1: Double, n: Int = 12): List<List<DoubleArray>> {
        val m = 4 * n
        fun p(u: Double, v: Double) = s(u, v).let { q -> if (q.all { it.isFinite() }) q else DoubleArray(3) { Double.NaN } }
        val lineasU = (0..n).map { i -> val u = u0 + (u1 - u0) * i / n; (0..m).map { j -> p(u, v0 + (v1 - v0) * j / m) } }
        val lineasV = (0..n).map { j -> val v = v0 + (v1 - v0) * j / n; (0..m).map { i -> p(u0 + (u1 - u0) * i / m, v) } }
        return lineasU + lineasV
    }

    /** La ventana que abarca [puntos] con un 20 % de margen (cuadrada en proporción si [cuadrada]); [Vista.VACIA] centrada si no hay ninguno. */
    fun ventana(puntos: List<DoubleArray>): Vista {
        val buenos = puntos.filter { it.size >= 2 && it[0].isFinite() && it[1].isFinite() }
        if (buenos.isEmpty()) return Vista(-2.0, 2.0, -2.0, 2.0)
        var x0 = buenos.minOf { it[0] }; var x1 = buenos.maxOf { it[0] }
        var y0 = buenos.minOf { it[1] }; var y1 = buenos.maxOf { it[1] }
        val ancho = max(max(x1 - x0, y1 - y0), max(1e-300, 1e-6 * max(abs(x0), abs(y0))))
        val cx = (x0 + x1) / 2; val cy = (y0 + y1) / 2
        x0 = cx - 0.6 * ancho; x1 = cx + 0.6 * ancho; y0 = cy - 0.6 * ancho; y1 = cy + 0.6 * ancho
        return Vista(x0, x1, y0, y1)
    }

    /** En el plano: las flechas del [campo] (si hay) en una rejilla [n]×[n] de [w], las [curvas] (listas de puntos) y los [puntos] marcados. */
    fun plano(campo: CampoVectorial?, curvas: List<List<DoubleArray>>, w: Vista, puntos: List<DoubleArray> = emptyList(), n: Int = 15): PlotScene {
        val prim = ArrayList<Primitiva>()
        if (campo != null) prim.add(flechasPlano(campo, w, n))
        for ((i, c) in curvas.withIndex()) {
            prim.add(Polilinea(DoubleArray(c.size) { c[it][0] }, DoubleArray(c.size) { c[it][1] }, if (i == 0) COLOR_CURVA else Graficos2D.color(i + 1), 2.2f))
            c.firstOrNull { it[0].isFinite() }?.let { prim.add(Puntos(doubleArrayOf(it[0]), doubleArrayOf(it[1]), COLOR_CURVA, 4f)) }
        }
        if (puntos.isNotEmpty()) prim.add(Puntos(DoubleArray(puntos.size) { puntos[it][0] }, DoubleArray(puntos.size) { puntos[it][1] }, COLOR_FLECHA_3D, 5f))
        return PlotScene(prim, EjeSpec("x", min = w.xMin, max = w.xMax), EjeSpec("y", min = w.yMin, max = w.yMax))
    }

    private fun flechasPlano(campo: CampoVectorial, w: Vista, n: Int): Polilinea {
        val ax = ArrayList<Double>(); val ay = ArrayList<Double>()
        val anchoX = w.xMax - w.xMin; val anchoY = w.yMax - w.yMin
        val largo = 0.7 / n
        for (i in 0 until n) for (j in 0 until n) {
            val x = w.xMin + anchoX * (i + 0.5) / n
            val y = w.yMin + anchoY * (j + 0.5) / n
            val f = campo.evaluar(doubleArrayOf(x, y))
            if (f.size < 2) continue
            val fx = f[0] / anchoX; val fy = f[1] / anchoY
            val r = hypot(fx, fy)
            if (!r.isFinite() || r == 0.0) continue
            flecha(ax, ay, x, y, fx / r * largo * anchoX, fy / r * largo * anchoY, anchoX, anchoY)
        }
        return Polilinea(ax.toDoubleArray(), ay.toDoubleArray(), COLOR_CAMPO, 1.1f)
    }

    /** Una flecha centrada en (x, y) con el desplazamiento (dx, dy) y la punta a ±25° (en proporción de la ventana). */
    private fun flecha(ax: MutableList<Double>, ay: MutableList<Double>, x: Double, y: Double, dx: Double, dy: Double, sx: Double, sy: Double, centrada: Boolean = true) {
        val cx = if (centrada) x - dx / 2 else x; val cy = if (centrada) y - dy / 2 else y
        val px = cx + dx; val py = cy + dy
        ax.add(cx); ay.add(cy); ax.add(px); ay.add(py); ax.add(Double.NaN); ay.add(Double.NaN)
        val ux = dx / sx; val uy = dy / sy
        val l = hypot(ux, uy)
        if (l == 0.0) return
        for (signo in doubleArrayOf(1.0, -1.0)) {
            val ang = signo * 0.44
            val bx = -(ux * cos(ang) - uy * sin(ang)) * 0.35
            val by = -(ux * sin(ang) + uy * cos(ang)) * 0.35
            ax.add(px + bx * sx); ay.add(py + by * sy); ax.add(px); ay.add(py); ax.add(Double.NaN); ay.add(Double.NaN)
        }
    }

    /**
     * En el espacio, con la [camara] (por omisión, vista oblicua ortográfica): la [malla] de la superficie, la [curva] y flechas del [campo] en
     * algunos puntos de ellas (o en una rejilla de la caja si no hay ninguna). Todo se normaliza con UNA escala común (no se deforma).
     */
    fun espacio(campo: CampoVectorial?, curva: List<DoubleArray>?, malla: List<List<DoubleArray>>?, camara: Camara = Camara(-0.6, 0.45, perspectiva = 0.0)): PlotScene {
        val todos = (curva.orEmpty() + malla.orEmpty().flatten()).filter { p -> p.size == 3 && p.all { it.isFinite() } }
        val lo = DoubleArray(3) { k -> todos.minOfOrNull { it[k] } ?: -1.0 }
        val hi = DoubleArray(3) { k -> todos.maxOfOrNull { it[k] } ?: 1.0 }
        val c = DoubleArray(3) { (lo[it] + hi[it]) / 2 }
        val s = max((0..2).maxOf { (hi[it] - lo[it]) / 2 }, 1e-300)
        val tmp = DoubleArray(3)
        fun pr(p: DoubleArray): Pair<Double, Double> {
            if (!p.all { it.isFinite() }) return Double.NaN to Double.NaN
            camara.proyectar((p[0] - c[0]) / s, (p[1] - c[1]) / s, (p[2] - c[2]) / s, tmp)
            return tmp[0] to tmp[1]
        }
        val prim = ArrayList<Primitiva>()
        // los ejes de la caja: tres aristas desde la esquina mínima
        val esquina = doubleArrayOf(c[0] - s, c[1] - s, c[2] - s)
        for (k in 0..2) {
            val fin = esquina.copyOf(); fin[k] += 2 * s
            val (x0, y0) = pr(esquina); val (x1, y1) = pr(fin)
            prim.add(Polilinea(doubleArrayOf(x0, x1), doubleArrayOf(y0, y1), Graficos2D.COLOR_EJES, 1f))
            prim.add(Texto(x1, y1, "xyz"[k].toString(), Graficos2D.COLOR_EJES, 12f))
        }
        malla?.forEach { linea ->
            val q = linea.map(::pr)
            prim.add(Polilinea(DoubleArray(q.size) { q[it].first }, DoubleArray(q.size) { q[it].second }, COLOR_SUPERFICIE, 0.9f))
        }
        curva?.let { cv ->
            val q = cv.map(::pr)
            prim.add(Polilinea(DoubleArray(q.size) { q[it].first }, DoubleArray(q.size) { q[it].second }, COLOR_CURVA, 2.2f))
        }
        if (campo != null) {
            val bases = when {
                malla != null -> malla.take(malla.size / 2).filterIndexed { i, _ -> i % 2 == 0 }.flatMap { l -> l.filterIndexed { j, _ -> j % 8 == 0 } }
                curva != null -> curva.filterIndexed { i, _ -> i % 12 == 0 }
                else -> (0 until 27).map { k -> doubleArrayOf(c[0] + s * (k % 3 - 1) * 0.8, c[1] + s * (k / 3 % 3 - 1) * 0.8, c[2] + s * (k / 9 - 1) * 0.8) }
            }
            val ax = ArrayList<Double>(); val ay = ArrayList<Double>()
            for (b in bases) {
                if (!b.all { it.isFinite() }) continue
                val f = campo.evaluar(b)
                if (f.size != 3 || !f.all { it.isFinite() }) continue
                val nf = sqrt(f[0] * f[0] + f[1] * f[1] + f[2] * f[2])
                if (nf == 0.0) continue
                val punta = DoubleArray(3) { b[it] + 0.25 * s * f[it] / nf }
                val (x0, y0) = pr(b); val (x1, y1) = pr(punta)
                flecha(ax, ay, x0, y0, x1 - x0, y1 - y0, 1.0, 1.0, centrada = false)
            }
            if (ax.isNotEmpty()) prim.add(Polilinea(ax.toDoubleArray(), ay.toDoubleArray(), COLOR_FLECHA_3D, 1.2f))
        }
        val r = 1.9 * camara.zoom
        return PlotScene(prim, EjeSpec("", min = -r, max = r), EjeSpec("", min = -r, max = r))
    }
}
