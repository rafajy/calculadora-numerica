package es.rafael.calcnumerica.core.plot

import java.lang.Math
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * La cámara de un gráfico 3D (SPEC §8): gira el cubo normalizado [−1, 1]³ un [azimut] alrededor del eje z y lo inclina una [elevacion] (0: de
 * frente, desde −y; π/2: desde arriba), y lo proyecta (Foley, van Dam, Feiner y Hughes, *Computer Graphics*, cap. 6): pantalla x a la derecha,
 * pantalla y hacia arriba y la profundidad positiva hacia el observador. Con [perspectiva] = 0 es ortográfica; si no, cada punto se escala por
 * 1/(1 − perspectiva·profundidad) (lo cercano, más grande). [zoom] escala la pantalla.
 */
class Camara(val azimut: Double, val elevacion: Double, val zoom: Double = 1.0, val perspectiva: Double = 0.2) {
    private val ca = cos(azimut)
    private val sa = sin(azimut)
    private val ce = cos(elevacion)
    private val se = sin(elevacion)

    init {
        require(zoom > 0 && zoom.isFinite()) { "el zoom debe ser positivo" }
        require(perspectiva in 0.0..0.5) { "la perspectiva debe estar entre 0 y 0,5" }
    }

    /** El vector (x, y, z) en coordenadas de la vista, sin proyectar: (derecha, arriba, hacia el observador). */
    fun rotar(x: Double, y: Double, z: Double, salida: DoubleArray = DoubleArray(3)): DoubleArray {
        val x1 = x * ca - y * sa
        val y1 = x * sa + y * ca
        salida[0] = x1
        salida[1] = z * ce + y1 * se
        salida[2] = -y1 * ce + z * se
        return salida
    }

    /** (pantalla x, pantalla y, profundidad) del punto (x, y, z) del cubo normalizado. */
    fun proyectar(x: Double, y: Double, z: Double, salida: DoubleArray = DoubleArray(3)): DoubleArray {
        rotar(x, y, z, salida)
        val s = zoom / (1 - perspectiva * salida[2])
        salida[0] *= s
        salida[1] *= s
        return salida
    }

    fun conGiro(dAzimut: Double, dElevacion: Double) = Camara(azimut + dAzimut, (elevacion + dElevacion).coerceIn(-Math.PI / 2, Math.PI / 2), zoom, perspectiva)
    fun conZoom(factor: Double) = Camara(azimut, elevacion, (zoom * factor).coerceIn(0.2, 8.0), perspectiva)

    companion object {
        /** La vista inicial: un poco girada y desde algo arriba. */
        val Inicial = Camara(azimut = -0.6, elevacion = 0.45)

        /** La luz, fija en la vista (de arriba a la izquierda y hacia el observador), normalizada. */
        internal val LUZ: DoubleArray = run { val v = doubleArrayOf(-0.4, 0.6, 0.7); val n = sqrt(v.sumOf { it * it }); DoubleArray(3) { v[it] / n } }
    }
}

/** Una etiqueta de un gráfico 3D en coordenadas de pantalla normalizadas: un [texto] («x») o un [valor] (que la app formatea). */
class Etiqueta3D(val x: Float, val y: Float, val texto: String?, val valor: Double?)

/**
 * **Orden del pintor** (Newell, Newell y Sancha, 1972; Foley et al., §15.5): se pintan primero las caras más lejanas, de modo que las cercanas
 * tapan a las de detrás. Se ordenan por la profundidad media (positiva hacia el observador): de menor a mayor. Es exacto para mallas de
 * superficies sin solapes cíclicos, que es el caso de z = f(x, y) con celdas pequeñas.
 */
object OrdenPintor {
    fun orden(profundidades: DoubleArray): IntArray {
        val n = profundidades.size
        // ordenar índices por la clave sin cajas: (profundidad, índice) empaquetados en un Long cuando la profundidad es finita
        val claves = LongArray(n) { i -> (ordenable(profundidades[i]) and ALTOS) or i.toLong() }
        claves.sort()
        return IntArray(n) { (claves[it] and 0xFFFFFFFFL).toInt() }
    }

