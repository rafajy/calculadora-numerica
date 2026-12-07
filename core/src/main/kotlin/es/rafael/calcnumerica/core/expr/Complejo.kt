package es.rafael.calcnumerica.core.expr

import java.lang.Math
import kotlin.math.abs
import kotlin.math.max

/** Número complejo `re + im·i` en doble precisión, para las funciones de [FuncionesComplejas]. Inmutable. */
internal class Cx(val re: Double, val im: Double) {
    override fun toString() = "($re, $im)"

    companion object {
        val UNO = Cx(1.0, 0.0)
    }
}

/**
 * Aritmética y funciones elementales complejas con la RAMA PRINCIPAL y las convenciones de Kahan/C99
 * («Branch cuts for complex elementary functions», 1987): un cero con signo en la parte imaginaria elige el
 * lado del corte (`+0` = lado superior). Un argumento real es un complejo con parte imaginaria `+0`.
 *
 * Las funciones devuelven el resultado IEEE crudo (pueden salir infinitos en desbordamiento); quien las usa
 * (el evaluador) lo convierte en error. Quien las llama debe haber descartado antes los polos
 * (división entre 0, `ln(0)`, `atanh(±1)`).
 *
 * Referencias:
 * - T. E. Hull, T. F. Fairgrieve, P. T. P. Tang, «Implementing the complex arcsine and arccosine functions
 *   using exception handling», ACM TOMS 23(3), 1997 (asin, acos).
 * - R. L. Smith, «Algorithm 116: complex division», CACM 5(8), 1962.
 * - P. Friedland, «Algorithm 312: absolute value and square root of a complex number», CACM 10(10), 1967.
 * - W. Kahan, «Branch cuts…», 1987 (atanh, ln, cortes).
 */
internal object FuncionesComplejas {
    private const val LN2 = 0.6931471805599453
    private const val GRANDE = 1e150
    private const val PEQUENO = 1e-150
    private const val A_CROSSOVER = 1.5
    private const val B_CROSSOVER = 0.6417
    private const val UMBRAL_ATANH = 1.29e-8 // √(3ε)/2: por debajo, atanh(z) = z con error < ε/2

    // ---------- aritmética ----------

    fun sumar(a: Cx, b: Cx) = Cx(a.re + b.re, a.im + b.im)
    fun restar(a: Cx, b: Cx) = Cx(a.re - b.re, a.im - b.im)
    fun negar(a: Cx) = Cx(-a.re, -a.im)
    fun conjugado(a: Cx) = Cx(a.re, -a.im)

    fun multiplicar(a: Cx, b: Cx) = Cx(a.re * b.re - a.im * b.im, a.re * b.im + a.im * b.re)

    /** Algoritmo de Smith: no desborda con magnitudes enormes. [b] no puede ser 0. */
    fun dividir(a: Cx, b: Cx): Cx {
        val c = b.re
        val d = b.im
        return if (abs(c) >= abs(d)) {
            val r = d / c
            val den = c + d * r
            Cx((a.re + a.im * r) / den, (a.im - a.re * r) / den)
        } else {
            val r = c / d
            val den = c * r + d
            Cx((a.re * r + a.im) / den, (a.im * r - a.re) / den)
        }
    }

    fun abs(z: Cx): Double = Math.hypot(z.re, z.im)

    /** Argumento principal en (−π, π]; con parte imaginaria −0 y real negativa da −π. */
    fun arg(z: Cx): Double = Math.atan2(z.im, z.re)

    // ---------- raíz, exponencial, logaritmo, potencia ----------

    /** Raíz principal (Re ≥ 0): sin cancelación, escalando para no desbordar ni perder por underflow. */
    fun sqrt(z: Cx): Cx {
        val x = z.re
        val y = z.im
        if (x == 0.0 && y == 0.0) return Cx(0.0, y)
        val m = max(abs(x), abs(y))
        val k = if (m > GRANDE || m < PEQUENO) (Math.getExponent(m) / 2) * 2 else 0
        val xs = if (k != 0) Math.scalb(x, -k) else x
        val ys = if (k != 0) Math.scalb(y, -k) else y
        val a = Math.hypot(xs, ys)
        val re: Double
        val im: Double
        if (xs >= 0.0) {
            val t = Math.sqrt((a + xs) / 2.0)
            re = t
            im = ys / (2.0 * t)
        } else {
            val t = Math.sqrt((a - xs) / 2.0)
            re = abs(ys) / (2.0 * t)
            im = Math.copySign(t, ys)
        }
        return if (k != 0) Cx(Math.scalb(re, k / 2), Math.scalb(im, k / 2)) else Cx(re, im)
    }

