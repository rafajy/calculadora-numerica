package es.rafael.calcnumerica.core.special

import java.lang.Math
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * **Integrales de Fresnel** C(x) = ∫₀ˣ cos(πt²/2) dt y S(x) = ∫₀ˣ sin(πt²/2) dt (fase 28A; la normalización de Abramowitz y Stegun 7.3.1–7.3.2 y
 * de mpmath). Son impares y tienden a ½ cuando x → ∞.
 *
 * - |x| < 1,5: sus series de potencias, C = Σ (−1)ᵏ (π/2)²ᵏ x⁴ᵏ⁺¹/((2k)!(4k + 1)) y S = Σ (−1)ᵏ (π/2)²ᵏ⁺¹ x⁴ᵏ⁺³/((2k + 1)!(4k + 3)).
 * - |x| ≥ 1,5: la fracción continua de erfc en el argumento complejo (1 − i)·√π·x/2, evaluada con el método de Lentz modificado (Numerical
 *   Recipes, 3.ª ed., §6.8.1).
 * - La fase πx²/2 se reduce SIN perder cifras con x grande: x² se calcula en doble-doble (producto exacto de Dekker) y se reduce módulo 4 antes de
 *   multiplicar por π/2; si no, con x = 10⁵ el error de redondeo de x² (≈ 10⁻⁶) se comería las cifras de C − ½.
 */
object Fresnel {
    private const val EPS = 1e-16
    private const val UMBRAL_SERIE = 1.5
    private const val MAX_ITER = 300

    fun c(x: Double): Double = calcular(x)[0]

    fun s(x: Double): Double = calcular(x)[1]

    /** [C(x), S(x)]. */
    fun calcular(x: Double): DoubleArray {
        if (x.isNaN()) return doubleArrayOf(Double.NaN, Double.NaN)
        val ax = abs(x)
        val signo = if (x < 0) -1.0 else 1.0
        if (ax.isInfinite() || ax > 1e150) return doubleArrayOf(0.5 * signo, 0.5 * signo) // la corrección, 1/(πx), es < 10⁻¹⁵⁰
        val r = if (ax < UMBRAL_SERIE) serie(ax) else fraccion(ax)
        return doubleArrayOf(signo * r[0], signo * r[1])
    }

    /** Términos t_m = x·(πx²/2)ᵐ/(m!(2m + 1)): los pares van a C y los impares a S, con signo alterno dentro de cada una. */
    private fun serie(x: Double): DoubleArray {
        val factor = PI / 2 * x * x
        var termino = x
        var c = x
        var s = 0.0
        var m = 0
        var listaC = false
        var listaS = false
        while (m < MAX_ITER) {
            m++
            termino *= factor / m
            val t = termino / (2 * m + 1)
            val signo = if ((m / 2) % 2 == 0) 1.0 else -1.0
            if (m % 2 == 0) {
                c += signo * t
                listaC = t <= 1e-2 * EPS * abs(c)
            } else {
                s += signo * t
                listaS = t <= 1e-2 * EPS * abs(s)
            }
            if (listaC && listaS && m > factor) break // a partir de m > πx²/2 los términos solo decrecen
        }
        return doubleArrayOf(c, s)
    }

    private fun fraccion(x: Double): DoubleArray {
        // b₁ = 1 − iπx², bₖ = bₖ₋₁ + 4, aₖ = −n(n + 1) con n = 2k − 3
        val h = FraccionCompleja.evaluar(1.0, -PI * x * x, 4.0) { k -> -((2 * k - 3.0) * (2 * k - 2.0)) }
        var hRe = h[0]
        var hIm = h[1]
        // h = h·(x − ix)
        val hr = hRe * x + hIm * x
        hIm = hIm * x - hRe * x
        hRe = hr
        // e^(iπx²/2) con la fase reducida
        val (co, si) = fase(x)
        // cs = (½ + ½i)·(1 − e^(iφ)·h)
        val pRe = 1 - (co * hRe - si * hIm)
        val pIm = -(co * hIm + si * hRe)
        return doubleArrayOf(0.5 * (pRe - pIm), 0.5 * (pRe + pIm))
    }

    /** cos y sin de πx²/2, con x² en doble-doble reducido módulo 4 (el periodo de cos(πt/2) en t). */
    internal fun fase(x: Double): Pair<Double, Double> {
        val alto = x * x
        val bajo = DobleDoble.errorProducto(x, x, alto)
        var t = (alto % 4.0) + bajo // alto % 4 es exacto
        t %= 4.0
        if (t < 0) t += 4.0
        // t = q + f con q entero (cuadrante) y |f| ≤ ½: φ = πq/2 + πf/2
        val q = Math.rint(t)
        val f = t - q
        val c = cos(PI / 2 * f)
        val s = sin(PI / 2 * f)
        return when (((q.toInt() % 4) + 4) % 4) {
            0 -> c to s
            1 -> -s to c
            2 -> -c to -s
            else -> s to -c
        }
    }
}
