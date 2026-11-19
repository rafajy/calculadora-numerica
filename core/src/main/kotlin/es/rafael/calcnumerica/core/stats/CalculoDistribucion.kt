package es.rafael.calcnumerica.core.stats

import es.rafael.calcnumerica.core.common.Comprobacion
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Salida
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.interp.DistribucionT
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/** Las distribuciones del módulo Estadística (fase 17C; las diez últimas, fase 21K) y cuántos parámetros tienen. */
enum class TipoDistribucion(val discreta: Boolean, val numParametros: Int) {
    NORMAL(false, 2), T(false, 1), CHI2(false, 1), BINOMIAL(true, 2), POISSON(true, 1),
    UNIFORME(false, 2), EXPONENCIAL(false, 1), GAMMA(false, 2), BETA(false, 2), F(false, 2), LOGNORMAL(false, 2), WEIBULL(false, 2),
    GEOMETRICA(true, 1), HIPERGEOMETRICA(true, 3), BINOMIAL_NEGATIVA(true, 2);

    /** La distribución con estos parámetros (se supone que [CalculoDistribucion.motivoParametros] los dio por buenos). */
    fun crear(a: Double, b: Double = 0.0, c: Double = 0.0): Distribucion = when (this) {
        NORMAL -> NormalD(a, b)
        T -> TD(a)
        CHI2 -> Chi2D(a)
        BINOMIAL -> BinomialD(a.toInt(), b)
        POISSON -> PoissonD(a)
        UNIFORME -> Uniforme(a, b)
        EXPONENCIAL -> Exponencial(a)
        GAMMA -> GammaD(a, b)
        BETA -> BetaD(a, b)
        F -> FSnedecor(a, b)
        LOGNORMAL -> LogNormal(a, b)
        WEIBULL -> Weibull(a, b)
        GEOMETRICA -> Geometrica(a)
        HIPERGEOMETRICA -> Hipergeometrica(a.toLong(), b.toLong(), c.toLong())
        BINOMIAL_NEGATIVA -> BinomialNegativa(a, b)
    }
}

/** Probabilidades en [x] y cuantil de [p] (los que se hayan pedido), con la media y la varianza de la distribución. */
class EvaluacionDistribucion internal constructor(
    val x: Double?, val puntual: Double?, val acumulada: Double?, val supervivencia: Double?,
    val p: Double?, val cuantil: Double?, val media: Double?, val varianza: Double?, val discreta: Boolean,
) : ConSalidas {
    override fun salidas(): List<Salida> = listOfNotNull(
        acumulada?.let { Salida("P(X ≤ x)", Valor.Escalar(it)) },
        supervivencia?.let { Salida("P(X > x)", Valor.Escalar(it)) },
        puntual?.let { Salida(if (discreta) "P(X = x)" else "densidad f(x)", Valor.Escalar(it)) },
        cuantil?.let { Salida("cuantil de p", Valor.Escalar(it)) },
        media?.let { Salida("media", Valor.Escalar(it)) },
        varianza?.let { Salida("varianza", Valor.Escalar(it)) },
    )

    override fun toString() = "EvaluacionDistribucion(x=$x, F=$acumulada, p=$p, cuantil=$cuantil)"
}

/**
 * Evalúa una distribución (fase 17C): [a] y [b] son sus parámetros (μ y σ; ν; k; n y p; λ). Con [x], P(X ≤ x), P(X > x) (calculada aparte, sin
 * cancelación en la cola) y la densidad o P(X = x); con [p], el cuantil, comprobado al volver a calcular F en él.
 */
object CalculoDistribucion {
    fun evaluar(tipo: TipoDistribucion, a: Double, b: Double, x: Double?, p: Double?, c: Double = 0.0): Resultado<EvaluacionDistribucion> {
        motivoParametros(tipo, a, b, c)?.let { return Resultado.fallo(ErrorNumerico.ParametroInvalido("parámetros", it)) }
        if (x == null && p == null) return Resultado.fallo(ErrorNumerico.ParametroInvalido("x", "falta x (para las probabilidades) o p (para el cuantil)"))
        if (p != null && !(p > 0.0 && p < 1.0)) return Resultado.fallo(ErrorNumerico.ParametroInvalido("p", "debe estar entre 0 y 1 (sin incluirlos)"))
        if (x != null && !x.isFinite()) return Resultado.fallo(ErrorNumerico.ParametroInvalido("x", "debe ser un número finito"))
        if (x != null && tipo.discreta && x != floor(x)) return Resultado.fallo(ErrorNumerico.ParametroInvalido("x", "esta distribución es discreta: x debe ser un número entero"))
        val d = tipo.crear(a, b, c)
        var puntual: Double? = null
        var acum: Double? = null
        var sup: Double? = null
        if (x != null) {
            // una densidad infinita (en el borde del soporte: beta, gamma… con forma < 1) no se muestra
            puntual = d.densidad(x).takeIf { it.isFinite() }
            acum = d.cdf(x)
            sup = d.supervivencia(x)
        }
        var cuantil: Double? = null
        var comprobacion: Comprobacion? = null
        if (p != null) {
            val q = d.cuantil(p)
            cuantil = q
            comprobacion = if (tipo.discreta) {
                // el menor k con F(k) ≥ p: F(k − 1) < p ≤ F(k)
                Comprobacion("F(k − 1) < p ≤ F(k)", d.cdf(q - 1) < p && d.cdf(q) >= p * (1 - 1e-13), 0.0)
            } else {
                // en la cola de arriba se compara S(q) con 1 − p (F(q) ≈ 1 no distinguiría)
                val disc = if (p > 0.5) abs(d.supervivencia(q) - (1 - p)) / (1 - p) else abs(d.cdf(q) - p) / max(p, 1e-300)
                Comprobacion(if (p > 0.5) "P(X > cuantil) = 1 − p" else "F(cuantil) = p", disc <= 1e-9, disc)
            }
        }
        return Resultado.exito(
            EvaluacionDistribucion(x, puntual, acum, sup, p, cuantil, d.media?.takeIf { it.isFinite() }, d.varianza?.takeIf { it.isFinite() }, tipo.discreta),
            CriterioParada.MetodoDirecto, MetodoId.ESTAD_DISTRIBUCION, comprobacion = comprobacion,
        )
    }