    /** e^z. Con parte imaginaria 0 conserva su signo (e^(1−0i) tiene parte imaginaria −0). */
    fun exp(z: Cx): Cx {
        val x = z.re
        val y = z.im
        if (y == 0.0) return Cx(Math.exp(x), y)
        if (x > 709.0) { // e^x desborda pero e^x·cos y podría no hacerlo: se reparte en dos mitades
            val h = Math.exp(x / 2.0)
            return Cx(h * Math.cos(y) * h, h * Math.sin(y) * h)
        }
        val e = Math.exp(x)
        return Cx(e * Math.cos(y), e * Math.sin(y))
    }

    /**
     * Logaritmo principal: ln|z| + i·arg z. La parte real usa log1p cerca de |z| = 1 (m ∈ [½, 2]), donde
     * ln|z| es un logaritmo de algo muy cercano a 1. [z] no puede ser 0.
     */
    fun ln(z: Cx): Cx {
        val ax = abs(z.re)
        val ay = abs(z.im)
        val m = max(ax, ay)
        val n = Math.min(ax, ay)
        val re = when {
            m == 0.0 -> Double.NEGATIVE_INFINITY
            m in 0.5..2.0 -> 0.5 * Math.log1p((m - 1.0) * (m + 1.0) + n * n)
            else -> {
                val r = n / m
                Math.log(m) + 0.5 * Math.log1p(r * r)
            }
        }
        return Cx(re, Math.atan2(z.im, z.re))
    }

    /** z^w con la rama principal: exp(w·ln z); exponentes enteros pequeños por multiplicación (exactos). */
    fun pow(z: Cx, w: Cx): Cx {
        if (w.im == 0.0) {
            val n = w.re
            if (n == 0.0) return Cx.UNO
            if (n == Math.rint(n) && abs(n) <= 1024.0) return potenciaEntera(z, n.toInt())
            if (n == 0.5) return sqrt(z)
        }
        if (z.re == 0.0 && z.im == 0.0) return Cx(0.0, 0.0)
        return exp(multiplicar(w, ln(z)))
    }

    private fun potenciaEntera(z: Cx, n: Int): Cx {
        var resultado = Cx.UNO
        var base = z
        var k = Math.abs(n)
        while (k > 0) {
            if (k and 1 == 1) resultado = multiplicar(resultado, base)
            k = k shr 1
            if (k > 0) base = multiplicar(base, base)
        }
        return if (n < 0) dividir(Cx.UNO, resultado) else resultado
    }

    // ---------- trigonométricas e hiperbólicas ----------

    fun sin(z: Cx) = Cx(Math.sin(z.re) * Math.cosh(z.im), Math.cos(z.re) * Math.sinh(z.im))
    fun cos(z: Cx) = Cx(Math.cos(z.re) * Math.cosh(z.im), -(Math.sin(z.re) * Math.sinh(z.im)))
    fun sinh(z: Cx) = Cx(Math.sinh(z.re) * Math.cos(z.im), Math.cosh(z.re) * Math.sin(z.im))
    fun cosh(z: Cx) = Cx(Math.cosh(z.re) * Math.cos(z.im), Math.sinh(z.re) * Math.sin(z.im))

    /** tan(x+iy) = [t(1−s²) + i·s(1+t²)] / (1 + t²s²), con t = tan x, s = tanh y (estable para |y| grande). */
    fun tan(z: Cx): Cx {
        val t = Math.tan(z.re)
        val s = Math.tanh(z.im)
        if (s == 0.0) return Cx(t, s)
        val ch = Math.cosh(z.im)
        val sech2 = 1.0 / (ch * ch)
        if (abs(t) > 1e100) return Cx(sech2 / (t * s * s), 1.0 / s)
        val d = 1.0 + t * t * s * s
        return Cx(t * sech2 / d, s * (1.0 + t * t) / d)
    }

    /** tanh z = −i·tan(iz). */
    fun tanh(z: Cx): Cx {
        val w = tan(Cx(-z.im, z.re))
        return Cx(w.im, -w.re)
    }

    // ---------- inversas ----------

    /** ln|z| de un z enorme sin desbordar: ln(2|z|) = ln 2 + ln m + ½·log1p((n/m)²). */
    private fun ln2Modulo(x: Double, y: Double): Double {
        val m = max(x, y)
        val n = Math.min(x, y)
        val r = n / m
        return LN2 + Math.log(m) + 0.5 * Math.log1p(r * r)
    }

    /** asin(x+iy) para x, y ≥ 0: (parte real ∈ [0, π/2], parte imaginaria ≥ 0). Hull, Fairgrieve y Tang. */
    private fun asinPositivo(x: Double, y: Double): Cx {
        if (x > GRANDE || y > GRANDE) return Cx(Math.atan2(x, y), ln2Modulo(x, y))
        if (x < PEQUENO && y < PEQUENO) return Cx(x, y)
        val r = Math.hypot(x + 1.0, y)
        val s = Math.hypot(x - 1.0, y)
        val a = (r + s) / 2.0
        val b = x / a
        val apx = a + x
        val re = if (b <= B_CROSSOVER) {
            Math.asin(b)
        } else if (x <= 1.0) {
            val d = 0.5 * apx * (y * y / (r + x + 1.0) + (s + (1.0 - x)))
            Math.atan(x / Math.sqrt(d))
        } else {
            val dp = 0.5 * (apx / (r + x + 1.0) + apx / (s + (x - 1.0)))
            Math.atan(x / (y * Math.sqrt(dp)))
        }
        return Cx(re, parteLogaritmica(x, y, r, s, a))
    }

