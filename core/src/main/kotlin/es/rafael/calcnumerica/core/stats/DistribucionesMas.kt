package es.rafael.calcnumerica.core.stats

import es.rafael.calcnumerica.core.plataforma.toDouble
import java.lang.Math
import es.rafael.calcnumerica.core.interp.DistribucionT
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.expm1
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.ln1p
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * Una distribución univariante con sus parámetros ya fijados (fase 21K). [densidad] es f(x) en las continuas y P(X = x) en las discretas;
 * [supervivencia] es P(X > x) calculada APARTE (sin el 1 − F que perdería la cola); [cuantil] es el x con F(x) = p en las continuas y el menor
 * entero k con F(k) ≥ p en las discretas, para 0 < p < 1. Un parámetro fuera de dominio se rechaza al crearla (`motivoParametros`).
 */
interface Distribucion {
    val discreta: Boolean
    fun densidad(x: Double): Double
    fun cdf(x: Double): Double
    fun supervivencia(x: Double): Double
    fun cuantil(p: Double): Double
    val media: Double?
    val varianza: Double?
}

/**
 * Cuantiles por bisección hasta el último bit sobre g(x) = F(x) − p, o (1 − p) − S(x) si p > ½ (1 − p es exacto y la cola superior no pierde
 * cifras), con un encierro que se amplía por duplicación desde [inicio] (Press et al., *Numerical Recipes*, §6.14: para las distribuciones sin
 * inversa cerrada). [minimo] es el extremo inferior del soporte (−∞ si no lo hay).
 */
internal object Cuantiles {
    /** 64ε, la holgura de los cuantiles discretos. */
    const val HOLGURA = 64 * 2.220446049250313E-16

    fun continuo(d: Distribucion, p: Double, inicio: Double, minimo: Double, maximo: Double = Double.POSITIVE_INFINITY): Double {
        val arriba = p > 0.5
        val q = if (arriba) 1.0 - p else p
        fun g(x: Double) = if (arriba) q - d.supervivencia(x) else d.cdf(x) - q
        var hi = max(inicio, if (minimo.isFinite()) minimo + 1e-300 else inicio)
        var paso = max(abs(inicio), 1.0)
        while (g(hi) < 0 && hi < maximo) { hi = min(maximo, hi + paso); paso *= 2 }
        var lo: Double
        if (minimo == 0.0) {
            lo = hi
            while (lo > 1e-300 && g(lo) > 0) lo /= 2
            if (g(lo) > 0) lo = 0.0
        } else {
            lo = hi - 1.0
            paso = max(abs(hi), 1.0)
            while (lo > minimo && g(lo) > 0) { lo = max(minimo, lo - paso); paso *= 2 }
        }
        repeat(3000) {
            val mid = 0.5 * (lo + hi)
            if (mid <= lo || mid >= hi) return if (abs(g(lo)) < abs(g(hi))) lo else hi
            if (g(mid) < 0) lo = mid else hi = mid
        }
        return 0.5 * (lo + hi)
    }

    /**
     * El menor entero k ≥ [minimo] con F(k) ≥ p (comparando con la cola superior si p > ½), con la holgura de 64ε de R (`qbinom`…): si F(k) = p
     * exactamente en matemáticas, el redondeo de F no debe empujar el cuantil al entero siguiente.
     */
    fun discreto(d: Distribucion, p: Double, inicio: Double, minimo: Long, maximo: Long = Long.MAX_VALUE / 4): Double {
        val arriba = p > 0.5
        val q = 1.0 - p
        fun basta(k: Long) = if (arriba) d.supervivencia(k.toDouble()) <= q * (1 + HOLGURA) else d.cdf(k.toDouble()) >= p * (1 - HOLGURA)
        var hi = max(minimo, min(maximo, floor(inicio).toLong()))
        var paso = max(1L, hi / 2)
        while (!basta(hi) && hi < maximo) { hi = min(maximo, hi + paso); paso *= 2 }
        var lo = minimo - 1
        while (hi - lo > 1) {
            val m = lo + (hi - lo) / 2
            if (basta(m)) hi = m else lo = m
        }
        return hi.toDouble()
    }
}

/** ln B(a, b) = ln Γ(a) + ln Γ(b) − ln Γ(a + b). */
internal fun lnBeta(a: Double, b: Double): Double = FuncionesGamma.lnGamma(a) + FuncionesGamma.lnGamma(b) - FuncionesGamma.lnGamma(a + b)

