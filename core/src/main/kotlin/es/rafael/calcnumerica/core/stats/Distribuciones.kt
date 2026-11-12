package es.rafael.calcnumerica.core.stats

import es.rafael.calcnumerica.core.interp.DistribucionT
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.ln1p
import kotlin.math.max
import kotlin.math.sqrt

private const val EPS = 2.220446049250313e-16
private const val FPMIN = 1e-300

/**
 * Gamma incompleta regularizada P(a, x) = γ(a, x)/Γ(a) y Q = 1 − P (fase 17C): serie para x < a + 1 y fracción continua de Legendre por el método
 * de Lentz para x ≥ a + 1, cada una en el lado en el que no hay cancelación (Press et al., *Numerical Recipes*, 3.ª ed., §6.2). Es la base de la
 * normal (erfc), de la χ² y de la Poisson. Fuera del dominio (a ≤ 0, x < 0 o NaN) devuelve NaN, que quien la usa convierte en un error.
 */
object FuncionesGamma {
    /** (n − 1)! para n = 1…23: exactos en double (22! < 2⁵³·2¹⁸ tiene representación exacta). */
    private val FACTORIALES: DoubleArray = DoubleArray(23).also { f -> f[0] = 1.0; for (i in 1 until f.size) f[i] = f[i - 1] * i }

    /**
     * ln Γ(z): exacta (salvo el último redondeo del logaritmo) para los enteros 1…23 y los semienteros ½…22½, que son los de la normal (a = ½), las χ² de
     * k entero y las Poisson; la de Lanczos para los demás (error ≈ 1e-15 absoluto, que en ln Γ(1) = 0 sería todo error relativo).
     */
    fun lnGamma(z: Double): Double {
        if (z == floor(z) && z >= 1 && z <= 23) return ln(FACTORIALES[z.toInt() - 1])
        if (z - 0.5 == floor(z - 0.5) && z >= 0.5 && z <= 22.5) {
            // Γ(k + ½) = (2k)!·√π/(4ᵏ·k!) = √π·Π_{j=1..k}(j − ½)
            var g = 1.7724538509055160 // √π
            var j = 0.5
            while (j < z) { g *= j; j += 1.0 }
            return ln(g)
        }
        return DistribucionT.lnGamma(z)
    }

    fun p(a: Double, x: Double): Double = when {
        !(a > 0) || !(x >= 0) -> Double.NaN
        x == 0.0 -> 0.0
        x.isInfinite() -> 1.0
        x < a + 1 -> serie(a, x)
        else -> 1.0 - fraccion(a, x)
    }

    fun q(a: Double, x: Double): Double = when {
        !(a > 0) || !(x >= 0) -> Double.NaN
        x == 0.0 -> 1.0
        x.isInfinite() -> 0.0
        x < a + 1 -> 1.0 - serie(a, x)
        else -> fraccion(a, x)
    }

    /** e^(−x)·xᵃ/Γ(a), en logaritmos para no desbordar. */
    private fun prefactor(a: Double, x: Double): Double = exp(-x + a * ln(x) - lnGamma(a))

    private fun serie(a: Double, x: Double): Double {
        var ap = a
        var del = 1.0 / a
        var suma = del
        for (i in 0 until 100_000) {
            ap += 1.0
            del *= x / ap
            suma += del
            if (abs(del) < abs(suma) * EPS) break
        }
        return suma * prefactor(a, x)
    }

    private fun fraccion(a: Double, x: Double): Double {
        var b = x + 1.0 - a
        var c = 1.0 / FPMIN
        var d = 1.0 / b
        var h = d
        for (i in 1 until 100_000) {
            val an = -i * (i - a)
            b += 2.0
            d = an * d + b
            if (abs(d) < FPMIN) d = FPMIN
            c = b + an / c
            if (abs(c) < FPMIN) c = FPMIN
            d = 1.0 / d
            val del = d * c
            h *= del
            if (abs(del - 1.0) <= EPS) break
        }
        return prefactor(a, x) * h
    }
}

/** Distribución normal N(μ, σ). Φ por la gamma incompleta (erfc, sin cancelación en ninguna cola) y Φ⁻¹ por el algoritmo de Acklam más dos pasos de Halley. */
object Normal {
    private val RAIZ_2PI = sqrt(2 * Math.PI)

    fun densidad(x: Double, mu: Double = 0.0, sigma: Double = 1.0): Double {
        if (!(sigma > 0)) return Double.NaN
        val z = (x - mu) / sigma
        return exp(-0.5 * z * z) / (sigma * RAIZ_2PI)
    }

