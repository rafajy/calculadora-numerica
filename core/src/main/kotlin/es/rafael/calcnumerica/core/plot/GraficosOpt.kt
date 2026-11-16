package es.rafael.calcnumerica.core.plot

import kotlin.math.abs
import kotlin.math.max

/**
 * Escenas de la optimización (SPEC §11): las **curvas de nivel con la trayectoria** de las iteraciones (y las curvas de las restricciones y otras marcas), el **frente de
 * Pareto** y una serie (p, valor) de la sensibilidad. Se calculan en `:core` (en segundo plano) y las dibuja el renderizador común.
 */
object GraficosOpt {
    const val COLOR_CAMINO = 0xFF202020.toInt()
    const val COLOR_INICIO = 0xFF2E7D32.toInt()
    const val COLOR_FINAL = 0xFFC62828.toInt()
    const val COLOR_RESTRICCION = 0xFF6A1B9A.toInt()
    const val COLOR_MARCA = 0xFFEF6C00.toInt()
    const val COLOR_SERIE = 0xFF1F4E8C.toInt()

    /**
     * Las curvas de nivel de f(x, y) en una vista que abarca la [trayectoria] y las [marcas] (con margen), con niveles que pasan por los iterados (cada iterado queda sobre
     * su curva) y unos niveles «redondos» más; las [restricciones] se dibujan como su curva c(x, y) = 0; el camino con su inicio (verde) y su final (rojo).
     */
    fun curvasConTrayectoria(
        f: (Double, Double) -> Double, trayectoria: List<DoubleArray>, restricciones: List<(Double, Double) -> Double> = emptyList(), marcas: List<DoubleArray> = emptyList(),
        celdas: Int = 90, etiquetaX: String = "x₁", etiquetaY: String = "x₂",
    ): PlotScene {
        val todos = trayectoria + marcas
        val vista = vistaQueAbarca(todos)
        val malla = Malla.evaluar(f, vista, celdas, celdas, null)
        val porIterados = trayectoria.map { f(it[0], it[1]) }.filter { it.isFinite() }.distinct().let { v -> if (v.size <= 10) v else List(10) { k -> v[k * (v.size - 1) / 9] } }
        val niveles = (porIterados + Contorno.nivelesDe(malla, 6)).distinct().sorted()
        val prim = ArrayList<Primitiva>()
        val lo = niveles.firstOrNull() ?: 0.0
        val hi = niveles.lastOrNull() ?: 1.0
        for (nivel in niveles) {
            val t = MarchingSquares.curvaNivel(malla, nivel, f)
            if (t.vacio) continue
            val pos = if (hi > lo) (nivel - lo) / (hi - lo) else 0.5
            prim.add(Polilinea(t.xs, t.ys, Contorno.colorNivel(pos), 1f))
        }
        for (c in restricciones) {
            val t = Contorno.implicita(c, vista, celdas, celdas)
            if (!t.vacio) prim.add(Polilinea(t.xs, t.ys, COLOR_RESTRICCION, 2.5f, discontinua = true))
        }
        if (trayectoria.isNotEmpty()) {
            val xs = DoubleArray(trayectoria.size) { trayectoria[it][0] }
            val ys = DoubleArray(trayectoria.size) { trayectoria[it][1] }
            prim.add(Polilinea(xs, ys, COLOR_CAMINO, 2f))
            prim.add(Puntos(xs, ys, COLOR_CAMINO, 2f))
            prim.add(Puntos(doubleArrayOf(xs.first()), doubleArrayOf(ys.first()), COLOR_INICIO, 5f))
            prim.add(Puntos(doubleArrayOf(xs.last()), doubleArrayOf(ys.last()), COLOR_FINAL, 5f))
        }
        if (marcas.isNotEmpty()) prim.add(Puntos(DoubleArray(marcas.size) { marcas[it][0] }, DoubleArray(marcas.size) { marcas[it][1] }, COLOR_MARCA, 5f))
        return PlotScene(prim, EjeSpec(etiquetaX, min = vista.xMin, max = vista.xMax), EjeSpec(etiquetaY, min = vista.yMin, max = vista.yMax))
    }

