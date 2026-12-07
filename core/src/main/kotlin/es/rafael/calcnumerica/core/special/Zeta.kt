package es.rafael.calcnumerica.core.special

import es.rafael.calcnumerica.core.plataforma.toDouble
import java.lang.Math
import java.math.BigDecimal
import java.math.BigInteger
import java.math.MathContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.expm1
import kotlin.math.floor
import kotlin.math.ln

/**
 * Función zeta de Riemann real (fase 19D).
 * - s ≥ ½: ζ(s) = η(s)/(1 − 2^(1−s)), con la función eta alternada acelerada por el algoritmo 2 de P. Borwein («An efficient algorithm for the
 *   Riemann zeta function», 2000): error ≤ 3/(3 + √8)ⁿ con n = 24 (≈ 1e-18). El denominador es −expm1((1 − s)·ln 2): sin cancelación cerca del polo.
 * - s < ½: la ecuación funcional ζ(s) = 2ˢπ^(s−1)·sin(πs/2)·Γ(1 − s)·ζ(1 − s), escrita como sin(πs/2)/(1 − 2ˢ)·η(1 − s) para que s → 0 no divida
 *   0 entre 0; los ceros triviales (−2, −4…) salen 0 exacto.
 * - s = 1 es un polo (NaN).
 */
object Zeta {
    private const val N = 24
    private val LN2 = ln(2.0)

    /** Pesos (d_n − d_k)/d_n de Borwein, k = 0…n − 1, calculados con enteros exactos y redondeados una vez. */
    private val PESOS: DoubleArray = run {
        // d_k = n·Σ_{i=0}^{k} (n+i−1)!·4ⁱ/((n−i)!·(2i)!)
        val n = N
        fun fact(k: Int): BigInteger = (2..k).fold(BigInteger.ONE) { a, i -> a.multiply(BigInteger.valueOf(i.toLong())) }
        val mc = MathContext(50)
        val d = arrayOfNulls<BigDecimal>(n + 1)
        var acumulado = BigDecimal.ZERO
        for (i in 0..n) {
            val numerador = BigDecimal(fact(n + i - 1).multiply(BigInteger.valueOf(4).pow(i)))
            val denominador = BigDecimal(fact(n - i).multiply(fact(2 * i)))
            acumulado = acumulado.add(numerador.divide(denominador, mc))
            d[i] = acumulado.multiply(BigDecimal(n))
        }
        val dn = d[n]!!
        DoubleArray(n) { k -> dn.subtract(d[k]!!).divide(dn, mc).toDouble() }
    }

    /** η(s) = Σ (−1)^k/(k+1)ˢ acelerada, para s ≥ ½. */
    private fun eta(s: Double): Double {
        var suma = 0.0
        // de los términos pequeños a los grandes
        for (k in N - 1 downTo 0) {
            val t = PESOS[k] * Math.pow(k + 1.0, -s)
            suma += if (k % 2 == 0) t else -t
        }
        return suma
    }

    fun zeta(s: Double): Double {
        if (s.isNaN() || s == 1.0) return Double.NaN
        if (s == Double.POSITIVE_INFINITY) return 1.0
        if (s == 0.0) return -0.5
        if (s >= 0.5) return eta(s) / -expm1((1 - s) * LN2)
        if (s < 0 && s == floor(s) && s % 2.0 == 0.0) return 0.0 // ceros triviales
        if (s == Double.NEGATIVE_INFINITY) return Double.NaN
        val r = 1 - s
        val cociente = Especiales.sinPi(s / 2) / -expm1(s * LN2) // sin(πs/2)/(1 − 2ˢ)
        val factor = Math.pow(2.0, s) * Math.pow(PI, s - 1)
        if (r <= 170) return factor * cociente * Gamma.gamma(r) * eta(r)
        // Γ(1 − s) se desborda: en logaritmos (el resultado también acaba desbordándose pronto)
        val l = s * LN2 + (s - 1) * ln(PI) + ln(abs(cociente)) + Gamma.lgamma(r) + ln(eta(r))
        return if (cociente > 0) exp(l) else -exp(l)
    }

    /**
     * ζ(n) − 1 = Σ_{k≥2} k⁻ⁿ para un entero n ≥ 2, sin la cancelación de restar 1 a ζ(n): suma directa hasta K = 40 y el resto de Euler-Maclaurin con
     * 5 términos (error < 1e-19 para n = 2). Lo usa la serie de ln Γ.
     */
    internal fun zetaMenosUno(n: Int): Double {
        val k0 = 40.0
        val nn = n.toDouble()
        // ∫_K^∞ k⁻ⁿ + K⁻ⁿ/2 + Σ_j B₂ⱼ/(2j)!·(n)_{2j−1}·K^(−n−2j+1)
        var cola = Math.pow(k0, 1 - nn) / (nn - 1) + 0.5 * Math.pow(k0, -nn)
        val b = doubleArrayOf(1.0 / 12, -1.0 / 720, 1.0 / 30240, -1.0 / 1209600, 1.0 / 47900160)
        var ascendente = nn // (n)_1
        for (j in 1..5) {
            cola += b[j - 1] * ascendente * Math.pow(k0, -nn - 2 * j + 1)
            ascendente *= (nn + 2 * j - 1) * (nn + 2 * j)
        }
        var suma = cola
        for (k in 39 downTo 2) suma += Math.pow(k.toDouble(), -nn)
        return suma
    }
}