    /** P(X ≤ x). Para z < 0, ½·Q(½, z²/2) (= ½·erfc(−z/√2)); para z ≥ 0, ½ + ½·P(½, z²/2). */
    fun cdf(x: Double, mu: Double = 0.0, sigma: Double = 1.0): Double {
        if (!(sigma > 0) || x.isNaN()) return Double.NaN
        val z = (x - mu) / sigma
        val h = 0.5 * z * z
        return if (z < 0) 0.5 * FuncionesGamma.q(0.5, h) else 0.5 + 0.5 * FuncionesGamma.p(0.5, h)
    }

    /** P(X > x), sin cancelación en la cola superior. */
    fun supervivencia(x: Double, mu: Double = 0.0, sigma: Double = 1.0): Double = cdf(2 * mu - x, mu, sigma)

    /** El x con P(X ≤ x) = p; ±∞ en p = 0 o 1 y NaN fuera de [0, 1]. */
    fun cuantil(p: Double, mu: Double = 0.0, sigma: Double = 1.0): Double {
        if (!(sigma > 0) || !(p in 0.0..1.0)) return Double.NaN
        return mu + sigma * estandar(p)
    }

    private fun estandar(p: Double): Double {
        if (p == 0.0) return Double.NEGATIVE_INFINITY
        if (p == 1.0) return Double.POSITIVE_INFINITY
        if (p > 0.5) return -estandar(1.0 - p) // 1 − p es exacto para p ≥ ½ (Sterbenz)
        if (p == 0.5) return 0.0
        var x = acklam(p)
        // dos pasos de Halley sobre Φ(x) − p, con la razón calculada en logaritmos para no desbordar en las colas
        repeat(2) {
            val f = cdf(x)
            val u = (f / p - 1.0) * exp(ln(p) + 0.5 * x * x + ln(RAIZ_2PI))
            x -= u / (1.0 + 0.5 * x * u)
        }
        return x
    }

    /** Aproximación racional de P. J. Acklam (2003): error relativo < 1,15e-9 en (0, ½]. */
    private fun acklam(p: Double): Double {
        val a = doubleArrayOf(-3.969683028665376e+01, 2.209460984245205e+02, -2.759285104469687e+02, 1.383577518672690e+02, -3.066479806614716e+01, 2.506628277459239e+00)
        val b = doubleArrayOf(-5.447609879822406e+01, 1.615858368580409e+02, -1.556989798598866e+02, 6.680131188771972e+01, -1.328068155288572e+01)
        val c = doubleArrayOf(-7.784894002430293e-03, -3.223964580411365e-01, -2.400758277161838e+00, -2.549732539343734e+00, 4.374664141464968e+00, 2.938163982698783e+00)
        val d = doubleArrayOf(7.784695709041462e-03, 3.224671290700398e-01, 2.445134137142996e+00, 3.754408661907416e+00)
        return if (p < 0.02425) {
            val q = sqrt(-2 * ln(p))
            (((((c[0] * q + c[1]) * q + c[2]) * q + c[3]) * q + c[4]) * q + c[5]) / ((((d[0] * q + d[1]) * q + d[2]) * q + d[3]) * q + 1)
        } else {
            val q = p - 0.5
            val r = q * q
            (((((a[0] * r + a[1]) * r + a[2]) * r + a[3]) * r + a[4]) * r + a[5]) * q / (((((b[0] * r + b[1]) * r + b[2]) * r + b[3]) * r + b[4]) * r + 1)
        }
    }
}

/** χ² con k grados de libertad (k > 0, no necesariamente entero): F(x) = P(k/2, x/2). */
object ChiCuadrado {
    fun densidad(x: Double, k: Double): Double = when {
        !(k > 0) || x.isNaN() -> Double.NaN
        x < 0 -> 0.0
        x == 0.0 -> if (k < 2) Double.POSITIVE_INFINITY else if (k == 2.0) 0.5 else 0.0
        else -> exp((k / 2 - 1) * ln(x) - x / 2 - (k / 2) * ln(2.0) - FuncionesGamma.lnGamma(k / 2))
    }

    fun cdf(x: Double, k: Double): Double = if (!(k > 0) || x.isNaN()) Double.NaN else if (x <= 0) 0.0 else FuncionesGamma.p(k / 2, x / 2)

    fun supervivencia(x: Double, k: Double): Double = if (!(k > 0) || x.isNaN()) Double.NaN else if (x <= 0) 1.0 else FuncionesGamma.q(k / 2, x / 2)