/** Uniforme continua en [a, b]. */
class Uniforme(val a: Double, val b: Double) : Distribucion {
    override val discreta = false
    override fun densidad(x: Double) = if (x in a..b) 1.0 / (b - a) else 0.0
    override fun cdf(x: Double) = if (x <= a) 0.0 else if (x >= b) 1.0 else (x - a) / (b - a)
    override fun supervivencia(x: Double) = if (x <= a) 1.0 else if (x >= b) 0.0 else (b - x) / (b - a)
    override fun cuantil(p: Double) = if (p <= 0.5) a + p * (b - a) else b - (1.0 - p) * (b - a)
    override val media get() = 0.5 * (a + b)
    override val varianza get() = (b - a) * (b - a) / 12
}

/** Exponencial de tasa λ: F(x) = 1 − e^(−λx) con `expm1`, S(x) = e^(−λx); cuantil −ln(1 − p)/λ con `log1p`. */
class Exponencial(val lambda: Double) : Distribucion {
    override val discreta = false
    override fun densidad(x: Double) = if (x < 0) 0.0 else lambda * exp(-lambda * x)
    override fun cdf(x: Double) = if (x <= 0) 0.0 else -expm1(-lambda * x)
    override fun supervivencia(x: Double) = if (x <= 0) 1.0 else exp(-lambda * x)
    override fun cuantil(p: Double) = -ln1p(-p) / lambda
    override val media get() = 1 / lambda
    override val varianza get() = 1 / (lambda * lambda)
}

/** Gamma de forma k y escala θ: F(x) = P(k, x/θ), S(x) = Q(k, x/θ) con la gamma incompleta de la 17C. */
class GammaD(val k: Double, val theta: Double) : Distribucion {
    override val discreta = false
    override fun densidad(x: Double): Double = when {
        x < 0 -> 0.0
        x == 0.0 -> if (k < 1) Double.POSITIVE_INFINITY else if (k == 1.0) 1 / theta else 0.0
        else -> exp((k - 1) * ln(x) - x / theta - FuncionesGamma.lnGamma(k) - k * ln(theta))
    }
    override fun cdf(x: Double) = if (x <= 0) 0.0 else FuncionesGamma.p(k, x / theta)
    override fun supervivencia(x: Double) = if (x <= 0) 1.0 else FuncionesGamma.q(k, x / theta)
    override fun cuantil(p: Double) = Cuantiles.continuo(this, p, k * theta, 0.0)
    override val media get() = k * theta
    override val varianza get() = k * theta * theta
}

/** Beta(α, β) en [0, 1]: F(x) = I_x(α, β), S(x) = I_{1−x}(β, α) (fracción continua de Lentz de la 9B). */
class BetaD(val alfa: Double, val beta: Double) : Distribucion {
    override val discreta = false
    override fun densidad(x: Double): Double = when {
        x < 0 || x > 1 -> 0.0
        x == 0.0 -> if (alfa < 1) Double.POSITIVE_INFINITY else if (alfa == 1.0) beta else 0.0
        x == 1.0 -> if (beta < 1) Double.POSITIVE_INFINITY else if (beta == 1.0) alfa else 0.0
        else -> exp((alfa - 1) * ln(x) + (beta - 1) * ln1p(-x) - lnBeta(alfa, beta))
    }
    override fun cdf(x: Double) = if (x <= 0) 0.0 else if (x >= 1) 1.0 else DistribucionT.betaRegularizada(x, 1.0 - x, alfa, beta)
    override fun supervivencia(x: Double) = if (x <= 0) 1.0 else if (x >= 1) 0.0 else DistribucionT.betaRegularizada(1.0 - x, x, beta, alfa)
    override fun cuantil(p: Double) = Cuantiles.continuo(this, p, alfa / (alfa + beta), 0.0, 1.0)
    override val media get() = alfa / (alfa + beta)
    override val varianza get() = alfa * beta / ((alfa + beta) * (alfa + beta) * (alfa + beta + 1))
}

