package es.rafael.calcnumerica.core.quad

import es.rafael.calcnumerica.core.common.Aviso
import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.roots.FuncionEscalar

/**
 * **Límites infinitos** (SPEC §6): se lleva el intervalo infinito a uno finito con un cambio de variable y se integra con Gauss-Kronrod global (el más robusto
 * con los extremos del intervalo transformado, donde el integrando puede ser singular):
 *
 *  - `[a, +∞)`: x = a + t/(1 − t), dx = dt/(1 − t)², t ∈ [0, 1)
 *  - `(−∞, b]`: x = b − t/(1 − t), dx = dt/(1 − t)², t ∈ [0, 1)
 *  - `(−∞, +∞)`: x = t/(1 − t²), dx = (1 + t²)/(1 − t²)² dt, t ∈ (−1, 1)
 *
 * Con un integrando que decae (e^(−x), e^(−x²), 1/(1+x²)) el transformado es regular; con una cola algebraica lenta (1/x²) tiene una singularidad débil en
 * t = 1 que Gauss-Kronrod global resuelve. Un integrando oscilante sin decaer (sin x/x) o una integral divergente (1/x) NO converge: es un fallo `NoConverge`
 * que lo dice, no un número.
 *
 * Referencia: Davis y Rabinowitz, *Methods of Numerical Integration*, 2.ª ed., §2.12; Piessens et al., QUADPACK `qagi` (que usa t = 1/(1+x)).
 */
object LimitesInfinitos {
    fun integrar(f: FuncionEscalar, a0: Double, b0: Double, p: ParametrosIntegral, ctx: ContextoCalculo): Resultado<Integral> {
        p.problema()?.let { return Resultado.fallo(it) }
        if (a0.isNaN() || b0.isNaN() || (a0.isInfinite() && a0 == b0)) return Resultado.fallo(ErrorNumerico.ParametroInvalido("intervalo", "los dos límites no pueden ser el mismo infinito"))
        if (a0 == b0) return Resultado.exito(Integral(0.0), CriterioParada.Exacto, MetodoId.INTEG_INFINITOS)
        val signo = if (a0 > b0) -1.0 else 1.0
        val a = minOf(a0, b0)
        val b = maxOf(a0, b0)
        val (g, lo, hi) = when {
            a.isFinite() && b.isFinite() -> return reetiquetar(GaussKronrodGlobal.integrar(f, a, b, p, ctx, abierta = false), signo, null)
            a.isFinite() -> Triple(FuncionEscalar { t -> val u = 1.0 - t; val x = a + t / u; f.evaluar(x) / (u * u) }, 0.0, 1.0)
            b.isFinite() -> Triple(FuncionEscalar { t -> val u = 1.0 - t; val x = b - t / u; f.evaluar(x) / (u * u) }, 0.0, 1.0)
            else -> Triple(FuncionEscalar { t -> val u = 1.0 - t * t; f.evaluar(t / u) * (1.0 + t * t) / (u * u) }, -1.0, 1.0)
        }
        val transformada = GaussKronrodGlobal.integrar(g, lo, hi, p, ctx, abierta = true)
        val aX = { t: Double -> when { a.isFinite() -> a + t / (1.0 - t); b.isFinite() -> b - t / (1.0 - t); else -> t / (1.0 - t * t) } }
        return reetiquetar(transformada, signo, aX)
    }

    /** Pasa el resultado de la integral transformada a un resultado de [MetodoId.INTEG_INFINITOS], con el signo de la orientación y los motivos de fallo reescritos en términos de x. */
    private fun reetiquetar(r: Resultado<Integral>, signo: Double, aX: ((Double) -> Double)?): Resultado<Integral> = when (r) {
        is Resultado.Exito -> Resultado.exito(
            Integral(signo * r.valor.valor),
            r.criterioParada, MetodoId.INTEG_INFINITOS, r.errorEstimado, r.residuo, r.iteraciones, r.evaluaciones, r.avisos, r.comprobacion, r.traza,
        )
        is Resultado.Fallo -> {
            val avisos = r.avisos
            when (val e = r.error) {
                is ErrorNumerico.NoConverge -> Resultado.fallo(
                    ErrorNumerico.NoConverge(
                        e.iteraciones, e.maxIteraciones,
                        (e.detalle?.let { "$it; " } ?: "") + "¿la integral diverge? Si el integrando no decae más rápido que 1/x en el infinito, la integral diverge; un integrando oscilante que no decae (como sin x / x) tampoco converge absolutamente",
                    ),
                    (r.mejorParcial as? Valor.Escalar)?.let { Valor.Escalar(signo * it.valor) }, r.iteraciones, r.evaluaciones, avisos, r.traza,
                )
                is ErrorNumerico.FuncionNoDefinida -> Resultado.fallo(
                    ErrorNumerico.FuncionNoDefinida(
                        e.x?.let { t -> aX?.invoke(t) },
                        "el integrando no es un número real finito" + (e.x?.let { t -> aX?.invoke(t) }?.let { " en x = $it" } ?: "") + ": si es en un |x| enorme, el integrando crece y la integral probablemente diverge",
                    ),
                    null, r.iteraciones, r.evaluaciones, avisos, r.traza,
                )
                else -> r
            }
        }
    }
}
