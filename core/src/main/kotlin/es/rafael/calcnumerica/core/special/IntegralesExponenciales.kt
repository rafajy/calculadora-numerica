package es.rafael.calcnumerica.core.special

import es.rafael.calcnumerica.core.plataforma.toDouble
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.sin

/**
 * **Integral exponencial y seno y coseno integrales** (fase 28A; Abramowitz y Stegun §5.1–5.2, Numerical Recipes 3.ª ed. §6.3 y §6.8.2):
 * - E₁(x) = ∫ₓ^∞ e^(−t)/t dt (x > 0): serie −γ − ln x − Σ(−x)ᵏ/(k·k!) si x ≤ ½ (más allá, sus términos se cancelan); si no, la fracción continua de Legendre por el método de
 *   Lentz modificado (todos sus términos son positivos).
 * - Ei(x) = −VP∫₋ₓ^∞ e^(−t)/t dt: Ei(x) = −E₁(−x) si x < 0; γ + ln x + Σxᵏ/(k·k!) si 0 < x ≤ 40 (términos positivos); el desarrollo asintótico
 *   eˣ/x·Σk!/xᵏ si x > 40 (su error óptimo, ≈ e^(−x), es despreciable).
 * - Si(x) = ∫₀ˣ sin t/t dt y Ci(x) = γ + ln x + ∫₀ˣ (cos t − 1)/t dt (x > 0): series si x ≤ 2; si no, la fracción continua de E₁(ix), con
 *   Ci = −Re(e^(−ix)·h) y Si = π/2 + Im(e^(−ix)·h).
 */
object IntegralesExponenciales {
    private const val EULER = 0.57721566490153286061
    private const val EPS = 1e-17
    private const val DIMINUTO = 1e-300 // Lentz de E₁
    private const val MAX_ITER = 1000

    /** E₁(x) para x > 0 (NaN si x ≤ 0: ahí no es real o tiene el polo). */
    fun e1(x: Double): Double {
        if (x.isNaN() || x <= 0) return Double.NaN
        if (x == Double.POSITIVE_INFINITY) return 0.0
        if (x <= 0.5) {
            var suma = 0.0
            var termino = 1.0
            for (k in 1..MAX_ITER) {
                termino *= -x / k
                val t = termino / k
                suma += t
                if (abs(t) <= EPS * abs(suma)) break
            }
            return -EULER - ln(x) - suma
        }
        if (x > 745) return 0.0
        // fracción continua (NR 6.3.5): E₁(x) = e^(−x)·1/(x + 1 − 1²/(x + 3 − 2²/(x + 5 − …))). Lentz solo decide cuántos términos hacen falta;
        // el valor se obtiene evaluándola de atrás hacia delante, que acumula menos redondeos que el producto de Lentz (≈ 1 ulp frente a ≈ 10)
        var b = x + 1
        var c = 1 / DIMINUTO
        var d = 1 / b
        var n = MAX_ITER
        for (i in 1..MAX_ITER) {
            val an = -(i.toDouble() * i)
            b += 2
            d = 1 / (an * d + b)
            c = b + an / c
            if (abs(c * d - 1) <= EPS) {
                n = i + 2
                break
            }
        }
        var t = x + 2 * n + 1
        for (i in n downTo 1) t = (x + 2 * i - 1) - (i.toDouble() * i) / t
        return exp(-x) / t
    }

    /** Ei(x) (NaN en x = 0, el polo). */
    fun ei(x: Double): Double {
        if (x.isNaN() || x == 0.0) return Double.NaN
        if (x < 0) return -e1(-x)
        if (x == Double.POSITIVE_INFINITY) return Double.POSITIVE_INFINITY
        if (x <= 40) {
            var suma = 0.0
            var termino = 1.0
            for (k in 1..MAX_ITER) {
                termino *= x / k
                val t = termino / k
                suma += t
                if (t <= EPS * suma) break
            }
            return EULER + ln(x) + suma
        }
        if (x > 709.8) return Double.POSITIVE_INFINITY
        var suma = 1.0
        var termino = 1.0
        for (k in 1..MAX_ITER) {
            val siguiente = termino * k / x
            if (siguiente > termino) break
            termino = siguiente
            suma += termino
            if (termino <= EPS * suma) break
        }
        return exp(x) / x * suma
    }

    fun si(x: Double): Double = when {
        x.isNaN() -> Double.NaN
        x.isInfinite() -> if (x > 0) PI / 2 else -PI / 2
        x < 0 -> -siCi(-x)[0]
        x == 0.0 -> 0.0
        else -> siCi(x)[0]
    }

    /** Ci(x) para x > 0 (NaN si x ≤ 0: Ci(0) = −∞ y para x < 0 no es real). */
    fun ci(x: Double): Double = when {
        x.isNaN() || x <= 0 -> Double.NaN
        x == Double.POSITIVE_INFINITY -> 0.0
        else -> siCi(x)[1]
    }

    /** [Si(t), Ci(t)] para t > 0. */
    private fun siCi(t: Double): DoubleArray {
        if (t <= 2) {
            // Si = Σ (−1)ᵏ t^(2k+1)/((2k+1)(2k+1)!), Ci = γ + ln t + Σ (−1)ᵏ t^(2k)/(2k·(2k)!)
            var s = t
            var c = 0.0
            var termino = t // t^m/m!
            var m = 1
            var listaS = false
            var listaC = false
            while (m < MAX_ITER) {
                m++
                termino *= t / m
                val v = termino / m
                val signo = if ((m / 2) % 2 == 0) 1.0 else -1.0
                if (m % 2 == 0) {
                    c += signo * v
                    listaC = v <= EPS * abs(c)
                } else {
                    s += signo * v
                    listaS = v <= EPS * abs(s)
                }
                if (listaS && listaC) break
            }
            return doubleArrayOf(s, EULER + ln(t) + c)
        }
        // fracción continua de E₁(it) (NR 6.8.2): b₁ = 1 + it, bₖ = bₖ₋₁ + 2, aₖ = −(k − 1)²
        val h = FraccionCompleja.evaluar(1.0, t, 2.0) { k -> -((k - 1.0) * (k - 1.0)) }
        val hRe = h[0]
        val hIm = h[1]
        // h·(cos t − i sin t)
        val co = cos(t)
        val se = sin(t)
        val re = hRe * co + hIm * se
        val im = hIm * co - hRe * se
        return doubleArrayOf(PI / 2 + im, -re)
    }
}
