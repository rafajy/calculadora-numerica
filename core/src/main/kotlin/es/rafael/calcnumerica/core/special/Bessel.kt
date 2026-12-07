package es.rafael.calcnumerica.core.special

import es.rafael.calcnumerica.core.plataforma.toDouble
import java.lang.Math
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.sin
import kotlin.math.sinh
import kotlin.math.sqrt

/**
 * Funciones de Bessel de orden entero Jₙ, Yₙ, Iₙ y Kₙ (fase 19D). El orden n debe ser un entero con |n| ≤ [MAX_ORDEN]; Yₙ y Kₙ solo existen para
 * x > 0. Fuera del dominio, NaN; si no cabe en un double, ±∞.
 *
 * - **Jₙ**: recurrencia de Miller hacia atrás normalizada con J₀ + 2ΣJ₂ₖ = 1 (Numerical Recipes, 3.ª ed., §6.5) si x ≤ 25 o n > x/2; si no, J₀ y J₁
 *   por el desarrollo asintótico de Hankel (Abramowitz y Stegun 9.2.5–9.2.10) y recurrencia hacia delante, estable mientras n < x.
 * - **Yₙ**: para x < 25, Y₀ e Y₁ por sus series de Neumann en los Jₖ de Miller (A&S 9.1.88–9.1.89); para x ≥ 25, Hankel; después, recurrencia
 *   hacia delante (Yₙ es la solución dominante).
 * - **Iₙ**: Miller hacia atrás normalizado con e^x = I₀ + 2ΣIₖ (todos los términos positivos: sin cancelación).
 * - **Kₙ**: K₀ y K₁ por la regla del trapecio sobre Kᵥ(x) = ∫₀^∞ e^(−x·cosh t)·cosh(νt) dt, que converge exponencialmente porque el integrando es
 *   analítico en una franja (Trefethen y Weideman, *SIAM Review* 56, 2014), con e^x sacado fuera; después, recurrencia hacia delante (estable).
 */
object Bessel {
    const val MAX_ORDEN = 10_000
    private const val EPS = 2.220446049250313e-16
    private const val EULER = 0.5772156649015329
    private const val GRANDE = 1e250
    private const val UMBRAL_HANKEL = 25.0
    private val LN2 = ln(2.0)

    /** El orden como entero, o `null` si no es un entero de |n| ≤ [MAX_ORDEN]. */
    fun orden(n: Double): Int? = if (n == floor(n) && abs(n) <= MAX_ORDEN) n.toInt() else null

    private fun impar(n: Int) = n % 2 != 0

    fun j(n: Double, x: Double): Double {
        val k = orden(n) ?: return Double.NaN
        if (x.isNaN()) return Double.NaN
        if (x.isInfinite()) return 0.0
        val m = abs(k)
        var r = jPositivo(m, abs(x))
        if (k < 0 && impar(m)) r = -r
        if (x < 0 && impar(m)) r = -r
        return r
    }

    fun y(n: Double, x: Double): Double {
        val k = orden(n) ?: return Double.NaN
        if (!(x > 0)) return Double.NaN
        if (x.isInfinite()) return 0.0
        val m = abs(k)
        val r = yPositivo(m, x)
        return if (k < 0 && impar(m)) -r else r
    }

    fun i(n: Double, x: Double): Double {
        val k = orden(n) ?: return Double.NaN
        if (x.isNaN()) return Double.NaN
        val m = abs(k)
        val r = iPositivo(m, abs(x))
        return if (x < 0 && impar(m)) -r else r
    }

    fun k(n: Double, x: Double): Double {
        val k = orden(n) ?: return Double.NaN
        if (!(x > 0)) return Double.NaN
        if (x.isInfinite()) return 0.0
        return kPositivo(abs(k), x)
    }

    // ---------- J ----------

    /** Para x < [DIMINUTO] el primer término de la serie, (x/2)ⁿ/n!, tiene ya todas las cifras (el siguiente es x²/(4(n+1)) veces menor). */
    private const val DIMINUTO = 1e-50

    private fun primerTermino(n: Int, x: Double): Double = if (n > 170) 0.0 else Math.pow(x / 2, n.toDouble()) / Gamma.gamma(n + 1.0)

    private fun jPositivo(n: Int, x: Double): Double {
        if (x == 0.0) return if (n == 0) 1.0 else 0.0
        if (x < DIMINUTO) return primerTermino(n, x)
        if (x >= UMBRAL_HANKEL && n <= x / 2) {
            val (j0, j1) = hankel(1, x).let { it[0] to it[1] }
            return adelante(n, x, j0, j1)
        }
        return miller(n, x).first
    }

