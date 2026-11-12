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

/** Las distribuciones del módulo Estadística (fase 17C) y sus parámetros. */
enum class TipoDistribucion(val discreta: Boolean, val numParametros: Int) {
    NORMAL(false, 2), T(false, 1), CHI2(false, 1), BINOMIAL(true, 2), POISSON(true, 1),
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
    fun evaluar(tipo: TipoDistribucion, a: Double, b: Double, x: Double?, p: Double?): Resultado<EvaluacionDistribucion> {
        motivoParametros(tipo, a, b)?.let { return Resultado.fallo(ErrorNumerico.ParametroInvalido("parámetros", it)) }
        if (x == null && p == null) return Resultado.fallo(ErrorNumerico.ParametroInvalido("x", "falta x (para las probabilidades) o p (para el cuantil)"))
        if (p != null && !(p > 0.0 && p < 1.0)) return Resultado.fallo(ErrorNumerico.ParametroInvalido("p", "debe estar entre 0 y 1 (sin incluirlos)"))
        if (x != null && !x.isFinite()) return Resultado.fallo(ErrorNumerico.ParametroInvalido("x", "debe ser un número finito"))
        if (x != null && tipo.discreta && x != floor(x)) return Resultado.fallo(ErrorNumerico.ParametroInvalido("x", "esta distribución es discreta: x debe ser un número entero"))
        var puntual: Double? = null
        var acum: Double? = null
        var sup: Double? = null
        if (x != null) {
            val k = x.toInt()
            when (tipo) {
                TipoDistribucion.NORMAL -> { puntual = Normal.densidad(x, a, b); acum = Normal.cdf(x, a, b); sup = Normal.supervivencia(x, a, b) }
                TipoDistribucion.T -> {
                    puntual = DistribucionT.densidad(x, a)
                    val cola = DistribucionT.cola(abs(x), a)
                    acum = if (x < 0) cola else 1 - cola
                    sup = if (x > 0) cola else 1 - cola
                }
                TipoDistribucion.CHI2 -> { puntual = ChiCuadrado.densidad(x, a); acum = ChiCuadrado.cdf(x, a); sup = ChiCuadrado.supervivencia(x, a) }
                TipoDistribucion.BINOMIAL -> { val n = a.toInt(); puntual = Binomial.probabilidad(k, n, b); acum = Binomial.cdf(k, n, b); sup = 1.0 - acum }
                TipoDistribucion.POISSON -> { puntual = Poisson.probabilidad(k, a); acum = Poisson.cdf(k, a); sup = if (k < 0) 1.0 else FuncionesGamma.p(k + 1.0, a) }
            }
        }
        var cuantil: Double? = null
        var comprobacion: Comprobacion? = null
        if (p != null) {
            val q = when (tipo) {
                TipoDistribucion.NORMAL -> Normal.cuantil(p, a, b)
                TipoDistribucion.T -> DistribucionT.cuantil(p, a)
                TipoDistribucion.CHI2 -> ChiCuadrado.cuantil(p, a)
                TipoDistribucion.BINOMIAL -> Binomial.cuantil(p, a.toInt(), b).toDouble()
                TipoDistribucion.POISSON -> Poisson.cuantil(p, a).toDouble()
            }
            cuantil = q
            comprobacion = if (tipo.discreta) {
                // el menor k con F(k) ≥ p: F(k − 1) < p ≤ F(k)
                val k = q.toInt()
                val f = { j: Int -> if (tipo == TipoDistribucion.BINOMIAL) Binomial.cdf(j, a.toInt(), b) else Poisson.cdf(j, a) }
                Comprobacion("F(k − 1) < p ≤ F(k)", f(k - 1) < p && f(k) >= p, 0.0)
            } else {
                val f = when (tipo) {
                    TipoDistribucion.NORMAL -> Normal.cdf(q, a, b)
                    TipoDistribucion.T -> DistribucionT.cdf(q, a)
                    else -> ChiCuadrado.cdf(q, a)
                }
                val disc = abs(f - p) / max(p, 1e-300)
                Comprobacion("F(cuantil) = p", disc <= 1e-9, disc)
            }
        }
        val (media, varianza) = when (tipo) {
            TipoDistribucion.NORMAL -> a to b * b
            TipoDistribucion.T -> (if (a > 1) 0.0 else null) to (if (a > 2) a / (a - 2) else null)
            TipoDistribucion.CHI2 -> a to 2 * a
            TipoDistribucion.BINOMIAL -> Binomial.media(a.toInt(), b) to Binomial.varianza(a.toInt(), b)
            TipoDistribucion.POISSON -> a to a
        }
        return Resultado.exito(
            EvaluacionDistribucion(x, puntual, acum, sup, p, cuantil, media, varianza, tipo.discreta),
            CriterioParada.MetodoDirecto, MetodoId.ESTAD_DISTRIBUCION, comprobacion = comprobacion,
        )
    }

    /** Por qué los parámetros no valen, o `null`. */
    fun motivoParametros(tipo: TipoDistribucion, a: Double, b: Double): String? = when (tipo) {
        TipoDistribucion.NORMAL -> if (!a.isFinite()) "μ debe ser un número finito" else if (!(b > 0) || !b.isFinite()) "σ debe ser positiva" else null
        TipoDistribucion.T -> if (!(a > 0) || !a.isFinite()) "los grados de libertad ν deben ser positivos" else null
        TipoDistribucion.CHI2 -> if (!(a > 0) || !a.isFinite()) "los grados de libertad k deben ser positivos" else null
        TipoDistribucion.BINOMIAL -> if (!(a >= 0) || a != floor(a) || a > 1e9) "n debe ser un entero ≥ 0" else if (!(b in 0.0..1.0)) "p debe estar entre 0 y 1" else null
        TipoDistribucion.POISSON -> if (!(a > 0) || !a.isFinite()) "λ debe ser positiva" else null
    }
}
