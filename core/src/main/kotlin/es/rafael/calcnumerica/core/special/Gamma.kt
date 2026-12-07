package es.rafael.calcnumerica.core.special

import es.rafael.calcnumerica.core.plataforma.toDouble
import java.lang.Math
import java.math.BigInteger
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.ln1p
import kotlin.math.sqrt

/**
 * Γ(x), ln|Γ(x)| y B(a, b) reales (fase 19D). Fuera del dominio (los polos 0, −1, −2…) devuelven NaN; si el resultado no cabe en un double,
 * ±∞ (quien las usa lo convierte en un error en español con [Especiales.motivo]).
 *
 * - **Γ**: los enteros 1…171 son (n − 1)! exacto con un solo redondeo (BigInteger); para x > 0, la exponencial de la serie de ln Γ de abajo cerca de
 *   1 y 2 (con la recurrencia hasta 13) y la serie de Stirling desde 13 (la aproximación de Lanczos de 9 términos se probó y no pasa de 2e-14 en
 *   x = 50,5); para x < 0, la reflexión Γ(x) = π/(sin(πx)·Γ(1 − x)), con sin(πx) sin pérdida cerca de los enteros ([Especiales.sinPi]).
 * - **ln|Γ|**: alrededor de 1 y de 2, la serie de Taylor ln Γ(2 + z) = (1 − γ)z + Σ (−1)ⁿ(ζ(n) − 1)zⁿ/n (Abramowitz y Stegun 6.1.33), que da error
 *   relativo pequeño también cerca de los ceros x = 1 y x = 2; hasta 13, la recurrencia hacia esa zona; desde 13, la serie de Stirling con 8 términos.
 * - **B(a, b)** = Γ(a)Γ(b)/Γ(a + b) si a + b ≤ 171; si no, en logaritmos con la diferencia de Stirling escrita sin restar los términos grandes.
 */
object Gamma {
    private const val EULER = 0.5772156649015329
    private val LN_RAIZ_2PI = 0.5 * ln(2 * PI)
    private val RAIZ_2PI = sqrt(2 * PI)

    /** (n − 1)! para n = 1…171, redondeado una sola vez desde el entero exacto. */
    private val FACTORIALES: DoubleArray = DoubleArray(171).also { f ->
        var b = BigInteger.ONE
        for (i in f.indices) {
            if (i > 0) b = b.multiply(BigInteger.valueOf(i.toLong()))
            f[i] = b.toDouble()
        }
    }

    /** ζ(n) − 1 para n = 2…40 (la cola Σ k⁻ⁿ desde k = 2, sumada al revés; para n ≥ 2 converge con 10⁵ términos más el resto de Euler-Maclaurin). */
    private val ZETA_MENOS_UNO: DoubleArray = DoubleArray(41).also { z ->
        for (n in 2..40) z[n] = Zeta.zetaMenosUno(n)
    }

    /** Coeficientes de Stirling B₂ₖ/(2k(2k − 1)), k = 1…8. */
    private val STIRLING = doubleArrayOf(
        1.0 / 12, -1.0 / 360, 1.0 / 1260, -1.0 / 1680, 1.0 / 1188, -691.0 / 360360, 1.0 / 156, -3617.0 / 122400,
    )

    /** ¿x es un polo de Γ (0, −1, −2…)? */
    fun esPolo(x: Double): Boolean = x <= 0 && x == floor(x)

    fun gamma(x: Double): Double {
        if (x.isNaN() || esPolo(x)) return Double.NaN
        if (x == floor(x)) return if (x <= 171) FACTORIALES[x.toInt() - 1] else Double.POSITIVE_INFINITY
        if (x > 171.7) return Double.POSITIVE_INFINITY
        if (x > 0) return positiva(x)
        // reflexión
        val s = Especiales.sinPi(x)
        val y = 1 - x
        if (y > 171.5) {
            // Γ(1 − x) se desborda; Γ(x) es diminuta (o 0): en logaritmos
            val l = ln(PI) - ln(abs(s)) - lgamma(y)
            return if (s > 0) exp(l) else -exp(l)
        }
        return PI / (s * positiva(y))
    }

    /**
     * Γ(x) para x > 0 no entero: e^(ln Γ) con la serie de Taylor cerca de 1 y de 2 (|ln Γ| ≤ 0,6 ahí: la exponencial no amplifica), la recurrencia
     * hasta 13 y, desde 13, Stirling √(2π)·x^(x−½)·e^(−x)·e^ω(x) con la potencia en dos mitades (x − ½ y su mitad son exactas).
     */
    private fun positiva(x: Double): Double {
        if (x < 0.5) return exp(lnGammaUnoMas(x)) / x
        if (x <= 1.5) return exp(lnGammaUnoMas(x - 1))
        if (x <= 2.5) return exp(lnGammaDosMas(x - 2))
        if (x < 13) {
            var y = x
            var producto = 1.0
            while (y > 2.5) {
                y -= 1
                producto *= y
            }
            return producto * exp(lnGammaDosMas(y - 2))
        }
        val mitad = Math.pow(x, (x - 0.5) / 2)
        return RAIZ_2PI * mitad * exp(-x) * exp(omega(x)) * mitad
    }