    /** El frente de Pareto (f₁, f₂): los puntos y la línea que los une, en orden de f₁. */
    fun frentePareto(puntos: List<Pair<Double, Double>>, etiquetaX: String = "f₁", etiquetaY: String = "f₂"): PlotScene {
        val orden = puntos.sortedBy { it.first }
        val xs = DoubleArray(orden.size) { orden[it].first }
        val ys = DoubleArray(orden.size) { orden[it].second }
        return PlotScene(listOf(Polilinea(xs, ys, COLOR_SERIE, 1.5f), Puntos(xs, ys, COLOR_FINAL, 3.5f)), EjeSpec(etiquetaX), EjeSpec(etiquetaY))
    }

    /** Una serie y(p) (la sensibilidad f*(p) o x*(p)). */
    fun serie(ps: DoubleArray, valores: DoubleArray, etiquetaX: String, etiquetaY: String): PlotScene =
        PlotScene(listOf(Polilinea(ps, valores, COLOR_SERIE, 2f), Puntos(ps, valores, COLOR_SERIE, 2.5f)), EjeSpec(etiquetaX), EjeSpec(etiquetaY))

    const val COLOR_REGION = 0x402E7D32
    const val COLOR_RECTA = 0xFF1F4E8C.toInt()

    /**
     * Programación lineal con dos variables: la **región factible** sombreada (una rejilla de 120 × 120 celdas, marcada si su centro cumple todas las restricciones y
     * el signo de las variables no libres), cada restricción como su recta a·x = b, la **curva de nivel óptima** c·x = z (discontinua) y el punto [x]. La vista abarca
     * los vértices factibles (intersecciones de cada par de rectas y ejes que cumplen todo), el punto y el origen. `null` si no hay dos variables.
     */
    fun programacionLineal(p: es.rafael.calcnumerica.core.opt.ProblemaLineal, x: DoubleArray, z: Double): PlotScene? {
        if (p.n != 2 || x.size != 2) return null
        // Rectas a₁x + a₂y = b: las restricciones y los ejes de las variables ≥ 0.
        val rectas = ArrayList<DoubleArray>()
        for (r in p.restricciones) if (r.coeficientes[0] != 0.0 || r.coeficientes[1] != 0.0) rectas.add(doubleArrayOf(r.coeficientes[0], r.coeficientes[1], r.termino))
        if (0 !in p.libres) rectas.add(doubleArrayOf(1.0, 0.0, 0.0))
        if (1 !in p.libres) rectas.add(doubleArrayOf(0.0, 1.0, 0.0))
        fun factible(px: Double, py: Double, tol: Double): Boolean {
            if (0 !in p.libres && px < -tol) return false
            if (1 !in p.libres && py < -tol) return false
            for (r in p.restricciones) {
                val v = r.coeficientes[0] * px + r.coeficientes[1] * py - r.termino
                val e = tol * (abs(r.coeficientes[0]) + abs(r.coeficientes[1]) + abs(r.termino) / max(1.0, max(abs(px), abs(py))))
                val ok = when (r.sentido) {
                    es.rafael.calcnumerica.core.opt.SentidoRestriccion.MENOR_IGUAL -> v <= e
                    es.rafael.calcnumerica.core.opt.SentidoRestriccion.MAYOR_IGUAL -> v >= -e
                    es.rafael.calcnumerica.core.opt.SentidoRestriccion.IGUAL -> abs(v) <= e
                }
                if (!ok) return false
            }
            return true
        }
        val pxs = arrayListOf(x[0]); val pys = arrayListOf(x[1])
        if (0 !in p.libres) pxs.add(0.0)
        if (1 !in p.libres) pys.add(0.0)
        for (i in rectas.indices) for (k in i + 1 until rectas.size) {
            val (a1, b1, c1) = rectas[i].let { Triple(it[0], it[1], it[2]) }
            val (a2, b2, c2) = rectas[k].let { Triple(it[0], it[1], it[2]) }
            val det = a1 * b2 - a2 * b1
            if (abs(det) <= 1e-12 * (abs(a1 * b2) + abs(a2 * b1))) continue
            val vx = (c1 * b2 - c2 * b1) / det
            val vy = (a1 * c2 - a2 * c1) / det
            if (vx.isFinite() && vy.isFinite() && factible(vx, vy, 1e-9)) { pxs.add(vx); pys.add(vy) }
        }
        var xMin = pxs.min(); var xMax = pxs.max(); var yMin = pys.min(); var yMax = pys.max()
        val lado = max(max(xMax - xMin, yMax - yMin), 1e-6 * max(1.0, max(max(abs(xMin), abs(xMax)), max(abs(yMin), abs(yMax)))))
        if (xMax - xMin < 0.2 * lado) { val c = 0.5 * (xMin + xMax); xMin = c - 0.1 * lado; xMax = c + 0.1 * lado }
        if (yMax - yMin < 0.2 * lado) { val c = 0.5 * (yMin + yMax); yMin = c - 0.1 * lado; yMax = c + 0.1 * lado }
        val margen = 0.15 * lado
        val vista = Vista(xMin - margen, xMax + margen, yMin - margen, yMax + margen)
        val prim = ArrayList<Primitiva>()
        val celdas = 120
        val colores = IntArray(celdas * celdas)
        for (f in 0 until celdas) for (c in 0 until celdas) {
            val cx = vista.xMin + (c + 0.5) / celdas * (vista.xMax - vista.xMin)
            val cy = vista.yMin + (f + 0.5) / celdas * (vista.yMax - vista.yMin)
            if (factible(cx, cy, 0.0)) colores[f * celdas + c] = COLOR_REGION
        }
        prim.add(Rejilla(vista.xMin, vista.xMax, vista.yMin, vista.yMax, celdas, celdas, colores))
        for (r in p.restricciones) recortar(r.coeficientes[0], r.coeficientes[1], r.termino, vista)?.let { prim.add(Polilinea(it.first, it.second, COLOR_RECTA, 1.8f)) }
        val c0 = p.objetivo[0]; val c1 = p.objetivo[1]
        if (c0 != 0.0 || c1 != 0.0) recortar(c0, c1, z - p.constante, vista)?.let { prim.add(Polilinea(it.first, it.second, COLOR_MARCA, 2f, discontinua = true)) }
        prim.add(Puntos(doubleArrayOf(x[0]), doubleArrayOf(x[1]), COLOR_FINAL, 5.5f))
        return PlotScene(prim, EjeSpec(p.nombres[0], min = vista.xMin, max = vista.xMax), EjeSpec(p.nombres[1], min = vista.yMin, max = vista.yMax))
    }