    /** Recurrencia hacia delante C_{k+1} = (2k/x)C_k − C_{k−1} desde C₀ y C₁ (Jₙ si n < x, Yₙ siempre). */
    private fun adelante(n: Int, x: Double, c0: Double, c1: Double): Double {
        if (n == 0) return c0
        var anterior = c0
        var actual = c1
        for (k in 1 until n) {
            val siguiente = 2.0 * k / x * actual - anterior
            anterior = actual
            actual = siguiente
            if (actual.isInfinite()) return actual
        }
        return actual
    }

    /** Índice de arranque de Miller: muy por encima de n y de x, donde Jₖ(x) es despreciable. */
    private fun arranque(n: Int, x: Double): Int {
        val base = maxOf(n.toDouble(), x)
        val m = base + 30 + 12 * Math.cbrt(base) + sqrt(60 * base)
        val e = m.toInt()
        return if (e % 2 == 0) e else e + 1
    }

    /**
     * Miller hacia atrás: Jₙ(x) y, si [neumann], las sumas para Y₀ e Y₁: S₀ = Σ_{k≥1} (−1)ᵏJ₂ₖ/k y S₁ = Σ_{k≥1} (−1)ᵏ(2k+1)J₂ₖ₊₁/(k(k+1)), más J₀ y J₁.
     * Devuelve (Jₙ, [J₀, J₁, S₀, S₁]).
     */
    private fun miller(n: Int, x: Double, neumann: Boolean = false): Pair<Double, DoubleArray> {
        val m = arranque(n, x)
        var siguiente = 0.0 // J_{k+1}
        var actual = 1e-300 // J_k, sin normalizar
        var norma = 0.0
        var jn = 0.0
        var s0 = 0.0
        var s1 = 0.0
        var j1 = 0.0
        if (m == n) jn = actual
        for (k in m downTo 1) {
            val anterior = 2.0 * k / x * actual - siguiente // J_{k−1}
            siguiente = actual
            actual = anterior
            val indice = k - 1
            if (abs(actual) > GRANDE) {
                actual /= GRANDE
                siguiente /= GRANDE
                jn /= GRANDE
                norma /= GRANDE
                s0 /= GRANDE
                s1 /= GRANDE
                j1 /= GRANDE
            }
            if (indice == n) jn = actual
            if (indice == 1) j1 = actual
            if (indice > 0 && indice % 2 == 0) {
                norma += 2 * actual
                if (neumann) {
                    val kk = indice / 2
                    s0 += (if (kk % 2 == 0) 1.0 else -1.0) * actual / kk
                }
            }
            if (neumann && indice >= 3 && indice % 2 == 1) {
                val kk = (indice - 1) / 2
                s1 += (if (kk % 2 == 0) 1.0 else -1.0) * (2.0 * kk + 1) * actual / (kk.toDouble() * (kk + 1))
            }
        }
        norma += actual // J₀
        val j0 = actual
        return jn / norma to doubleArrayOf(j0 / norma, j1 / norma, s0 / norma, s1 / norma)
    }

    /**
     * Hankel: Jᵥ e Yᵥ (v = 0 y v = 1 si [hasta] = 1) con P y Q asintóticos; cos(x − φ) y sin(x − φ) se forman con cos x y sin x para no perder la
     * reducción del argumento cuando x es grande. Devuelve [J₀, J₁, Y₀, Y₁].
     */
    private fun hankel(hasta: Int, x: Double): DoubleArray {
        val r = DoubleArray(4)
        val cx = cos(x)
        val sx = sin(x)
        val factor = sqrt(2 / (PI * x))
        val h = sqrt(0.5)
        for (v in 0..hasta) {
            val mu = 4.0 * v * v
            var p = 0.0
            var q = 0.0
            var t = 1.0
            var minimo = Double.MAX_VALUE
            var k = 0
            while (true) {
                if (k % 4 == 0) p += t else if (k % 4 == 1) q += t else if (k % 4 == 2) p -= t else q -= t
                k++
                val siguiente = t * (mu - (2.0 * k - 1) * (2.0 * k - 1)) / (k * 8 * x)
                if (abs(siguiente) >= minimo || abs(siguiente) < EPS * 1e-3 || k > 200) break
                minimo = abs(siguiente)
                t = siguiente
            }
            // φ = (2v + 1)π/4: v = 0 → π/4, v = 1 → 3π/4
            val cphi = if (v == 0) h else -h
            val sphi = h
            val cosChi = cx * cphi + sx * sphi
            val sinChi = sx * cphi - cx * sphi
            r[v] = factor * (p * cosChi - q * sinChi)
            r[2 + v] = factor * (p * sinChi + q * cosChi)
        }
        return r
    }

    // ---------- Y ----------

