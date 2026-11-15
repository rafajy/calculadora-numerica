package es.rafael.calcnumerica.core.special

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Integrales elípticas completas de primera y segunda especie con el PARÁMETRO m = k² (la convención de Abramowitz y Stegun y de mpmath):
 * K(m) = ∫₀^(π/2) dθ/√(1 − m·sin²θ) y E(m) = ∫₀^(π/2) √(1 − m·sin²θ) dθ (fase 19D).
 *
 * Media aritmético-geométrica (A&S 17.6): K = π/(2·M(1, √(1 − m))) y E = K·(1 − Σ 2ⁿ⁻¹cₙ²), con c₀² = m y c_{n+1} = cₙ²/(4a_{n+1}) (sin la resta
 * aₙ − bₙ). Para m < 0, la transformación imaginaria K(m) = K(m/(m − 1))/√(1 − m) y E(m) = √(1 − m)·E(m/(m − 1)), pasando el complementario
 * 1/(1 − m) ya calculado (restarlo de 1 perdería cifras con m muy negativo). K(1) = ∞; m > 1 no da un real (NaN).
 */
object Elipticas {
    private const val EPS = 2.220446049250313e-16

    fun k(m: Double): Double {
        if (m.isNaN() || m >= 1) return Double.NaN
        if (m == Double.NEGATIVE_INFINITY) return 0.0
        if (m < 0) return agm(m / (m - 1), 1 / (1 - m)).first / sqrt(1 - m)
        return agm(m, 1 - m).first
    }

    fun e(m: Double): Double {
        if (m.isNaN() || m > 1) return Double.NaN
        if (m == 1.0) return 1.0
        if (m == Double.NEGATIVE_INFINITY) return Double.POSITIVE_INFINITY
        if (m < 0) return agm(m / (m - 1), 1 / (1 - m)).second * sqrt(1 - m)
        return agm(m, 1 - m).second
    }

    /** (K, E) para 0 ≤ m < 1, con su complementario [mc] = 1 − m. */
    private fun agm(m: Double, mc: Double): Pair<Double, Double> {
        var a = 1.0
        var b = sqrt(mc)
        var c2 = m // c₀²
        var potencia = 0.5 // 2ⁿ⁻¹
        var suma = potencia * c2
        for (iteracion in 0 until 60) {
            val a1 = (a + b) / 2
            val b1 = sqrt(a * b)
            c2 = c2 * c2 / (16 * a1 * a1) // c_{n+1}² = (cₙ²/(4a_{n+1}))²
            potencia *= 2
            suma += potencia * c2
            val convergido = abs(a - b) <= EPS * a
            a = a1
            b = b1
            if (convergido) break
        }
        val k = PI / (2 * a)
        return k to k * (1 - suma)
    }
}
