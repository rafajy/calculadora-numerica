package es.rafael.calcnumerica.core.common

/**
 * Generador pseudoaleatorio con SEMILLA, propio de la aplicación: **SplitMix64** (Steele, Lea y Flood, «Fast splittable pseudorandom number
 * generators», OOPSLA 2014). No depende de `java.util.Random` ni de la plataforma, así que la misma semilla da exactamente la misma secuencia en
 * la JVM y en ART (matrices aleatorias reproducibles, prácticas con semilla de la fase 14).
 *
 * Fase 19F: la normal por el método polar de Marsaglia (Marsaglia y Bray, SIAM Review 6 (1964) 260–264) con `StrictMath.log` (fdlibm, el mismo
 * resultado bit a bit en la JVM y en ART), enteros uniformes SIN sesgo de módulo (rechazo) y la uniforme en el intervalo abierto (0, 1).
 * Los métodos de antes no cambian: las secuencias ya guardadas (prácticas, matrices) siguen siendo las mismas.
 */
class Rng(semilla: Long) {
    private var estado: Long = semilla
    private var normalGuardada = Double.NaN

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

    /** Un número uniforme en el intervalo ABIERTO (0, 1): (k + ½)·2⁻⁵³ (nunca 0 ni 1; sirve para integrandos con singularidad en un extremo). */
    fun siguienteAbierto(): Double = ((siguienteLong() ushr 11) + 0.5) * (1.0 / (1L shl 53))

    /** Un entero uniforme en [a, b] (ambos incluidos, b − a < 2⁶²), sin sesgo de módulo: se rechazan los valores de la última vuelta incompleta. */
    fun siguienteEntre(a: Long, b: Long): Long {
        require(a <= b) { "el intervalo está vacío" }
        val n = b - a + 1
        require(n > 0 && n <= (1L shl 62)) { "el intervalo es demasiado grande" }
        val sobra = ((Long.MAX_VALUE % n) + 1) % n // 2⁶³ mod n
        while (true) {
            val r = siguienteLong() ushr 1 // uniforme en [0, 2⁶³)
            if (r <= Long.MAX_VALUE - sobra) return a + r % n
        }
    }

    /**
     * Una normal estándar N(0, 1) por el método polar de Marsaglia: (u, v) uniforme en el disco unidad, s = u² + v²,
     * z = u·√(−2 ln s / s) (y la segunda, v·√(…), se guarda para la siguiente llamada).
     */
    fun siguienteNormal(): Double {
        if (!normalGuardada.isNaN()) {
            val z = normalGuardada
            normalGuardada = Double.NaN
            return z
        }
        while (true) {
            val u = 2 * siguienteDouble() - 1
            val v = 2 * siguienteDouble() - 1
            val s = u * u + v * v
            if (s >= 1.0 || s == 0.0) continue
            val m = StrictMath.sqrt(-2 * StrictMath.log(s) / s)
            normalGuardada = v * m
            return u * m
        }
    }
}
