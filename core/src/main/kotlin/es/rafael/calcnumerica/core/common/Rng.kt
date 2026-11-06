package es.rafael.calcnumerica.core.common

/**
 * Generador pseudoaleatorio con SEMILLA, propio de la aplicación: **SplitMix64** (Steele, Lea y Flood, «Fast splittable pseudorandom number
 * generators», OOPSLA 2014). No depende de `java.util.Random` ni de la plataforma, así que la misma semilla da exactamente la misma secuencia en
 * la JVM y en ART (matrices aleatorias reproducibles, prácticas con semilla de la fase 14).
 */
class Rng(semilla: Long) {
    private var estado: Long = semilla

    fun siguienteLong(): Long {
        estado += -0x61c8864680b583ebL // 0x9E3779B97F4A7C15
        var z = estado
        z = (z xor (z ushr 30)) * -0x40a7b892e31b1a47L // 0xBF58476D1CE4E5B9
        z = (z xor (z ushr 27)) * -0x6b2fb644ecceee15L // 0x94D049BB133111EB
        return z xor (z ushr 31)
    }

    /** Un número uniforme en [0, 1) con 53 bits de precisión. */
    fun siguienteDouble(): Double = (siguienteLong() ushr 11) * (1.0 / (1L shl 53))

    /** Un número uniforme en [min, max). */
    fun siguienteDouble(min: Double, max: Double): Double = min + (max - min) * siguienteDouble()

    /** Un entero uniforme en [0, limite). */
    fun siguienteInt(limite: Int): Int {
        require(limite > 0) { "el límite debe ser positivo" }
        return ((siguienteLong() ushr 1) % limite).toInt()
    }
}
