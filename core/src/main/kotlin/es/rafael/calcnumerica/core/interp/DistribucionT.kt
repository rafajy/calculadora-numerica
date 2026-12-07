package es.rafael.calcnumerica.core.interp

import java.lang.Math
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.ln1p
import kotlin.math.sqrt

/**
 * **Distribución t de Student** con ν > 0 grados de libertad (real, no hace falta que sea entero): la función de distribución por la beta
 * incompleta regularizada, P(T > t) = ½·I_{ν/(ν+t²)}(ν/2, ½) (Abramowitz y Stegun, 26.7.1 y 26.5.27), con la fracción continua de Lentz
 * (Press et al., *Numerical Recipes*, §6.4) y el logaritmo de Γ de Lanczos; el cuantil, resolviendo la COLA (sin la cancelación de 1 − p)
 * con Newton protegido por bisección. Precisión ≈ 1e-13 relativa; contrastada con mpmath (`tools/referencia/regresion.py`).
 */
object DistribucionT {
    private const val EPS = 2.220446049250313E-16

    /** P(T ≤ t). */
    fun cdf(t: Double, nu: Double): Double {
        require(nu > 0 && nu.isFinite()) { "los grados de libertad deben ser positivos" }
        require(!t.isNaN()) { "t no puede ser NaN" }
        if (t == 0.0) return 0.5
        val c = cola(abs(t), nu)
        return if (t > 0) 1.0 - c else c
    }

    /** El t con P(T ≤ t) = [p], 0 < p < 1. */
    fun cuantil(p: Double, nu: Double): Double {
        require(nu > 0 && nu.isFinite()) { "los grados de libertad deben ser positivos" }
        require(p > 0.0 && p < 1.0) { "la probabilidad debe estar en (0, 1)" }
        if (p == 0.5) return 0.0
        // la cola q = P(T > t) del lado del cuantil: 1 − p es exacto para p ≥ ½ (lema de Sterbenz)
        val q = if (p > 0.5) 1.0 - p else p
        val t = colaInversa(q, nu)
        return if (p > 0.5) t else -t
    }

    /** P(T > t) para t ≥ 0: ½·I_x(ν/2, ½) con x = ν/(ν + t²); para t pequeño, ½·(1 − I_{1−x}(½, ν/2)) con 1 − x = t²/(ν + t²) sin cancelación. */
    internal fun cola(t: Double, nu: Double): Double {
        if (t.isInfinite()) return 0.0
        val t2 = t * t
        val x = nu / (nu + t2)
        val unoMenosX = t2 / (nu + t2)
        return 0.5 * betaRegularizada(x, unoMenosX, nu / 2, 0.5)
    }

    /** La densidad f(t). */
    internal fun densidad(t: Double, nu: Double): Double =
        exp(lnGamma((nu + 1) / 2) - lnGamma(nu / 2) - 0.5 * ln(nu * Math.PI) - (nu + 1) / 2 * ln1p(t * t / nu))

    /** El t ≥ 0 con P(T > t) = q (0 < q < ½): encierro por duplicación y Newton protegido por bisección (geométrica si el encierro es grande). */
    private fun colaInversa(q: Double, nu: Double): Double {
        var lo = 0.0
        var hi = 1.0
        while (cola(hi, nu) > q) {
            lo = hi
            hi *= 2
            if (hi > 1e300) return hi
        }
        var t = 0.5 * (lo + hi)
        repeat(400) {
            val f = cola(t, nu) - q // decreciente en t
            if (f == 0.0) return t
            if (f > 0) lo = t else hi = t
            val d = densidad(t, nu)
            var nuevo = if (d > 0) t + f / d else Double.NaN // cola′ = −densidad
            if (!(nuevo > lo && nuevo < hi)) nuevo = if (lo > 0 && hi / lo > 4) sqrt(lo * hi) else 0.5 * (lo + hi)
            if (abs(nuevo - t) <= 2 * EPS * nuevo || hi - lo <= 2 * EPS * hi) return nuevo
            t = nuevo
        }
        return t
    }

