package es.rafael.calcnumerica.core.special

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.ln1p
import kotlin.math.sqrt

/**
 * W de Lambert real, la solución de w·eʷ = x (fase 19D): la rama principal W₀ (x ≥ −1/e, W ≥ −1) y la rama W₋₁ (−1/e ≤ x < 0, W ≤ −1).
 * - Cerca del punto de ramificación, la serie en p = ±√(2(ex + 1)) (Corless, Gonnet, Hare, Jeffrey y Knuth, «On the Lambert W function», 1996, (4.22)),
 *   con ex + 1 calculado en doble-doble (e partida en dos doubles y producto exacto de Dekker) para no perder las cifras de la resta.
 * - En el resto, iteración de Halley sobre w·eʷ − x, o de Newton sobre w + ln|w| = ln|x| donde w es grande en valor absoluto (sin desbordar eʷ).
 * - El double más próximo a −1/e queda 1,2e-17 por debajo: si ex + 1 está a menos de un redondeo por debajo de 0 se toma como el punto de ramificación.
 */
object LambertW {
    private const val E_ALTO = 2.718281828459045
    private const val E_BAJO = 1.4456468917292502e-16
    private const val EPS = 2.220446049250313e-16

    /** Coeficientes de W = Σ cₖ pᵏ alrededor de x = −1/e. */
    private val SERIE = doubleArrayOf(
        -1.0, 1.0, -1.0 / 3, 11.0 / 72, -43.0 / 540, 769.0 / 17280, -221.0 / 8505, 680863.0 / 43545600, -1963.0 / 204120, 226287557.0 / 37623398400.0,
    )

    /** e·x + 1 con error del orden de ε·|ex + 1| + ε²: producto exacto de Dekker (sin fma, que en Android solo existe desde la API 33). */
    internal fun exMasUno(x: Double): Double {
        val p = E_ALTO * x
        val error = dekker(E_ALTO, x, p)
        return (p + 1) + (error + E_BAJO * x)
    }

    /** El error de redondeo de a·b = p (exacto, por la partición de Veltkamp). */
    private fun dekker(a: Double, b: Double, p: Double): Double {
        fun partir(v: Double): Pair<Double, Double> {
            val c = 134217729.0 * v // 2²⁷ + 1
            val alto = c - (c - v)
            return alto to v - alto
        }
        val (a1, a2) = partir(a)
        val (b1, b2) = partir(b)
        return ((a1 * b1 - p) + a1 * b2 + a2 * b1) + a2 * b2
    }

    /** W en la rama [rama] (0 o −1); NaN fuera de su dominio. */
    fun w(x: Double, rama: Int = 0): Double {
        if (x.isNaN() || (rama != 0 && rama != -1)) return Double.NaN
        if (rama == 0 && x == Double.POSITIVE_INFINITY) return Double.POSITIVE_INFINITY
        if (rama == 0 && x == 0.0) return x
        if (rama == -1 && x >= 0) return Double.NaN
        // lejos del punto de ramificación no hace falta p
        if (x >= -0.25) return if (rama == 0) principal(x, 0.0) else menosUno(x, 0.0)
        var r = exMasUno(x)
        if (r < 0) {
            if (r < -2 * EPS) return Double.NaN // x < −1/e
            r = 0.0
        }
        val p = (if (rama == 0) 1.0 else -1.0) * sqrt(2 * r)
        if (abs(p) < 0.03) return serie(p)
        return if (rama == 0) principal(x, p) else menosUno(x, p)
    }

    private fun serie(p: Double): Double {
        var s = 0.0
        for (k in SERIE.indices.reversed()) s = s * p + SERIE[k]
        return s
    }

    private fun principal(x: Double, p: Double): Double {
        if (abs(x) < 1e-4) {
            // W = x − x² + 3x³/2 − 8x⁴/3 + 125x⁵/24 + O(x⁶)
            return x * (1 + x * (-1 + x * (1.5 + x * (-8.0 / 3 + x * 125.0 / 24))))
        }
        if (x >= 3) {
            // w + ln w = ln x, desde w ≈ L₁ − L₂ + L₂/L₁ (Newton, sin desbordar eʷ)
            val l1 = ln(x)
            val l2 = ln(l1)
            var w = l1 - l2 + l2 / l1
            repeat(30) {
                val paso = (w + ln(w) - l1) / (1 + 1 / w)
                w -= paso
                if (abs(paso) <= 2 * EPS * abs(w)) return w
            }
            return w
        }
        val inicio = if (x < -0.32) serie(p) else ln1p(x).let { l -> l * (1 - ln1p(l) / (2 + l)) } // Winitzki (2003)
        return halley(x, inicio)
    }

    private fun menosUno(x: Double, p: Double): Double {
        if (x < -0.25) return halley(x, serie(p))
        // w + ln(−w) = ln(−x), desde w ≈ L₁ − L₂ + L₂/L₁ con L₁ = ln(−x), L₂ = ln(−L₁)
        val l1 = ln(-x)
        val l2 = ln(-l1)
        var w = l1 - l2 + l2 / l1
        repeat(40) {
            val paso = (w + ln(-w) - l1) / (1 + 1 / w)
            w -= paso
            if (abs(paso) <= 2 * EPS * abs(w)) return w
        }
        return w
    }

    /** Halley sobre f(w) = w·eʷ − x: w ← w − f/(eʷ(w + 1) − (w + 2)f/(2w + 2)). */
    private fun halley(x: Double, inicio: Double): Double {
        var w = inicio
        repeat(40) {
            val ew = exp(w)
            val f = w * ew - x
            val paso = f / (ew * (w + 1) - (w + 2) * f / (2 * w + 2))
            w -= paso
            if (abs(paso) <= 2 * EPS * abs(w) || f == 0.0) return w
        }
        return w
    }
}
