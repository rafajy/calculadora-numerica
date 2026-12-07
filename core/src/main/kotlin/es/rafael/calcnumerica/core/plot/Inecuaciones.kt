package es.rafael.calcnumerica.core.plot

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.common.ContextoCalculo
import kotlin.math.max

/**
 * La región {gᵢ(x, y) ≤ 0 para todo i} en una vista: [rectangulos] (x0, y0, x1, y1 consecutivos) que la cubren, más finos cerca de la frontera, y
 * la [frontera] (los trozos de gᵢ = 0 que cumplen las demás). [hMin] es el lado del rectángulo más pequeño (la resolución en la frontera).
 */
class RegionInecuaciones internal constructor(val rectangulos: DoubleArray, val frontera: List<MarchingSquares.Trazado>, val hMinX: Double, val hMinY: Double) {
    val numRectangulos: Int get() = rectangulos.size / 4
    val vacia: Boolean get() = rectangulos.isEmpty()

    /** Área de lo sombreado. */
    fun area(): Double = (0 until numRectangulos).sumOf { k -> (rectangulos[4 * k + 2] - rectangulos[4 * k]) * (rectangulos[4 * k + 3] - rectangulos[4 * k + 1]) }

    /** Las primitivas: la región como triángulos (dos por rectángulo, vectorial también en el PDF) y la frontera como líneas. */
    fun primitivas(relleno: Int, borde: Int): List<Primitiva> {
        val n = numRectangulos
        val prims = ArrayList<Primitiva>()
        if (n > 0) {
            val xs = DoubleArray(4 * n); val ys = DoubleArray(4 * n); val idx = IntArray(6 * n)
            for (k in 0 until n) {
                val x0 = rectangulos[4 * k]; val y0 = rectangulos[4 * k + 1]; val x1 = rectangulos[4 * k + 2]; val y1 = rectangulos[4 * k + 3]
                xs[4 * k] = x0; ys[4 * k] = y0; xs[4 * k + 1] = x1; ys[4 * k + 1] = y0; xs[4 * k + 2] = x1; ys[4 * k + 2] = y1; xs[4 * k + 3] = x0; ys[4 * k + 3] = y1
                idx[6 * k] = 4 * k; idx[6 * k + 1] = 4 * k + 1; idx[6 * k + 2] = 4 * k + 2; idx[6 * k + 3] = 4 * k; idx[6 * k + 4] = 4 * k + 2; idx[6 * k + 5] = 4 * k + 3
            }
            prims.add(Triangulos(xs, ys, idx, IntArray(2 * n) { relleno }, null))
        }
        for (t in frontera) prims.add(Polilinea(t.xs, t.ys, borde, 1.8f))
        return prims
    }
}

/**
 * **Regiones de inecuaciones** (fase 27H, PH08): árbol cuaternario sobre una rejilla gruesa. Una celda cuyas cuatro esquinas y centro cumplen todas
 * las inecuaciones se sombrea entera; si ninguna esquina cumple alguna de ellas (la misma), se descarta; en otro caso (frontera) se divide en
 * cuatro hasta [profundidad] niveles, y en el último nivel se sombrea si su centro cumple. La frontera se traza con marching squares (5A) sobre
 * cada gᵢ = 0, conservando solo los puntos que cumplen las demás. El error del área es del orden del perímetro por el lado mínimo.
 */
object Inecuaciones {
    fun region(g: List<(Double, Double) -> Double>, vista: Vista, celdasX: Int, celdasY: Int, ctx: ContextoCalculo, profundidad: Int = 4): RegionInecuaciones {
        require(g.isNotEmpty()) { "al menos una inecuación" }
        val nx = celdasX.coerceIn(4, 200); val ny = celdasY.coerceIn(4, 200)
        val hx = (vista.xMax - vista.xMin) / nx; val hy = (vista.yMax - vista.yMin) / ny
        val rect = ArrayList<Double>()
        fun cumple(x: Double, y: Double): Boolean = g.all { f -> val v = f(x, y); v <= 0 }
        // cada inecuación por separado en un punto: true si se cumple
        fun estados(x: Double, y: Double) = BooleanArray(g.size) { i -> g[i](x, y) <= 0 }
        fun celda(x0: Double, y0: Double, x1: Double, y1: Double, nivel: Int) {
            val pts = arrayOf(x0 to y0, x1 to y0, x0 to y1, x1 to y1, (x0 + x1) / 2 to (y0 + y1) / 2)
            val e = pts.map { estados(it.first, it.second) }
            val todas = e.all { s -> s.all { it } }
            if (todas) { rect.add(x0); rect.add(y0); rect.add(x1); rect.add(y1); return }
            // alguna inecuación falla en los cinco puntos: fuera (salvo que una frontera fina pase entre ellos; se acepta el riesgo de la malla)
            if (g.indices.any { i -> e.none { it[i] } }) return
            if (nivel >= profundidad) {
                if (e[4].all { it }) { rect.add(x0); rect.add(y0); rect.add(x1); rect.add(y1) }
                return
            }
            val xm = (x0 + x1) / 2; val ym = (y0 + y1) / 2
            celda(x0, y0, xm, ym, nivel + 1); celda(xm, y0, x1, ym, nivel + 1); celda(x0, ym, xm, y1, nivel + 1); celda(xm, ym, x1, y1, nivel + 1)
        }
        for (j in 0 until ny) {
            ctx.punto()
            for (i in 0 until nx) celda(vista.xMin + i * hx, vista.yMin + j * hy, vista.xMin + (i + 1) * hx, vista.yMin + (j + 1) * hy, 0)
        }
        // la frontera: cada gᵢ = 0 donde las demás se cumplen
        val frontera = ArrayList<MarchingSquares.Trazado>()
        val fx = nx * (1 shl profundidad).coerceAtMost(4); val fy = ny * (1 shl profundidad).coerceAtMost(4)
        for ((i, gi) in g.withIndex()) {
            val t = Contorno.implicita(gi, vista, max(fx, 40).coerceAtMost(400), max(fy, 40).coerceAtMost(400), ctx)
            if (t.vacio) continue
            val tol = 1e-9
            val xs = t.xs.copyOf(); val ys = t.ys.copyOf()
            for (k in xs.indices) if (xs[k].isFinite() && g.indices.any { j -> j != i && g[j](xs[k], ys[k]) > tol * (1 + kotlin.math.abs(g[j](xs[k], ys[k]))) }) { xs[k] = Double.NaN; ys[k] = Double.NaN }
            frontera.add(MarchingSquares.Trazado(xs, ys))
        }
        val div = (1 shl profundidad).toDouble()
        return RegionInecuaciones(rect.toDoubleArray(), frontera, hx / div, hy / div)
    }

    /** Lee «a <= b», «a >= b», «a < b», «a > b», «a ≤ b» o «a ≥ b» como la función a − b ≤ 0 (o b − a); `null` si no hay un único signo. */
    fun normalizar(texto: String): String? {
        val t = texto.replace("≤", "<=").replace("≥", ">=")
        val m = Regex("(<=|>=|<|>)").findAll(t).toList()
        if (m.size != 1) return null
        val op = m[0].value
        val izq = t.substring(0, m[0].range.first).trim(); val der = t.substring(m[0].range.last + 1).trim()
        if (izq.isEmpty() || der.isEmpty()) return null
        return if (op.startsWith("<")) "($izq)-($der)" else "($der)-($izq)"
    }
}
