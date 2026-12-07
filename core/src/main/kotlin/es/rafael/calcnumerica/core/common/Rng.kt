package es.rafael.calcnumerica.core.common

import es.rafael.calcnumerica.core.plataforma.toDouble
import java.lang.StrictMath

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

    /**
     * Fase 26G: una binomial B(n, p), exacta. Con n·min(p, 1 − p) < 10, por inversión (búsqueda secuencial desde 0 con la recurrencia
     * f(k+1) = f(k)·(n − k)/(k + 1)·p/q); si no, por **BTRD** (Hörmann, «The generation of binomial random variates», *J. Statist. Comput.
     * Simul.* 46, 1993: rechazo transformado con cuadrado de descomposición y la corrección de Stirling tabulada). Usa `StrictMath`: la misma
     * semilla da la misma secuencia en la JVM y en ART.
     */
    fun siguienteBinomial(n: Int, p: Double): Int {
        require(n >= 0) { "n debe ser ≥ 0" }
        require(p in 0.0..1.0) { "p debe estar en [0, 1]" }
        if (n == 0 || p == 0.0) return 0
        if (p == 1.0) return n
        val invertir = p > 0.5
        val pp = if (invertir) 1 - p else p
        val k = if (n * pp < 10) binomialInversion(n, pp) else binomialBtrd(n, pp)
        return if (invertir) n - k else k
    }

    private fun binomialInversion(n: Int, p: Double): Int {
        val q = 1 - p
        val s = p / q
        while (true) {
            var f = StrictMath.pow(q, n.toDouble())
            var u = siguienteDouble()
            var k = 0
            while (true) {
                if (u < f) return k
                u -= f
                if (k >= n) break // el redondeo dejó u por encima de la suma: se repite
                f *= s * (n - k) / (k + 1)
                k++
            }
        }
    }

    private fun binomialBtrd(n: Int, p: Double): Int {
        val m = StrictMath.floor((n + 1) * p).toInt()
        val r = p / (1 - p)
        val nr = (n + 1) * r
        val npq = n * p * (1 - p)
        val raiz = StrictMath.sqrt(npq)
        val b = 1.15 + 2.53 * raiz
        val a = -0.0873 + 0.0248 * b + 0.01 * p
        val c = n * p + 0.5
        val alfa = (2.83 + 5.1 / b) * raiz
        val vr = 0.92 - 4.2 / b
        val urvr = 0.86 * vr
        while (true) {
            var v = siguienteDouble()
            var u: Double
            if (v <= urvr) {
                u = v / vr - 0.43
                return StrictMath.floor((2 * a / (0.5 - StrictMath.abs(u)) + b) * u + c).toInt()
            }
            if (v >= vr) {
                u = siguienteDouble() - 0.5
            } else {
                u = v / vr - 0.93
                u = (if (u < 0) -0.5 else 0.5) - u
                v = siguienteDouble() * vr
            }
            val us = 0.5 - StrictMath.abs(u)
            val k = StrictMath.floor((2 * a / us + b) * u + c).toInt()
            if (k < 0 || k > n) continue
            v = v * alfa / (a / (us * us) + b)
            val km = StrictMath.abs(k - m)
            if (km <= 15) {
                // f(k)/f(m) por la recurrencia
                var f = 1.0
                if (m < k) {
                    for (i in m + 1..k) f *= nr / i - r
                } else if (m > k) {
                    for (i in k + 1..m) v *= nr / i - r
                }
                if (v <= f) return k
                continue
            }
            // compresión por la normal y, si no basta, la cota exacta con la corrección de Stirling
            v = StrictMath.log(v)
            val rho = (km / npq) * (((km / 3.0 + 0.625) * km + 1.0 / 6.0) / npq + 0.5)
            val t = -km.toDouble() * km / (2 * npq)
            if (v < t - rho) return k
            if (v > t + rho) continue
            val nm = n - m + 1
            val h = (m + 0.5) * StrictMath.log((m + 1) / (r * nm)) + correccionStirling(m) + correccionStirling(n - m)
            val nk = n - k + 1
            if (v <= h + (n + 1) * StrictMath.log(nm.toDouble() / nk) + (k + 0.5) * StrictMath.log(nk * r / (k + 1)) - correccionStirling(k) - correccionStirling(n - k)) return k
        }
    }

    private companion object {
        /** ln k! − [(k + ½)·ln(k + 1) − (k + 1) + ½·ln 2π], tabulada para k ≤ 9 (Hörmann, 1993). */
        val STIRLING = doubleArrayOf(
            0.08106146679532726, 0.04134069595540929, 0.02767792568499834, 0.02079067210376509, 0.01664469118982119,
            0.01387612882307075, 0.01189670994589177, 0.01041126526197209, 0.009255462182712733, 0.008330563433362871,
        )

        fun correccionStirling(k: Int): Double {
            if (k <= 9) return STIRLING[k]
            val r = 1.0 / (k + 1)
            val r2 = r * r
            return (1.0 / 12 - (1.0 / 360 - 1.0 / 1260 * r2) * r2) * r
        }
    }
}