    private const val ALTOS = -0x100000000L // 0xFFFFFFFF00000000

    /**
     * Un Long que, comparado con signo, ordena igual que el double: los negativos invierten sus 63 bits bajos. Los 32 bits altos (signo,
     * exponente y 20 de mantisa: 1e-6 relativo) bastan para pintar; el índice, en los 32 bajos, desempata.
     */
    private fun ordenable(v: Double): Long {
        val b = java.lang.Double.doubleToLongBits(v)
        return if (b < 0) b xor Long.MAX_VALUE else b
    }

    /** La caja [−1, 1]³: 12 aristas proyectadas (x₀, y₀, x₁, y₁) y sus etiquetas (los nombres de los ejes y los extremos de cada rango). */
    internal fun caja(cam: Camara, rangos: Array<DoubleArray>, nombres: List<String>): Pair<FloatArray, List<Etiqueta3D>> {
        val e = FloatArray(12 * 4)
        var k = 0
        val p = DoubleArray(3)
        val q = DoubleArray(3)
        fun arista(a: DoubleArray, b: DoubleArray) {
            cam.proyectar(a[0], a[1], a[2], p)
            cam.proyectar(b[0], b[1], b[2], q)
            e[k++] = p[0].toFloat(); e[k++] = p[1].toFloat(); e[k++] = q[0].toFloat(); e[k++] = q[1].toFloat()
        }
        for (s1 in doubleArrayOf(-1.0, 1.0)) for (s2 in doubleArrayOf(-1.0, 1.0)) {
            arista(doubleArrayOf(-1.0, s1, s2), doubleArrayOf(1.0, s1, s2))
            arista(doubleArrayOf(s1, -1.0, s2), doubleArrayOf(s1, 1.0, s2))
            arista(doubleArrayOf(s1, s2, -1.0), doubleArrayOf(s1, s2, 1.0))
        }
        val etiquetas = ArrayList<Etiqueta3D>()
        fun etiqueta(x: Double, y: Double, z: Double, texto: String?, valor: Double?) {
            cam.proyectar(x, y, z, p)
            etiquetas.add(Etiqueta3D(p[0].toFloat(), p[1].toFloat(), texto, valor))
        }
        etiqueta(1.25, -1.0, -1.0, nombres[0], null)
        etiqueta(-1.0, 1.25, -1.0, nombres[1], null)
        etiqueta(-1.0, -1.0, 1.25, nombres[2], null)
        etiqueta(-1.0, -1.12, -1.0, null, rangos[0][0]); etiqueta(1.0, -1.12, -1.0, null, rangos[0][1])
        etiqueta(-1.12, -1.0, -1.0, null, rangos[1][0]); etiqueta(-1.12, 1.0, -1.0, null, rangos[1][1])
        etiqueta(-1.12, -1.12, -1.0, null, rangos[2][0]); etiqueta(-1.12, -1.12, 1.0, null, rangos[2][1])
        return e to etiquetas
    }

    /** Mapa de color (5 paradas de viridis) en t ∈ [0, 1] multiplicado por una [intensidad] ∈ [0, 1]. */
    internal fun color(t: Double, intensidad: Double): Int {
        val paradas = intArrayOf(0x440154, 0x3B528B, 0x21918C, 0x5EC962, 0xFDE725)
        val u = t.coerceIn(0.0, 1.0) * (paradas.size - 1)
        val i = u.toInt().coerceAtMost(paradas.size - 2)
        val f = u - i
        val a = paradas[i]
        val b = paradas[i + 1]
        fun canal(desplazamiento: Int): Int {
            val ca = (a shr desplazamiento) and 0xFF
            val cb = (b shr desplazamiento) and 0xFF
            return ((ca + (cb - ca) * f) * intensidad).toInt().coerceIn(0, 255)
        }
        return (0xFF shl 24) or (canal(16) shl 16) or (canal(8) shl 8) or canal(0)
    }
}
