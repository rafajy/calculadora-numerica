package es.rafael.calcnumerica.core.mesh

import java.lang.System
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.Salida
import es.rafael.calcnumerica.core.common.Valor
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.min
import kotlin.math.sqrt

/** Un polígono por sus vértices (en cualquier sentido; el mallador lo orienta). */
class Poligono(xs: DoubleArray, ys: DoubleArray) {
    val xs: DoubleArray = xs.copyOf()
    val ys: DoubleArray = ys.copyOf()
    val n: Int get() = xs.size

    /** Área con signo (positiva en sentido antihorario). */
    fun areaConSigno(): Double {
        var s = 0.0
        for (i in 0 until n) { val j = (i + 1) % n; s += xs[i] * ys[j] - xs[j] * ys[i] }
        return 0.5 * s
    }

    /** Si (x, y) está dentro (rayo horizontal; un punto exactamente en el borde puede caer de cualquier lado). */
    fun contiene(x: Double, y: Double): Boolean {
        var dentro = false
        var j = n - 1
        for (i in 0 until n) {
            if ((ys[i] > y) != (ys[j] > y) && x < (xs[j] - xs[i]) * (y - ys[i]) / (ys[j] - ys[i]) + xs[i]) dentro = !dentro
            j = i
        }
        return dentro
    }
}

/** De qué contorno es una arista de frontera: [contorno] 0 es el exterior y 1, 2… los agujeros; [lado] es el lado i (del vértice i al i + 1). */
data class Frontera(val contorno: Int, val lado: Int)

/** Una arista de la frontera de la malla, entre los nodos [a] y [b], con su [frontera]. */
class AristaFrontera(val a: Int, val b: Int, val frontera: Frontera)

/**
 * Una malla de triángulos: los nodos ([x], [y]), los triángulos (tres índices por triángulo, en sentido antihorario) y las aristas de la frontera
 * etiquetadas. Es inmutable.
 */
class Malla internal constructor(x: DoubleArray, y: DoubleArray, triangulos: IntArray, val fronteras: List<AristaFrontera>, val avisoCalidad: String? = null) : ConSalidas {
    private val xs = x.copyOf()
    private val ys = y.copyOf()
    private val tri = triangulos.copyOf()
    val x: DoubleArray get() = xs
    val y: DoubleArray get() = ys
    val numNodos: Int get() = xs.size
    val numTriangulos: Int get() = tri.size / 3

    /** Una copia de los índices de los triángulos (tres por triángulo). */
    fun triangulos(): IntArray = tri.copyOf()

    fun vertices(t: Int): Triple<Int, Int, Int> = Triple(tri[3 * t], tri[3 * t + 1], tri[3 * t + 2])
    fun nodo(t: Int, k: Int): Int = tri[3 * t + k]

    fun area(t: Int): Double {
        val a = tri[3 * t]; val b = tri[3 * t + 1]; val c = tri[3 * t + 2]
        return 0.5 * ((xs[b] - xs[a]) * (ys[c] - ys[a]) - (xs[c] - xs[a]) * (ys[b] - ys[a]))
    }

    fun areaTotal(): Double = (0 until numTriangulos).sumOf { area(it) }

    fun centroide(t: Int): Pair<Double, Double> = Pair((xs[tri[3 * t]] + xs[tri[3 * t + 1]] + xs[tri[3 * t + 2]]) / 3, (ys[tri[3 * t]] + ys[tri[3 * t + 1]] + ys[tri[3 * t + 2]]) / 3)

    /** El menor ángulo (en grados) del triángulo [t]. */
    fun anguloMinimo(t: Int): Double = Geometria.anguloMinimo(xs[tri[3 * t]], ys[tri[3 * t]], xs[tri[3 * t + 1]], ys[tri[3 * t + 1]], xs[tri[3 * t + 2]], ys[tri[3 * t + 2]])

    /** El menor ángulo de toda la malla (grados). */
    fun anguloMinimo(): Double = (0 until numTriangulos).minOfOrNull { anguloMinimo(it) } ?: 0.0

    /** El número de aristas distintas. */
    val numAristas: Int by lazy { aristas().size }

    /** Las aristas distintas como claves (menor·N + mayor). */
    internal fun aristas(): Set<Long> {
        val s = HashSet<Long>(3 * numTriangulos)
        for (t in 0 until numTriangulos) for (k in 0 until 3) s.add(clave(tri[3 * t + k], tri[3 * t + (k + 1) % 3]))
        return s
    }

    internal fun clave(a: Int, b: Int): Long = minOf(a, b).toLong() * numNodos + maxOf(a, b)

    /** Cuántos triángulos tienen su ángulo mínimo en [0°, 10°), [10°, 20°), … [50°, 60°]. */
    fun histogramaCalidad(): IntArray {
        val h = IntArray(6)
        for (t in 0 until numTriangulos) h[min(5, (anguloMinimo(t) / 10).toInt())]++
        return h
    }