    /** ln|Γ(x)|. */
    fun lgamma(x: Double): Double {
        if (x.isNaN() || esPolo(x)) return Double.NaN
        if (x.isInfinite()) return Double.POSITIVE_INFINITY
        if (x < 0) return ln(PI / abs(Especiales.sinPi(x))) - lgamma(1 - x)
        if (x < 0.5) return lnGammaUnoMas(x) - ln(x)
        if (x <= 1.5) return lnGammaUnoMas(x - 1)
        if (x <= 2.5) return lnGammaDosMas(x - 2)
        if (x < 13) {
            // Γ(x) = (x − 1)(x − 2)···(x − k)·Γ(x − k) con x − k en (1,5; 2,5]; las restas de un entero son exactas
            var y = x
            var producto = 1.0
            while (y > 2.5) {
                y -= 1
                producto *= y
            }
            return ln(producto) + lnGammaDosMas(y - 2)
        }
        return stirling(x)
    }

    /** ln Γ(2 + z), |z| ≤ ½ (sin término logarítmico: error relativo pequeño también en z → 0). */
    private fun lnGammaDosMas(z: Double): Double {
        var s = 0.0
        var potencia = -z // (−z)ⁿ = (−1)ⁿzⁿ
        for (n in 2..40) {
            potencia *= -z
            val termino = ZETA_MENOS_UNO[n] * potencia / n
            s += termino
            if (abs(termino) <= 1e-18 * abs(s)) break
        }
        return (1 - EULER) * z + s
    }

    /** ln Γ(1 + z) = ln Γ(2 + z) − ln(1 + z), |z| ≤ ½. */
    private fun lnGammaUnoMas(z: Double): Double = lnGammaDosMas(z) - ln1p(z)

    /** Corrección de Stirling ω(x) = ln Γ(x) − [(x − ½)ln x − x + ½ln 2π], x ≥ 13. */
    private fun omega(x: Double): Double {
        val r = 1 / (x * x)
        var s = 0.0
        for (k in STIRLING.indices.reversed()) s = s * r + STIRLING[k]
        return s / x
    }

    private fun stirling(x: Double): Double = x * (ln(x) - 1) - 0.5 * ln(x) + LN_RAIZ_2PI + omega(x)

    /** B(a, b). */
    fun beta(a: Double, b: Double): Double {
        if (a.isNaN() || b.isNaN() || esPolo(a) || esPolo(b)) return Double.NaN
        val s = a + b
        if (esPolo(s)) return 0.0 // 1/Γ(a + b) = 0
        if (a > 0 && b > 0) {
            val p = minOf(a, b)
            val q = maxOf(a, b)
            if (s <= 171) return gamma(p) * (gamma(q) / gamma(s))
            return exp(lnBetaGrande(p, q))
        }
        if (maxOf(abs(a), abs(b), abs(s)) <= 170) return gamma(a) * gamma(b) / gamma(s)
        val signo = signoGamma(a) * signoGamma(b) * signoGamma(s)
        return signo * exp(lgamma(a) + lgamma(b) - lgamma(s))
    }

    /** Signo de Γ(x): positivo para x > 0; para x < 0, positivo si ⌊x⌋ es par (Γ(−0,5) < 0, Γ(−1,5) > 0). */
    private fun signoGamma(x: Double): Double = if (x > 0 || Math.floorMod(floor(x).toLong(), 2L) == 0L) 1.0 else -1.0

    /**
     * ln B(p, q) con 0 < p ≤ q y p + q > 171, sin restar los ln Γ grandes: si p ≥ 13,
     * ½ln 2π + (p − ½)ln(p/(p+q)) + (q − ½)ln(q/(p+q)) − ½ln(p+q) + ω(p) + ω(q) − ω(p+q); si no, ln Γ(p) + [ln Γ(q) − ln Γ(q + p)] con la diferencia
     * (q − ½)·ln(q/(q+p)) − p·ln(q+p) + p + ω(q) − ω(q+p).
     */
    private fun lnBetaGrande(p: Double, q: Double): Double {
        val s = p + q
        if (p >= 13) {
            return LN_RAIZ_2PI - (p - 0.5) * ln1p(q / p) - (q - 0.5) * ln1p(p / q) - 0.5 * ln(s) + omega(p) + omega(q) - omega(s)
        }
        val diferencia = -(q - 0.5) * ln1p(p / q) - p * ln(s) + p + omega(q) - omega(s)
        return lgamma(p) + diferencia
    }
}