    private fun yPositivo(n: Int, x: Double): Double {
        val y0: Double
        val y1: Double
        if (x < DIMINUTO) {
            y0 = 2 / PI * (ln(x / 2) + EULER)
            y1 = -2 / (PI * x)
        } else if (x >= UMBRAL_HANKEL) {
            val h = hankel(1, x)
            y0 = h[2]
            y1 = h[3]
        } else {
            val (_, d) = miller(1, x, neumann = true)
            val j0 = d[0]
            val j1 = d[1]
            val l = ln(x / 2)
            y0 = 2 / PI * (l + EULER) * j0 - 4 / PI * d[2]
            // Y₁ = −2J₀/(πx) + (2/π)(ln(x/2) − ψ(2))J₁ − (2/π)S₁, ψ(2) = 1 − γ
            y1 = -2 * j0 / (PI * x) + 2 / PI * (l - (1 - EULER)) * j1 - 2 / PI * d[3]
        }
        return adelante(n, x, y0, y1)
    }

    // ---------- I ----------

    private fun iPositivo(n: Int, x: Double): Double {
        if (x == 0.0) return if (n == 0) 1.0 else 0.0
        if (x.isInfinite()) return Double.POSITIVE_INFINITY
        if (x > 1e6) return Double.POSITIVE_INFINITY // Iₙ(x) ≥ e^(x − n²/(2x))/√(2πx) para n ≤ 10⁴: se desborda
        if (x < DIMINUTO) return primerTermino(n, x)
        // arranque: Iₖ(x)/I₀(x) ≈ e^(−k²/(2x)) para x grande, (x/2)ᵏ/k! para x pequeño
        val m = (sqrt(n.toDouble() * n + 80 * x) + 30).toInt().coerceAtLeast(n + 20)
        var siguiente = 0.0
        var actual = 1e-300
        var suma = 0.0
        var r = 0.0
        if (m == n) r = actual
        for (k in m downTo 1) {
            val anterior = 2.0 * k / x * actual + siguiente // I_{k−1}
            siguiente = actual
            actual = anterior
            if (actual > GRANDE) {
                actual /= GRANDE
                siguiente /= GRANDE
                r /= GRANDE
                suma /= GRANDE
            }
            if (k - 1 == n) r = actual
            if (k - 1 > 0) suma += 2 * actual
        }
        suma += actual // I₀
        val cociente = r / suma
        // e^x · cociente sin desbordar por el camino
        return if (x < 709) exp(x) * cociente else exp(x / 2) * cociente * exp(x / 2)
    }

    // ---------- K ----------

    /**
     * e^x·Kᵥ(x) = ∫₀^∞ e^(−2x·sinh²(t/2))·cosh(vt) dt para v = 0, 1, por el trapecio con paso h = 2πd/42 en una franja de semianchura
     * d = mín(1, √(2/x)): el error es ≈ e^(−2πd/h)·e^(x(1 − cos d)) ≤ e^(−41) relativo.
     */
    private fun kEscalada(v: Int, x: Double): Double {
        val d = minOf(1.0, sqrt(2 / x))
        val h = 2 * PI * d / 42
        var suma = 0.5 * 1.0 // t = 0: e⁰·cosh(0) = 1, con peso ½
        var k = 1
        while (true) {
            val t = k * h
            val s = sinh(t / 2)
            val termino = exp(-2 * x * s * s) * (if (v == 0) 1.0 else Math.cosh(t))
            suma += termino
            if (termino < 1e-18 * suma || k > 100_000) break
            k++
        }
        return h * suma
    }

    private fun kPositivo(n: Int, x: Double): Double {
        // recurrencia hacia delante K_{k+1} = K_{k−1} + (2k/x)K_k sobre los valores escalados por e^x, con un exponente aparte para no desbordar
        // x diminuto: K₀ ≈ −ln(x/2) − γ y K₁ ≈ 1/x (e^x = 1)
        var anterior = if (x < DIMINUTO) -ln(x / 2) - EULER else kEscalada(0, x)
        if (n == 0) return escalar(anterior, 0, x)
        var actual = if (x < DIMINUTO) 1 / x else kEscalada(1, x)
        var exponente = 0
        for (k in 1 until n) {
            val siguiente = anterior + 2.0 * k / x * actual
            anterior = actual
            actual = siguiente
            if (actual > GRANDE) {
                actual = Math.scalb(actual, -800)
                anterior = Math.scalb(anterior, -800)
                exponente += 800
            }
        }
        return escalar(actual, exponente, x)
    }

    /** valor·2^exponente·e^(−x), en un orden que no desborde ni se anule antes de tiempo. */
    private fun escalar(valor: Double, exponente: Int, x: Double): Double {
        if (exponente > 0) return exp(ln(valor) + exponente * LN2 - x) // solo con órdenes enormes: el valor es gigantesco o se desborda
        val mitad = exp(-x / 2)
        return valor * mitad * mitad
    }
}