    /** El x con F(x) = p: encierro por duplicación y bisección hasta el último bit (con la cola superior si p > ½, para no perder precisión). */
    fun cuantil(p: Double, k: Double): Double {
        if (!(k > 0) || !(p in 0.0..1.0)) return Double.NaN
        if (p == 0.0) return 0.0
        if (p == 1.0) return Double.POSITIVE_INFINITY
        val arriba = p > 0.5
        val objetivo = if (arriba) 1.0 - p else p
        // g(x) creciente: F(x) − p, o (1 − p) − Q(x)
        fun g(x: Double) = if (arriba) objetivo - supervivencia(x, k) else cdf(x, k) - objetivo
        var hi = max(k, 1.0)
        while (g(hi) < 0) hi *= 2
        var lo = hi
        while (lo > 1e-300 && g(lo) > 0) lo /= 2
        repeat(2000) {
            val mid = 0.5 * (lo + hi)
            if (mid <= lo || mid >= hi) return mid
            if (g(mid) < 0) lo = mid else hi = mid
        }
        return 0.5 * (lo + hi)
    }
}

/** Binomial B(n, p): número de éxitos en n pruebas independientes. */
object Binomial {
    /** ln C(n, k) sumando min(k, n − k) logaritmos (exacto a pocos ulp) o por ln Γ si el sumatorio sería muy largo. */
    private fun lnCombinaciones(n: Int, k: Int): Double {
        val m = minOf(k, n - k)
        if (m > 10_000) return FuncionesGamma.lnGamma(n + 1.0) - FuncionesGamma.lnGamma(k + 1.0) - FuncionesGamma.lnGamma(n - k + 1.0)
        var s = 0.0
        for (i in 1..m) s += ln((n - m + i).toDouble() / i)
        return s
    }

    private fun valido(n: Int, p: Double) = n >= 0 && p in 0.0..1.0

    fun probabilidad(k: Int, n: Int, p: Double): Double {
        if (!valido(n, p)) return Double.NaN
        if (k < 0 || k > n) return 0.0
        if (p == 0.0) return if (k == 0) 1.0 else 0.0
        if (p == 1.0) return if (k == n) 1.0 else 0.0
        return exp(lnCombinaciones(n, k) + k * ln(p) + (n - k) * ln1p(-p))
    }

    /** P(X ≤ k): suma directa de las probabilidades del lado más corto (n ≤ 5000) o la beta incompleta I₁₋ₚ(n − k, k + 1). */
    fun cdf(k: Int, n: Int, p: Double): Double {
        if (!valido(n, p)) return Double.NaN
        if (k < 0) return 0.0
        if (k >= n) return 1.0
        if (n <= 5000) {
            return if (k < n * p) (0..k).sumOf { probabilidad(it, n, p) }
            else 1.0 - (k + 1..n).sumOf { probabilidad(it, n, p) }
        }
        return DistribucionT.betaRegularizada(1.0 - p, p, (n - k).toDouble(), k + 1.0)
    }

    /** El menor k con P(X ≤ k) ≥ q. */
    fun cuantil(q: Double, n: Int, p: Double): Int {
        require(valido(n, p) && q in 0.0..1.0) { "parámetros fuera de dominio" }
        var lo = -1
        var hi = n
        while (hi - lo > 1) {
            val m = (lo + hi) ushr 1
            if (cdf(m, n, p) >= q) hi = m else lo = m
        }
        return hi
    }

    fun media(n: Int, p: Double) = n * p
    fun varianza(n: Int, p: Double) = n * p * (1 - p)
}

/** Poisson de parámetro λ > 0. */
object Poisson {
    fun probabilidad(k: Int, lambda: Double): Double = when {
        !(lambda > 0) -> Double.NaN
        k < 0 -> 0.0
        else -> exp(k * ln(lambda) - lambda - FuncionesGamma.lnGamma(k + 1.0))
    }

    /**
     * P(X ≤ k): para k < 2000, la suma directa de las probabilidades (cada una casi exacta: P(X ≤ 0) = e^(−λ) sin el 1 − P de la gamma incompleta,
     * que costaría un par de ulp); para k mayor, Q(k + 1, λ).
     */
    fun cdf(k: Int, lambda: Double): Double = when {
        !(lambda > 0) -> Double.NaN
        k < 0 -> 0.0
        k < 2000 -> minOf(1.0, Descriptiva.sumaNeumaier(DoubleArray(k + 1) { probabilidad(it, lambda) }))
        else -> FuncionesGamma.q(k + 1.0, lambda)
    }

    /** El menor k con P(X ≤ k) ≥ q. */
    fun cuantil(q: Double, lambda: Double): Int {
        require(lambda > 0 && q in 0.0..1.0) { "parámetros fuera de dominio" }
        if (q == 0.0) return 0
        var hi = floor(lambda + 10 * sqrt(lambda) + 20).toInt()
        while (cdf(hi, lambda) < q && hi < Int.MAX_VALUE / 2) hi *= 2
        var lo = -1
        while (hi - lo > 1) {
            val m = (lo + hi) ushr 1
            if (cdf(m, lambda) >= q) hi = m else lo = m
        }
        return hi
    }
}
