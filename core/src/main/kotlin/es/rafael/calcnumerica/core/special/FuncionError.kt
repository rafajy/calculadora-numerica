package es.rafael.calcnumerica.core.special

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.sqrt

/**
 * Función error y su complementaria (fase 19D), sin cancelación en la cola:
 * - |x| < 1,25: la serie de términos positivos erf x = (2/√π)·e^(−x²)·Σ 2ⁿx^(2n+1)/(1·3···(2n+1)) (Abramowitz y Stegun 7.1.6), y erfc = 1 − erf
 *   (erf ≤ 0,93 ahí: se pierde como mucho una cifra);
 * - |x| ≥ 1,25: erfc por la fracción continua de Laplace erfc x = e^(−x²)/√π · 1/(x + ½/(x + 1/(x + (3/2)/(x + …)))) (A&S 7.1.14) con el algoritmo de
 *   Lentz, y erf = 1 − erfc. El factor e^(−x²) se calcula como e^(−a²)·e^(−(x − a)(x + a)), con a = x truncado a 25 bits (a² es exacto), para que el
 *   redondeo de x² no cueste cifras cuando x² es grande (W. J. Cody, 1969).
 * - erfinv: Halley sobre erf(x) = y (|y| ≤ ½) o sobre erfc(x) = 1 − |y| (|y| > ½, donde 1 − |y| es exacto por Sterbenz).
 */
object FuncionError {
    private val DOS_ENTRE_RAIZ_PI = 2 / sqrt(PI)
    private val RAIZ_PI = sqrt(PI)
    private const val CORTE = 1.25
    private const val EPS = 2.220446049250313e-16

    fun erf(x: Double): Double = when {
        x.isNaN() -> Double.NaN
        abs(x) < CORTE -> serie(x)
        x > 0 -> 1 - erfcCola(x)
        else -> erfcCola(-x) - 1
    }

    fun erfc(x: Double): Double = when {
        x.isNaN() -> Double.NaN
        abs(x) < CORTE -> 1 - serie(x)
        x > 0 -> erfcCola(x)
        else -> 2 - erfcCola(-x)
    }

    /** e^(−x²) sin perder cifras por el redondeo de x². */
    internal fun expMenosCuadrado(x: Double): Double {
        val a = Double.fromBits(x.toRawBits() and (-1L shl 28))
        return exp(-a * a) * exp(-(x - a) * (x + a))
    }

    private fun serie(x: Double): Double {
        val x2 = x * x
        var termino = x
        var suma = x
        var k = 0
        while (true) {
            k++
            termino *= 2 * x2 / (2 * k + 1)
            suma += termino
            if (abs(termino) <= 1e-17 * abs(suma) || k > 200) break
        }
        return DOS_ENTRE_RAIZ_PI * expMenosCuadrado(x) * suma
    }

    /** erfc(x) para x ≥ 1,25. Por encima de 27,3 el resultado es menor que el menor double positivo. */
    private fun erfcCola(x: Double): Double {
        if (x > 27.3) return 0.0
        // f = x + (1/2)/(x + (2/2)/(x + (3/2)/(x + …))), por Lentz
        val diminuto = 1e-300
        var f = x
        var c = x
        var d = 0.0
        for (n in 1..5000) {
            val a = n * 0.5
            d = x + a * d
            if (d == 0.0) d = diminuto
            c = x + a / c
            if (c == 0.0) c = diminuto
            d = 1 / d
            val delta = c * d
            f *= delta
            if (abs(delta - 1) <= EPS) break
        }
        return expMenosCuadrado(x) / (RAIZ_PI * f)
    }

    /** erf⁻¹(y) en (−1, 1); NaN fuera (y en ±1, donde vale ±∞). */
    fun erfinv(y: Double): Double {
        if (y.isNaN() || abs(y) >= 1) return Double.NaN
        if (y == 0.0) return y
        val a = abs(y)
        val x = if (a <= 0.5) inversaCentral(a) else inversaCola(1 - a)
        return if (y < 0) -x else x
    }

    /** Halley sobre erf(x) − a, desde la serie erfinv(a) ≈ (√π/2)·a·(1 + πa²/12 + 7π²a⁴/480). */
    private fun inversaCentral(a: Double): Double {
        val u = a * RAIZ_PI / 2
        var x = u * (1 + PI * a * a / 12 + 7 * PI * PI * a * a * a * a / 480)
        repeat(20) {
            val t = (erf(x) - a) / (DOS_ENTRE_RAIZ_PI * expMenosCuadrado(x))
            val paso = t / (1 + x * t)
            x -= paso
            if (abs(paso) <= 2 * EPS * x) return x
        }
        return x
    }

    /** Halley sobre erfc(x) − q (q = 1 − a ∈ [1,1e-16; ½)), desde x² ≈ −ln(q·√π·x). */
    private fun inversaCola(q: Double): Double {
        var x = sqrt(-ln(q))
        repeat(2) { x = sqrt(-ln(q * RAIZ_PI * x)) }
        repeat(30) {
            // g = erfc(x) − q, g′ = −(2/√π)e^(−x²), g″ = −2x·g′: el paso de Halley es (g/g′)/(1 + x·g/g′)
            val t = (erfc(x) - q) / (-DOS_ENTRE_RAIZ_PI * expMenosCuadrado(x))
            val paso = t / (1 + x * t)
            x -= paso
            if (abs(paso) <= 2 * EPS * x) return x
        }
        return x
    }
}
