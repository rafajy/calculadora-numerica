package es.rafael.calcnumerica.web.java

import kotlin.math.ln
import kotlin.math.sqrt

/**
 * `java.util.Random`: el generador congruencial lineal de 48 bits que fija la especificación de Java (multiplicador 0x5DEECE66D, sumando 11),
 * con sus mismas transformaciones (nextInt con rechazo, nextDouble de 53 bits, nextGaussian polar), así que la misma semilla da la misma
 * secuencia que en Java. Lo comprueba `LangJavaTest`.
 */
class RandomJava(semilla: Long) {
    constructor() : this(semillaNueva())

    private var semilla = (semilla xor MULTIPLICADOR) and MASCARA
    private var hayGaussiana = false
    private var siguienteGaussiana = 0.0

    fun setSeed(s: Long) {
        semilla = (s xor MULTIPLICADOR) and MASCARA
        hayGaussiana = false
    }

    private fun next(bits: Int): Int {
        semilla = (semilla * MULTIPLICADOR + SUMANDO) and MASCARA
        return (semilla ushr (48 - bits)).toInt()
    }

    fun nextInt(): Int = next(32)

    fun nextInt(cota: Int): Int {
        if (cota <= 0) throw IllegalArgumentException("bound must be positive")
        var r = next(31)
        val m = cota - 1
        if (cota and m == 0) return ((cota * r.toLong()) shr 31).toInt()
        var u = r
        while (true) {
            r = u % cota
            if (u - r + m >= 0) break
            u = next(31)
        }
        return r
    }

    fun nextLong(): Long = (next(32).toLong() shl 32) + next(32)
    fun nextBoolean(): Boolean = next(1) != 0

    /** Llena [bytes] con bytes al azar: cuatro por cada nextInt(), del menos significativo al más, como Java. */
    fun nextBytes(bytes: ByteArray) {
        var i = 0
        while (i < bytes.size) {
            var r = nextInt()
            var n = minOf(bytes.size - i, 4)
            while (n-- > 0) {
                bytes[i++] = r.toByte()
                r = r shr 8
            }
        }
    }
    fun nextDouble(): Double = ((next(26).toLong() shl 27) + next(27)) * UNIDAD
    fun nextFloat(): Float = next(24) / (1 shl 24).toFloat()

    fun nextGaussian(): Double {
        if (hayGaussiana) {
            hayGaussiana = false
            return siguienteGaussiana
        }
        var v1: Double
        var v2: Double
        var s: Double
        do {
            v1 = 2 * nextDouble() - 1
            v2 = 2 * nextDouble() - 1
            s = v1 * v1 + v2 * v2
        } while (s >= 1 || s == 0.0)
        val m = sqrt(-2 * ln(s) / s)
        siguienteGaussiana = v2 * m
        hayGaussiana = true
        return v1 * m
    }

    companion object {
        private const val MULTIPLICADOR = 0x5DEECE66DL
        private const val SUMANDO = 0xBL
        private const val MASCARA = (1L shl 48) - 1
        private const val UNIDAD = 1.1102230246251565E-16 // 2^−53
        private var unico = 8682522807148012L
        private fun semillaNueva(): Long {
            unico *= 1181783497276652981L
            return unico xor kotlin.time.TimeSource.Monotonic.markNow().hashCode().toLong()
        }
    }
}