    /** La longitud de la arista más larga (el «tamaño de malla» h). */
    fun tamano(): Double {
        var m = 0.0
        for (t in 0 until numTriangulos) for (k in 0 until 3) {
            val a = tri[3 * t + k]; val b = tri[3 * t + (k + 1) % 3]
            m = maxOf(m, sqrt((xs[a] - xs[b]) * (xs[a] - xs[b]) + (ys[a] - ys[b]) * (ys[a] - ys[b])))
        }
        return m
    }

    /**
     * El **refinamiento uniforme**: cada triángulo se parte en cuatro por los puntos medios de sus lados (los cuatro hijos son semejantes al padre,
     * así que la calidad no cambia). Las aristas de frontera se parten en dos con la misma etiqueta. Es lo que se usa en los estudios de orden.
     */
    fun refinarUniforme(): Malla {
        val medio = HashMap<Long, Int>(3 * numTriangulos)
        val nx = ArrayList<Double>(numNodos + numAristas)
        val ny = ArrayList<Double>(numNodos + numAristas)
        for (i in 0 until numNodos) { nx.add(xs[i]); ny.add(ys[i]) }
        fun m(a: Int, b: Int): Int = medio.getOrPut(clave(a, b)) {
            nx.add(0.5 * (xs[a] + xs[b])); ny.add(0.5 * (ys[a] + ys[b])); nx.size - 1
        }
        val nt = IntArray(12 * numTriangulos)
        for (t in 0 until numTriangulos) {
            val a = tri[3 * t]; val b = tri[3 * t + 1]; val c = tri[3 * t + 2]
            val ab = m(a, b); val bc = m(b, c); val ca = m(c, a)
            val hijos = intArrayOf(a, ab, ca, ab, b, bc, ca, bc, c, ab, bc, ca)
            System.arraycopy(hijos, 0, nt, 12 * t, 12)
        }
        val fr = ArrayList<AristaFrontera>(2 * fronteras.size)
        for (f in fronteras) { val mm = medio.getValue(clave(f.a, f.b)); fr.add(AristaFrontera(f.a, mm, f.frontera)); fr.add(AristaFrontera(mm, f.b, f.frontera)) }
        return Malla(nx.toDoubleArray(), ny.toDoubleArray(), nt, fr, avisoCalidad)
    }

    override fun salidas(): List<Salida> = listOf(
        Salida("área", Valor.Escalar(areaTotal())),
        Salida("nodos", Valor.Tabla(listOf("x", "y"), (0 until numNodos).map { doubleArrayOf(xs[it], ys[it]) })),
        Salida("triángulos", Valor.Tabla(listOf("i", "j", "k"), (0 until numTriangulos).map { t -> DoubleArray(3) { tri[3 * t + it] + 1.0 } })),
    )
}

/** Utilidades geométricas comunes. */
internal object Geometria {
    /** El menor ángulo (grados) de un triángulo por la ley del coseno. */
    fun anguloMinimo(ax: Double, ay: Double, bx: Double, by: Double, cx: Double, cy: Double): Double {
        val a2 = (bx - cx) * (bx - cx) + (by - cy) * (by - cy)
        val b2 = (ax - cx) * (ax - cx) + (ay - cy) * (ay - cy)
        val c2 = (ax - bx) * (ax - bx) + (ay - by) * (ay - by)
        // el menor ángulo está frente al lado menor
        val (op, l1, l2) = when {
            a2 <= b2 && a2 <= c2 -> Triple(a2, b2, c2)
            b2 <= c2 -> Triple(b2, a2, c2)
            else -> Triple(c2, a2, b2)
        }
        val cos = ((l1 + l2 - op) / (2 * sqrt(l1 * l2))).coerceIn(-1.0, 1.0)
        return acos(cos) * 180 / PI
    }

    /** Si los segmentos (p1, p2) y (p3, p4) se cortan o se tocan (incluido un extremo sobre el otro). */
    fun seCortan(x1: Double, y1: Double, x2: Double, y2: Double, x3: Double, y3: Double, x4: Double, y4: Double): Boolean {
        val d1 = Predicados.orientacion(x3, y3, x4, y4, x1, y1)
        val d2 = Predicados.orientacion(x3, y3, x4, y4, x2, y2)
        val d3 = Predicados.orientacion(x1, y1, x2, y2, x3, y3)
        val d4 = Predicados.orientacion(x1, y1, x2, y2, x4, y4)
        if (((d1 > 0 && d2 < 0) || (d1 < 0 && d2 > 0)) && ((d3 > 0 && d4 < 0) || (d3 < 0 && d4 > 0))) return true
        fun sobre(px: Double, py: Double, qx: Double, qy: Double, rx: Double, ry: Double) =
            minOf(px, qx) <= rx && rx <= maxOf(px, qx) && minOf(py, qy) <= ry && ry <= maxOf(py, qy)
        return (d1 == 0.0 && sobre(x3, y3, x4, y4, x1, y1)) || (d2 == 0.0 && sobre(x3, y3, x4, y4, x2, y2)) ||
            (d3 == 0.0 && sobre(x1, y1, x2, y2, x3, y3)) || (d4 == 0.0 && sobre(x1, y1, x2, y2, x4, y4))
    }
}