    /** El segmento de la recta a·x + b·y = c dentro de la vista (dos puntos), o `null` si no la cruza. */
    private fun recortar(a: Double, b: Double, c: Double, v: Vista): Pair<DoubleArray, DoubleArray>? {
        val puntos = ArrayList<DoubleArray>()
        if (b != 0.0) for (px in doubleArrayOf(v.xMin, v.xMax)) { val py = (c - a * px) / b; if (py >= v.yMin && py <= v.yMax) puntos.add(doubleArrayOf(px, py)) }
        if (a != 0.0) for (py in doubleArrayOf(v.yMin, v.yMax)) { val px = (c - b * py) / a; if (px >= v.xMin && px <= v.xMax) puntos.add(doubleArrayOf(px, py)) }
        if (puntos.size < 2) return null
        var mejor = puntos[0] to puntos[1]
        var dMax = -1.0
        for (i in puntos.indices) for (k in i + 1 until puntos.size) {
            val d = (puntos[i][0] - puntos[k][0]).let { it * it } + (puntos[i][1] - puntos[k][1]).let { it * it }
            if (d > dMax) { dMax = d; mejor = puntos[i] to puntos[k] }
        }
        return doubleArrayOf(mejor.first[0], mejor.second[0]) to doubleArrayOf(mejor.first[1], mejor.second[1])
    }

    /** Un cuadrado (misma escala en los dos ejes) que contiene los puntos con un 40 % de margen. */
    private fun vistaQueAbarca(puntos: List<DoubleArray>): Vista {
        if (puntos.isEmpty()) return Vista(-1.0, 1.0, -1.0, 1.0)
        val xMin = puntos.minOf { it[0] }; val xMax = puntos.maxOf { it[0] }
        val yMin = puntos.minOf { it[1] }; val yMax = puntos.maxOf { it[1] }
        val cx = 0.5 * (xMin + xMax); val cy = 0.5 * (yMin + yMax)
        val lado = max(max(xMax - xMin, yMax - yMin), 1e-3 * max(1.0, max(abs(cx), abs(cy))))
        val medio = 0.7 * lado + 1e-12
        return Vista(cx - medio, cx + medio, cy - medio, cy + medio)
    }
}
