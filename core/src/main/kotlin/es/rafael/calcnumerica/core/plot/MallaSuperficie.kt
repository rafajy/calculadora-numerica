package es.rafael.calcnumerica.core.plot

import es.rafael.calcnumerica.core.common.Aviso
import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Salida
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.deriv.FuncionMultivariable
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Lo que se dibuja de una superficie con una cámara: los triángulos ya proyectados en pantalla normalizada ([vertices]: x, y de 6 vértices por
 * celda, en el ORDEN DEL PINTOR) con su color sombreado ([colores], uno por vértice), el orden de las celdas, y la caja con sus etiquetas.
 */
class Fotograma3D internal constructor(val vertices: FloatArray, val colores: IntArray, val ordenCeldas: IntArray, val ejes: FloatArray, val etiquetas: List<Etiqueta3D>)

/**
 * La superficie z = f(x, y) muestreada en una malla de (n + 1)² nodos sobre [xa, xb] × [ya, yb] (SPEC §8). Un nodo donde f no está definida deja
 * un hueco (las celdas que lo tocan no se dibujan). La z se normaliza a [−1, 1] con el rango [zMin, zMax]; si un polo la estiraría (el rango
 * total es más de 50 veces el del 96 % central), se recorta a ese rango central y se avisa.
 */
class Superficie3D internal constructor(
    val n: Int,
    val xa: Double, val xb: Double, val ya: Double, val yb: Double,
    private val z: DoubleArray,
    val zMin: Double, val zMax: Double,
) : ConSalidas {
    private val zn = DoubleArray(z.size) { k -> if (z[k].isFinite()) normalizar(z[k]) else Double.NaN }

    private fun normalizar(v: Double) = if (zMax > zMin) (2 * (v - zMin) / (zMax - zMin) - 1).coerceIn(-1.0, 1.0) else 0.0
    private fun indice(i: Int, j: Int) = j * (n + 1) + i
    fun x(i: Int) = xa + (xb - xa) * i / n
    fun y(j: Int) = ya + (yb - ya) * j / n
    fun z(i: Int, j: Int) = z[indice(i, j)]

    /** La altura media (sin normalizar) de la celda [celda] = j·n + i. */
    fun alturaMedia(celda: Int): Double {
        val i = celda % n
        val j = celda / n
        return (z(i, j) + z(i + 1, j) + z(i, j + 1) + z(i + 1, j + 1)) / 4
    }

    /**
     * El fotograma con la cámara [cam]: proyecta los nodos una vez, ordena las celdas por su profundidad media ([OrdenPintor]) y sombrea cada una
     * con el mapa de color de su altura por 0,35 + 0,65·|n·L| (n la normal de la celda girada a la vista y L la luz, fija en la vista).
     */
    fun fotograma(cam: Camara): Fotograma3D {
        val m = n + 1
        val px = FloatArray(m * m)
        val py = FloatArray(m * m)
        val pd = DoubleArray(m * m)
        val tmp = DoubleArray(3)
        for (j in 0..n) for (i in 0..n) {
            val k = indice(i, j)
            val zz = zn[k]
            if (zz.isNaN()) { pd[k] = Double.NaN; continue }
            cam.proyectar(2.0 * i / n - 1, 2.0 * j / n - 1, zz, tmp)
            px[k] = tmp[0].toFloat(); py[k] = tmp[1].toFloat(); pd[k] = tmp[2]
        }
        // celdas válidas y su profundidad media
        val celdas = ArrayList<Int>(n * n)
        val prof = ArrayList<Double>(n * n)
        for (j in 0 until n) for (i in 0 until n) {
            val a = pd[indice(i, j)]; val b = pd[indice(i + 1, j)]; val c = pd[indice(i, j + 1)]; val d = pd[indice(i + 1, j + 1)]
            if (a.isNaN() || b.isNaN() || c.isNaN() || d.isNaN()) continue
            celdas.add(j * n + i)
            prof.add((a + b + c + d) / 4)
        }
        val orden = OrdenPintor.orden(DoubleArray(prof.size) { prof[it] })
        val ordenCeldas = IntArray(orden.size) { celdas[orden[it]] }
        val vertices = FloatArray(ordenCeldas.size * 12)
        val colores = IntArray(ordenCeldas.size * 6)
        val h = 2.0 / n
        val normal = DoubleArray(3)
        for ((q, celda) in ordenCeldas.withIndex()) {
            val i = celda % n
            val j = celda / n
            val k00 = indice(i, j); val k10 = indice(i + 1, j); val k01 = indice(i, j + 1); val k11 = indice(i + 1, j + 1)
            // normal: (P11 − P00) × (P10 − P01) en el cubo normalizado
            val d1x = h; val d1y = h; val d1z = zn[k11] - zn[k00]
            val d2x = h; val d2y = -h; val d2z = zn[k10] - zn[k01]
            cam.rotar(d1y * d2z - d1z * d2y, d1z * d2x - d1x * d2z, d1x * d2y - d1y * d2x, normal)
            val nn = sqrt(normal[0] * normal[0] + normal[1] * normal[1] + normal[2] * normal[2])
            val luz = if (nn > 0) abs(normal[0] * Camara.LUZ[0] + normal[1] * Camara.LUZ[1] + normal[2] * Camara.LUZ[2]) / nn else 1.0
            val altura = (zn[k00] + zn[k10] + zn[k01] + zn[k11]) / 8 + 0.5
            val color = OrdenPintor.color(altura, 0.35 + 0.65 * luz)
            val v = q * 12
            // triángulos (P00, P10, P11) y (P00, P11, P01)
            vertices[v] = px[k00]; vertices[v + 1] = py[k00]; vertices[v + 2] = px[k10]; vertices[v + 3] = py[k10]; vertices[v + 4] = px[k11]; vertices[v + 5] = py[k11]
            vertices[v + 6] = px[k00]; vertices[v + 7] = py[k00]; vertices[v + 8] = px[k11]; vertices[v + 9] = py[k11]; vertices[v + 10] = px[k01]; vertices[v + 11] = py[k01]
            for (c in 0 until 6) colores[q * 6 + c] = color
        }
        val (ejes, etiquetas) = OrdenPintor.caja(cam, arrayOf(doubleArrayOf(xa, xb), doubleArrayOf(ya, yb), doubleArrayOf(zMin, zMax)), listOf("x", "y", "z"))
        return Fotograma3D(vertices, colores, ordenCeldas, ejes, etiquetas)
    }

    override fun salidas(): List<Salida> = listOf(
        Salida("malla (x, y, z)", Valor.Tabla(listOf("x", "y", "z"), buildList { for (j in 0..n) for (i in 0..n) if (z(i, j).isFinite()) add(doubleArrayOf(x(i), y(j), z(i, j))) })),
    )

    override fun toString() = "Superficie3D(${n}×$n, z ∈ [$zMin, $zMax])"
}

