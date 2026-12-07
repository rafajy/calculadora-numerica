package es.rafael.calcnumerica.core.plot

import java.lang.Math
import es.rafael.calcnumerica.core.roots.FuncionEscalar
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Un sólido de revolución para dibujar (fase 21G): una o dos superficies (exterior e interior, en las arandelas) dadas como mallas de
 * (nu + 1)·(nt + 1) puntos (x, y, z), con z hacia arriba. Se encaja en el cubo [−1, 1]³ con la MISMA escala en los tres ejes (no se deforma) y
 * se dibuja con la cámara y el orden del pintor de la 12B. Una celda con un punto no finito no se dibuja.
 */
class SolidoRevolucion internal constructor(private val mallas: List<Array<DoubleArray>>, val nu: Int, val nt: Int) {
    private val min = DoubleArray(3) { Double.POSITIVE_INFINITY }
    private val max = DoubleArray(3) { Double.NEGATIVE_INFINITY }
    private val centro: DoubleArray
    private val escala: Double

    init {
        for (m in mallas) for (p in m) for (k in 0..2) if (p[k].isFinite()) { min[k] = minOf(min[k], p[k]); max[k] = maxOf(max[k], p[k]) }
        centro = DoubleArray(3) { if (min[it] <= max[it]) (min[it] + max[it]) / 2 else 0.0 }
        val lado = (0..2).maxOf { if (min[it] <= max[it]) max[it] - min[it] else 0.0 }
        escala = if (lado > 0) 2 / lado else 1.0
    }

    private fun indice(i: Int, j: Int) = i * (nt + 1) + j

    fun fotograma(cam: Camara): Fotograma3D {
        val celdasPorMalla = nu * nt
        val total = mallas.size * celdasPorMalla
        val pxs = mallas.map { m -> FloatArray(m.size) }
        val pys = mallas.map { m -> FloatArray(m.size) }
        val pds = mallas.map { m -> DoubleArray(m.size) }
        val norm = mallas.map { m -> Array(m.size) { DoubleArray(3) } }
        val tmp = DoubleArray(3)
        for ((s, m) in mallas.withIndex()) for ((k, p) in m.withIndex()) {
            if (!(p[0].isFinite() && p[1].isFinite() && p[2].isFinite())) { pds[s][k] = Double.NaN; continue }
            for (c in 0..2) norm[s][k][c] = (p[c] - centro[c]) * escala
            cam.proyectar(norm[s][k][0], norm[s][k][1], norm[s][k][2], tmp)
            pxs[s][k] = tmp[0].toFloat(); pys[s][k] = tmp[1].toFloat(); pds[s][k] = tmp[2]
        }
        val celdas = ArrayList<Int>(total)
        val prof = ArrayList<Double>(total)
        for (s in mallas.indices) for (i in 0 until nu) for (j in 0 until nt) {
            val a = pds[s][indice(i, j)]; val b = pds[s][indice(i + 1, j)]; val c = pds[s][indice(i, j + 1)]; val d = pds[s][indice(i + 1, j + 1)]
            if (a.isNaN() || b.isNaN() || c.isNaN() || d.isNaN()) continue
            celdas.add(s * celdasPorMalla + i * nt + j)
            prof.add((a + b + c + d) / 4)
        }
        val orden = OrdenPintor.orden(DoubleArray(prof.size) { prof[it] })
        val ordenCeldas = IntArray(orden.size) { celdas[orden[it]] }
        val vertices = FloatArray(ordenCeldas.size * 12)
        val colores = IntArray(ordenCeldas.size * 6)
        val normal = DoubleArray(3)
        for ((q, celda) in ordenCeldas.withIndex()) {
            val s = celda / celdasPorMalla
            val i = (celda % celdasPorMalla) / nt
            val j = celda % nt
            val k00 = indice(i, j); val k10 = indice(i + 1, j); val k01 = indice(i, j + 1); val k11 = indice(i + 1, j + 1)
            val p00 = norm[s][k00]; val p10 = norm[s][k10]; val p01 = norm[s][k01]; val p11 = norm[s][k11]
            val d1 = DoubleArray(3) { p11[it] - p00[it] }
            val d2 = DoubleArray(3) { p10[it] - p01[it] }
            cam.rotar(d1[1] * d2[2] - d1[2] * d2[1], d1[2] * d2[0] - d1[0] * d2[2], d1[0] * d2[1] - d1[1] * d2[0], normal)
            val nn = sqrt(normal[0] * normal[0] + normal[1] * normal[1] + normal[2] * normal[2])
            val luz = if (nn > 0) abs(normal[0] * Camara.LUZ[0] + normal[1] * Camara.LUZ[1] + normal[2] * Camara.LUZ[2]) / nn else 1.0
            // color a lo largo del eje (la interior, más clara)
            val color = OrdenPintor.color((i + 0.5) / nu * 0.8 + 0.1 + 0.1 * s, 0.35 + 0.65 * luz)
            val v = q * 12
            val px = pxs[s]; val py = pys[s]
            vertices[v] = px[k00]; vertices[v + 1] = py[k00]; vertices[v + 2] = px[k10]; vertices[v + 3] = py[k10]; vertices[v + 4] = px[k11]; vertices[v + 5] = py[k11]
            vertices[v + 6] = px[k00]; vertices[v + 7] = py[k00]; vertices[v + 8] = px[k11]; vertices[v + 9] = py[k11]; vertices[v + 10] = px[k01]; vertices[v + 11] = py[k01]
            for (c in 0 until 6) colores[q * 6 + c] = color
        }
        val rangos = Array(3) { k -> doubleArrayOf((-1 / escala) + centro[k], (1 / escala) + centro[k]) }
        val (ejes, etiquetas) = OrdenPintor.caja(cam, rangos, listOf("x", "y", "z"))
        return Fotograma3D(vertices, colores, ordenCeldas, ejes, etiquetas)
    }

    companion object {
        const val NU = 40
        const val NT = 48

        /** Discos o arandelas: y = f(x) (y g) girando alrededor del eje horizontal y = [c]; z es la altura y el eje queda horizontal. */
        fun discos(f: FuncionEscalar, g: FuncionEscalar?, a: Double, b: Double, c: Double, nu: Int = NU, nt: Int = NT): SolidoRevolucion {
            fun malla(h: FuncionEscalar) = Array((nu + 1) * (nt + 1)) { k ->
                val x = a + (b - a) * (k / (nt + 1)) / nu
                val t = 2 * Math.PI * (k % (nt + 1)) / nt
                val r = h.evaluar(x) - c
                doubleArrayOf(x, r * sin(t), c + r * cos(t))
            }
            return SolidoRevolucion(listOfNotNull(malla(f), g?.let { malla(it) }), nu, nt)
        }

        /** Capas: y = f(x) (y g) girando alrededor del eje vertical x = [c]. */
        fun capas(f: FuncionEscalar, g: FuncionEscalar?, a: Double, b: Double, c: Double, nu: Int = NU, nt: Int = NT): SolidoRevolucion {
            fun malla(h: FuncionEscalar) = Array((nu + 1) * (nt + 1)) { k ->
                val x = a + (b - a) * (k / (nt + 1)) / nu
                val t = 2 * Math.PI * (k % (nt + 1)) / nt
                val r = x - c
                doubleArrayOf(c + r * cos(t), r * sin(t), h.evaluar(x))
            }
            return SolidoRevolucion(listOfNotNull(malla(f), g?.let { malla(it) }), nu, nt)
        }

        @Suppress("unused")
        private fun maxAbs(v: DoubleArray) = v.fold(0.0) { m, x -> max(m, abs(x)) }
    }
}