    /** Por qué los parámetros no valen, o `null`. */
    fun motivoParametros(tipo: TipoDistribucion, a: Double, b: Double, c: Double = 0.0): String? = parametroInvalido(tipo, a, b, c)?.second

    /** El primer parámetro que no vale (0 = a, 1 = b, 2 = c) y por qué, o `null`. */
    fun parametroInvalido(tipo: TipoDistribucion, a: Double, b: Double, c: Double = 0.0): Pair<Int, String>? {
        fun positivo(v: Double) = v > 0 && v.isFinite()
        fun entero(v: Double) = v >= 0 && v == floor(v) && v <= 1e15
        fun primero(vararg r: Pair<Int, String>?): Pair<Int, String>? = r.firstOrNull { it != null }
        fun si(cond: Boolean, i: Int, m: String) = if (cond) i to m else null
        return when (tipo) {
            TipoDistribucion.NORMAL -> primero(si(!a.isFinite(), 0, "μ debe ser un número finito"), si(!positivo(b), 1, "σ debe ser positiva"))
            TipoDistribucion.T -> si(!positivo(a), 0, "los grados de libertad ν deben ser positivos")
            TipoDistribucion.CHI2 -> si(!positivo(a), 0, "los grados de libertad k deben ser positivos")
            TipoDistribucion.BINOMIAL -> primero(si(!(a >= 0) || a != floor(a) || a > 1e9, 0, "n debe ser un entero ≥ 0"), si(!(b in 0.0..1.0), 1, "p debe estar entre 0 y 1"))
            TipoDistribucion.POISSON -> si(!positivo(a), 0, "λ debe ser positiva")
            TipoDistribucion.UNIFORME -> primero(si(!a.isFinite(), 0, "a debe ser un número finito"), si(!b.isFinite(), 1, "b debe ser un número finito"), si(!(a < b), 1, "b debe ser mayor que a"))
            TipoDistribucion.EXPONENCIAL -> si(!positivo(a), 0, "la tasa λ debe ser positiva")
            TipoDistribucion.GAMMA -> primero(si(!positivo(a), 0, "la forma k debe ser positiva"), si(!positivo(b), 1, "la escala θ debe ser positiva"))
            TipoDistribucion.BETA -> primero(si(!positivo(a), 0, "α debe ser positivo"), si(!positivo(b), 1, "β debe ser positivo"))
            TipoDistribucion.F -> primero(si(!positivo(a), 0, "los grados de libertad d₁ deben ser positivos"), si(!positivo(b), 1, "los grados de libertad d₂ deben ser positivos"))
            TipoDistribucion.LOGNORMAL -> primero(si(!a.isFinite(), 0, "μ debe ser un número finito"), si(!positivo(b), 1, "σ debe ser positiva"))
            TipoDistribucion.WEIBULL -> primero(si(!positivo(a), 0, "la forma k debe ser positiva"), si(!positivo(b), 1, "la escala λ debe ser positiva"))
            TipoDistribucion.GEOMETRICA -> si(!(a > 0 && a <= 1), 0, "p debe estar en (0, 1]")
            TipoDistribucion.HIPERGEOMETRICA -> primero(
                si(!entero(a), 0, "la población N debe ser un entero ≥ 0"),
                si(!entero(b) || b > a, 1, "los éxitos K deben ser un entero entre 0 y N"),
                si(!entero(c) || c > a, 2, "las extracciones n deben ser un entero entre 0 y N"),
                si(min(b, c) + 1 > Hipergeometrica.MAX_SOPORTE, 2, "como mucho ${Hipergeometrica.MAX_SOPORTE - 1} en min(K, n)"),
            )
            TipoDistribucion.BINOMIAL_NEGATIVA -> primero(si(!positivo(a), 0, "r debe ser positivo"), si(!(b > 0 && b <= 1), 1, "p debe estar en (0, 1]"))
        }
    }
}