    /** I_x(a, b) (con 1 − x dado aparte para no perder dígitos), por la fracción continua en el lado en que converge rápido. */
    internal fun betaRegularizada(x: Double, unoMenosX: Double, a: Double, b: Double): Double {
        if (x <= 0.0) return 0.0
        if (unoMenosX <= 0.0) return 1.0
        val lnFrente = lnGammaFino(a + b) - lnGammaFino(a) - lnGammaFino(b) + a * ln(x) + b * ln(unoMenosX)
        return if (x < (a + 1) / (a + b + 2)) exp(lnFrente) * fraccionBeta(x, a, b) / a
        else 1.0 - exp(lnFrente) * fraccionBeta(unoMenosX, b, a) / b
    }

    /** Fracción continua de la beta incompleta por el método de Lentz modificado (Numerical Recipes, `betacf`). */
    private fun fraccionBeta(x: Double, a: Double, b: Double): Double {
        val diminuto = 1e-300
        val qab = a + b
        val qap = a + 1
        val qam = a - 1
        var c = 1.0
        var d = 1.0 - qab * x / qap
        if (abs(d) < diminuto) d = diminuto
        d = 1.0 / d
        var h = d
        for (m in 1..10_000) {
            val m2 = 2.0 * m
            var aa = m * (b - m) * x / ((qam + m2) * (a + m2))
            d = 1.0 + aa * d
            if (abs(d) < diminuto) d = diminuto
            c = 1.0 + aa / c
            if (abs(c) < diminuto) c = diminuto
            d = 1.0 / d
            h *= d * c
            aa = -(a + m) * (qab + m) * x / ((a + m2) * (qap + m2))
            d = 1.0 + aa * d
            if (abs(d) < diminuto) d = diminuto
            c = 1.0 + aa / c
            if (abs(c) < diminuto) c = diminuto
            d = 1.0 / d
            val delta = d * c
            h *= delta
            if (abs(delta - 1.0) <= EPS) return h
        }
        return h
    }

    /** (n − 1)! para n = 1…23: exactos en double. */
    private val FACTORIALES: DoubleArray = DoubleArray(23).also { f -> f[0] = 1.0; for (i in 1 until f.size) f[i] = f[i - 1] * i }

    /**
     * ln Γ(z) exacta (salvo el último redondeo del logaritmo) para los enteros 1…23 y los semienteros ½…22½, y la de Lanczos para los demás (fase 21K:
     * la usa la beta incompleta, así I_x(a, b) con a y b enteros o semienteros, los casos de la t, la F y la binomial negativa, gana unos ulp).
     */
    internal fun lnGammaFino(z: Double): Double {
        if (z == kotlin.math.floor(z) && z >= 1 && z <= 23) return ln(FACTORIALES[z.toInt() - 1])
        if (z - 0.5 == kotlin.math.floor(z - 0.5) && z >= 0.5 && z <= 22.5) {
            // Γ(k + ½) = √π·Π_{j=1..k}(j − ½)
            var g = 1.7724538509055160 // √π
            var j = 0.5
            while (j < z) { g *= j; j += 1.0 }
            return ln(g)
        }
        return lnGamma(z)
    }

    /** ln Γ(z), z > 0, por la aproximación de Lanczos (g = 7, 9 términos; error ≈ 1e-15) y la reflexión para z < ½. */
    internal fun lnGamma(z: Double): Double {
        if (z < 0.5) return ln(Math.PI / abs(kotlin.math.sin(Math.PI * z))) - lnGamma(1 - z)
        val g = 7.0
        val coef = doubleArrayOf(
            0.99999999999980993, 676.5203681218851, -1259.1392167224028, 771.32342877765313, -176.61502916214059,
            12.507343278686905, -0.13857109526572012, 9.9843695780195716e-6, 1.5056327351493116e-7,
        )
        val x = z - 1
        var s = coef[0]
        for (i in 1 until 9) s += coef[i] / (x + i)
        val t = x + g + 0.5
        return 0.5 * ln(2 * Math.PI) + (x + 0.5) * ln(t) - t + ln(s)
    }
}