/** F de Snedecor con (d₁, d₂) grados de libertad, por la beta incompleta en el lado de cada cola (Abramowitz y Stegun 26.6.2). */
class FSnedecor(val d1: Double, val d2: Double) : Distribucion {
    override val discreta = false
    override fun densidad(x: Double): Double = when {
        x < 0 -> 0.0
        x == 0.0 -> if (d1 < 2) Double.POSITIVE_INFINITY else if (d1 == 2.0) 1.0 else 0.0
        else -> exp(0.5 * (d1 * ln(d1 * x) + d2 * ln(d2) - (d1 + d2) * ln(d1 * x + d2)) - ln(x) - lnBeta(d1 / 2, d2 / 2))
    }
    override fun cdf(x: Double): Double {
        if (x <= 0) return 0.0
        val den = d1 * x + d2
        return DistribucionT.betaRegularizada(d1 * x / den, d2 / den, d1 / 2, d2 / 2)
    }
    override fun supervivencia(x: Double) = DistribucionF.cola(x, d1, d2)
    override fun cuantil(p: Double) = Cuantiles.continuo(this, p, 1.0, 0.0)
    override val media get() = if (d2 > 2) d2 / (d2 - 2) else null
    override val varianza get() = if (d2 > 4) 2 * d2 * d2 * (d1 + d2 - 2) / (d1 * (d2 - 2) * (d2 - 2) * (d2 - 4)) else null
}

/** Lognormal: ln X ~ N(μ, σ). */
class LogNormal(val mu: Double, val sigma: Double) : Distribucion {
    override val discreta = false
    override fun densidad(x: Double) = if (x <= 0) 0.0 else Normal.densidad(ln(x), mu, sigma) / x
    override fun cdf(x: Double) = if (x <= 0) 0.0 else Normal.cdf(ln(x), mu, sigma)
    override fun supervivencia(x: Double) = if (x <= 0) 1.0 else Normal.supervivencia(ln(x), mu, sigma)
    override fun cuantil(p: Double) = exp(Normal.cuantil(p, mu, sigma))
    override val media get() = exp(mu + sigma * sigma / 2)
    override val varianza get() = expm1(sigma * sigma) * exp(2 * mu + sigma * sigma)
}

/** Weibull de forma k y escala λ: F(x) = 1 − e^(−(x/λ)^k); cuantil λ·(−ln(1 − p))^(1/k). */
class Weibull(val k: Double, val lambda: Double) : Distribucion {
    override val discreta = false
    override fun densidad(x: Double): Double = when {
        x < 0 -> 0.0
        x == 0.0 -> if (k < 1) Double.POSITIVE_INFINITY else if (k == 1.0) 1 / lambda else 0.0
        else -> { val z = x / lambda; k / lambda * z.pow(k - 1) * exp(-z.pow(k)) }
    }
    override fun cdf(x: Double) = if (x <= 0) 0.0 else -expm1(-(x / lambda).pow(k))
    override fun supervivencia(x: Double) = if (x <= 0) 1.0 else exp(-(x / lambda).pow(k))
    override fun cuantil(p: Double) = lambda * (-ln1p(-p)).pow(1 / k)
    override val media get() = lambda * exp(FuncionesGamma.lnGamma(1 + 1 / k))
    override val varianza get() = lambda * lambda * (exp(FuncionesGamma.lnGamma(1 + 2 / k)) - exp(2 * FuncionesGamma.lnGamma(1 + 1 / k)))
}

/** Geométrica: el número de FRACASOS antes del primer éxito (k = 0, 1, 2…), P(X = k) = p(1 − p)^k. */
class Geometrica(val p: Double) : Distribucion {
    override val discreta = true
    override fun densidad(x: Double) = if (x < 0) 0.0 else if (p == 1.0) (if (x == 0.0) 1.0 else 0.0) else p * exp(x * ln1p(-p))
    override fun cdf(x: Double) = if (x < 0) 0.0 else if (p == 1.0) 1.0 else -expm1((floor(x) + 1) * ln1p(-p))
    override fun supervivencia(x: Double) = if (x < 0) 1.0 else if (p == 1.0) 0.0 else exp((floor(x) + 1) * ln1p(-p))
    override fun cuantil(p: Double): Double {
        if (this.p == 1.0) return 0.0
        // F(k) ≥ q ⟺ k ≥ ln(1 − q)/ln(1 − p) − 1: el entero de arriba, y se corrige el redondeo con F
        val k0 = max(0.0, ceil(ln1p(-p) / ln1p(-this.p) - 1))
        return Cuantiles.discreto(this, p, max(0.0, k0 - 2), 0)
    }
    override val media get() = (1 - p) / p
    override val varianza get() = (1 - p) / (p * p)
}