    /** acos(x+iy) para x, y ≥ 0: (parte real ∈ [0, π/2], módulo de la parte imaginaria). */
    private fun acosPositivo(x: Double, y: Double): Cx {
        if (x > GRANDE || y > GRANDE) return Cx(Math.atan2(y, x), ln2Modulo(x, y))
        if (x < PEQUENO && y < PEQUENO) return Cx(Math.PI / 2.0 - x, y)
        val r = Math.hypot(x + 1.0, y)
        val s = Math.hypot(x - 1.0, y)
        val a = (r + s) / 2.0
        val b = x / a
        val apx = a + x
        val re = if (b <= B_CROSSOVER) {
            Math.acos(b)
        } else if (x <= 1.0) {
            val d = 0.5 * apx * (y * y / (r + x + 1.0) + (s + (1.0 - x)))
            Math.atan(Math.sqrt(d) / x)
        } else {
            val dp = 0.5 * (apx / (r + x + 1.0) + apx / (s + (x - 1.0)))
            Math.atan(y * Math.sqrt(dp) / x)
        }
        return Cx(re, parteLogaritmica(x, y, r, s, a))
    }

    /** ln(A + √(A²−1)), con A = (r+s)/2, sin cancelación cuando A está cerca de 1. */
    private fun parteLogaritmica(x: Double, y: Double, r: Double, s: Double, a: Double): Double {
        if (a <= A_CROSSOVER) {
            val am1 = if (x < 1.0) {
                0.5 * (y * y / (r + x + 1.0) + y * y / (s + (1.0 - x)))
            } else {
                0.5 * (y * y / (r + x + 1.0) + (s + (x - 1.0)))
            }
            return Math.log1p(am1 + Math.sqrt(am1 * (a + 1.0)))
        }
        return Math.log(a + Math.sqrt(a * a - 1.0))
    }

    /** asin z: la parte real hereda el signo de Re z; la imaginaria, el de Im z (incluido el cero con signo). */
    fun asin(z: Cx): Cx {
        val w = asinPositivo(abs(z.re), abs(z.im))
        return Cx(Math.copySign(w.re, z.re), Math.copySign(w.im, z.im))
    }

    /** acos z = π/2 − asin z, calculado directamente para no perder cifras. */
    fun acos(z: Cx): Cx {
        val w = acosPositivo(abs(z.re), abs(z.im))
        val re = if (z.re >= 0.0) w.re else Math.PI - w.re
        return Cx(re, -Math.copySign(w.im, z.im))
    }

    /** asinh z = −i·asin(iz). */
    fun asinh(z: Cx): Cx {
        val w = asin(Cx(-z.im, z.re))
        return Cx(w.im, -w.re)
    }

    /** acosh z = ±i·acos z con Re ≥ 0 (musl: según el signo de la parte imaginaria de acos z). */
    fun acosh(z: Cx): Cx {
        val w = acos(z)
        return if (w.im < 0.0 || (w.im == 0.0 && 1.0 / w.im < 0.0)) Cx(-w.im, w.re) else Cx(w.im, -w.re)
    }

    /** atanh z (Kahan / FreeBSD): Re = ¼·log1p(4x/((1−x)²+y²)), Im = ½·atan2(2y, (1−x)(1+x) − y²). */
    fun atanh(z: Cx): Cx {
        val x = z.re
        val y = z.im
        val ax = abs(x)
        val ay = abs(y)
        if (ax > GRANDE || ay > GRANDE) {
            val h = Math.hypot(x / 2.0, y / 2.0)
            return Cx(x / 4.0 / h / h, Math.copySign(Math.PI / 2.0, y))
        }
        if (ax < UMBRAL_ATANH && ay < UMBRAL_ATANH) return z
        val rx = 0.25 * Math.log1p(4.0 * ax / ((ax - 1.0) * (ax - 1.0) + ay * ay))
        val ry = when {
            ax == 1.0 -> Math.atan2(2.0, -ay) / 2.0
            ay < Math.ulp(1.0) -> Math.atan2(2.0 * ay, (1.0 - ax) * (1.0 + ax)) / 2.0
            else -> Math.atan2(2.0 * ay, (1.0 - ax) * (1.0 + ax) - ay * ay) / 2.0
        }
        return Cx(Math.copySign(rx, x), Math.copySign(ry, y))
    }

    /** atan z = −i·atanh(iz). */
    fun atan(z: Cx): Cx {
        val w = atanh(Cx(-z.im, z.re))
        return Cx(w.im, -w.re)
    }
}