/** El muestreo de z = f(x, y) en la malla (cancelable fila a fila). */
object MallaSuperficie {
    const val MAX_N = 200

    fun muestrear(
        f: FuncionMultivariable, xa: Double, xb: Double, ya: Double, yb: Double, n: Int,
        ctx: ContextoCalculo = ContextoLimitado(Limites.Predeterminados),
    ): Resultado<Superficie3D> {
        if (!(xa.isFinite() && xb.isFinite() && ya.isFinite() && yb.isFinite()) || !(xb > xa) || !(yb > ya)) {
            return Resultado.fallo(ErrorNumerico.ParametroInvalido("intervalo", "hacen falta x mín < x máx e y mín < y máx, finitos"))
        }
        if (n !in 2..MAX_N) return Resultado.fallo(ErrorNumerico.ParametroInvalido("malla", "n debe estar entre 2 y $MAX_N"))
        val m = n + 1
        ctx.reservarCeldas(4L * m * m)
        val z = DoubleArray(m * m)
        val p = DoubleArray(2)
        for (j in 0..n) {
            ctx.punto()
            p[1] = ya + (yb - ya) * j / n
            for (i in 0..n) {
                p[0] = xa + (xb - xa) * i / n
                z[j * m + i] = f.evaluar(p)
            }
            ctx.contarEvaluaciones(m)
        }
        val finitos = z.filter { it.isFinite() }.sorted()
        if (finitos.isEmpty()) return Resultado.fallo(ErrorNumerico.FuncionNoDefinida(null, "f no está definida en ningún nodo de la malla"))
        val avisos = ArrayList<Aviso>()
        val huecos = z.size - finitos.size
        if (huecos > 0) avisos.add(Aviso(CodigoAviso.GENERAL, "f no está definida en $huecos de ${z.size} nodos: la superficie tiene huecos"))
        var zMin = finitos.first()
        var zMax = finitos.last()
        val p2 = finitos[(0.02 * (finitos.size - 1)).toInt()]
        val p98 = finitos[(0.98 * (finitos.size - 1)).toInt()]
        if (p98 > p2 && zMax - zMin > 50 * (p98 - p2)) {
            val margen = 0.25 * (p98 - p2)
            zMin = max(zMin, p2 - margen)
            zMax = minOf(zMax, p98 + margen)
            avisos.add(Aviso(CodigoAviso.GENERAL, "la superficie tiene picos (¿un polo?): se dibuja z en el 96 % central de sus valores y lo demás queda recortado"))
        }
        return Resultado.exito(Superficie3D(n, xa, xb, ya, yb, z, zMin, zMax), CriterioParada.PasosFijos(z.size.toLong()), MetodoId.GRAF3D_SUPERFICIE, evaluaciones = z.size.toLong(), avisos = avisos)
    }
}