/**
 * Hipergeométrica: éxitos en [n] extracciones sin reemplazo de una población de [total] con [exitos] éxitos. Las probabilidades se calculan en la
 * moda (con los logaritmos de los números combinatorios sumados término a término) y desde ella con el cociente de términos consecutivos, así no
 * se desbordan ni pierden cifras; F y S suman cada una por su lado del soporte.
 */
class Hipergeometrica(val total: Long, val exitos: Long, val n: Long) : Distribucion {
    override val discreta = true
    private val lo = max(0L, n + exitos - total)
    private val hi = min(n, exitos)
    private val pmf: DoubleArray by lazy {
        val tam = (hi - lo + 1).toInt()
        val r = DoubleArray(tam)
        val moda = (((n + 1).toDouble() * (exitos + 1) / (total + 2)).toLong()).coerceIn(lo, hi)
        val im = (moda - lo).toInt()
        r[im] = exp(lnC(exitos, moda) + lnC(total - exitos, n - moda) - lnC(total, n))
        for (i in im until tam - 1) {
            val k = (lo + i).toDouble()
            r[i + 1] = r[i] * ((exitos - k) * (n - k)) / ((k + 1) * (total - exitos - n + k + 1))
        }
        for (i in im downTo 1) {
            val k = (lo + i).toDouble() // de k a k − 1
            r[i - 1] = r[i] * (k * (total - exitos - n + k)) / ((exitos - k + 1) * (n - k + 1))
        }
        r
    }

    private fun lnC(a: Long, b: Long): Double {
        val m = min(b, a - b)
        if (m <= 0) return 0.0
        if (m > 2_000_000) return FuncionesGamma.lnGamma(a + 1.0) - FuncionesGamma.lnGamma(b + 1.0) - FuncionesGamma.lnGamma(a - b + 1.0)
        var s = 0.0
        for (i in 1..m) s += ln((a - m + i).toDouble() / i)
        return s
    }

    override fun densidad(x: Double): Double { val k = x.toLong(); return if (x != floor(x) || k < lo || k > hi) 0.0 else pmf[(k - lo).toInt()] }
    override fun cdf(x: Double): Double {
        val k = floor(x).toLong()
        if (k < lo) return 0.0
        if (k >= hi) return 1.0
        return min(1.0, Descriptiva.sumaNeumaier(pmf.copyOfRange(0, (k - lo + 1).toInt())))
    }
    override fun supervivencia(x: Double): Double {
        val k = floor(x).toLong()
        if (k < lo) return 1.0
        if (k >= hi) return 0.0
        return min(1.0, Descriptiva.sumaNeumaier(pmf.copyOfRange((k - lo + 1).toInt(), pmf.size)))
    }
    override fun cuantil(p: Double) = Cuantiles.discreto(this, p, lo.toDouble(), lo, hi)
    override val media get() = n.toDouble() * exitos / total
    override val varianza get() = if (total <= 1) 0.0 else n.toDouble() * exitos / total * (total - exitos) / total * (total - n) / (total - 1)

    companion object {
        /** Tamaño máximo del soporte (min(n, éxitos) + 1): las probabilidades se guardan todas. */
        const val MAX_SOPORTE = 200_000L
    }
}

/** Binomial negativa: FRACASOS antes del r-ésimo éxito (r > 0 real). F(k) = I_p(r, k + 1), S(k) = I_{1−p}(k + 1, r). */
class BinomialNegativa(val r: Double, val p: Double) : Distribucion {
    override val discreta = true
    override fun densidad(x: Double): Double {
        if (x < 0 || x != floor(x)) return 0.0
        if (p == 1.0) return if (x == 0.0) 1.0 else 0.0
        return exp(FuncionesGamma.lnGamma(x + r) - FuncionesGamma.lnGamma(x + 1) - FuncionesGamma.lnGamma(r) + r * ln(p) + x * ln1p(-p))
    }
    override fun cdf(x: Double): Double {
        if (x < 0) return 0.0
        if (p == 1.0) return 1.0
        val k = floor(x)
        // con pocos términos, la suma directa (P(0) = pʳ y el cociente de términos) es más precisa que la fracción continua
        if (k <= SUMA_DIRECTA) return min(1.0, sumaHasta(k.toInt()))
        return DistribucionT.betaRegularizada(p, 1.0 - p, r, k + 1)
    }
    override fun supervivencia(x: Double): Double {
        if (x < 0) return 1.0
        if (p == 1.0) return 0.0
        val k = floor(x)
        if (k <= SUMA_DIRECTA) { val f = sumaHasta(k.toInt()); if (f <= 0.5) return 1.0 - f }
        return DistribucionT.betaRegularizada(1.0 - p, p, k + 1, r)
    }

    /** P(X ≤ k) = Σ P(j) con P(0) = pʳ y P(j + 1) = P(j)·(j + r)/(j + 1)·(1 − p), sumada con compensación. */
    private fun sumaHasta(k: Int): Double {
        val t = DoubleArray(k + 1)
        t[0] = exp(r * ln(p))
        val q = 1.0 - p
        for (j in 0 until k) t[j + 1] = t[j] * (j + r) / (j + 1) * q
        return Descriptiva.sumaNeumaier(t)
    }

    private companion object { const val SUMA_DIRECTA = 2000.0 }
    override fun cuantil(p: Double) = Cuantiles.discreto(this, p, max(0.0, media - 3 * sqrt(varianza)), 0)
    override val media get() = r * (1 - p) / p
    override val varianza get() = r * (1 - p) / (p * p)
}

/** Las cinco de la 17C con la misma interfaz (sus algoritmos no cambian). */
internal class NormalD(val mu: Double, val sigma: Double) : Distribucion {
    override val discreta = false
    override fun densidad(x: Double) = Normal.densidad(x, mu, sigma)
    override fun cdf(x: Double) = Normal.cdf(x, mu, sigma)
    override fun supervivencia(x: Double) = Normal.supervivencia(x, mu, sigma)
    override fun cuantil(p: Double) = Normal.cuantil(p, mu, sigma)
    override val media get() = mu
    override val varianza get() = sigma * sigma
}

internal class TD(val nu: Double) : Distribucion {
    override val discreta = false
    /** Con el ln Γ exacto de los enteros y semienteros (ν entero: el caso habitual), un ulp más fino que el de Lanczos. */
    override fun densidad(x: Double) =
        exp(FuncionesGamma.lnGamma((nu + 1) / 2) - FuncionesGamma.lnGamma(nu / 2) - 0.5 * ln(nu * Math.PI) - (nu + 1) / 2 * ln1p(x * x / nu))
    override fun cdf(x: Double): Double { val c = DistribucionT.cola(abs(x), nu); return if (x < 0) c else 1 - c }
    override fun supervivencia(x: Double): Double { val c = DistribucionT.cola(abs(x), nu); return if (x > 0) c else 1 - c }
    override fun cuantil(p: Double) = DistribucionT.cuantil(p, nu)
    override val media get() = if (nu > 1) 0.0 else null
    override val varianza get() = if (nu > 2) nu / (nu - 2) else null
}

internal class Chi2D(val k: Double) : Distribucion {
    override val discreta = false
    override fun densidad(x: Double) = ChiCuadrado.densidad(x, k)
    override fun cdf(x: Double) = ChiCuadrado.cdf(x, k)
    override fun supervivencia(x: Double) = ChiCuadrado.supervivencia(x, k)
    override fun cuantil(p: Double) = ChiCuadrado.cuantil(p, k)
    override val media get() = k
    override val varianza get() = 2 * k
}

internal class BinomialD(val n: Int, val p: Double) : Distribucion {
    override val discreta = true
    override fun densidad(x: Double) = if (x != floor(x)) 0.0 else Binomial.probabilidad(x.toInt(), n, p)
    override fun cdf(x: Double) = Binomial.cdf(floor(x).toInt(), n, p)
    override fun supervivencia(x: Double) = 1.0 - Binomial.cdf(floor(x).toInt(), n, p)
    override fun cuantil(p: Double) = Binomial.cuantil(p, n, this.p).toDouble()
    override val media get() = Binomial.media(n, p)
    override val varianza get() = Binomial.varianza(n, p)
}

internal class PoissonD(val lambda: Double) : Distribucion {
    override val discreta = true
    override fun densidad(x: Double) = if (x != floor(x)) 0.0 else Poisson.probabilidad(x.toInt(), lambda)
    override fun cdf(x: Double) = Poisson.cdf(floor(x).toInt(), lambda)
    override fun supervivencia(x: Double): Double { val k = floor(x).toInt(); return if (k < 0) 1.0 else FuncionesGamma.p(k + 1.0, lambda) }
    override fun cuantil(p: Double) = Poisson.cuantil(p, lambda).toDouble()
    override val media get() = lambda
    override val varianza get() = lambda
}
