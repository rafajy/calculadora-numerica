package es.rafael.calcnumerica.core.testutil

import java.lang.Math
import kotlin.math.abs
import kotlin.math.max

/**
 * Comprueba `|real − esperado| ≤ max(tolAbs, tolRel · max(|esperado|, |real|))`.
 *
 * Las tolerancias son SIEMPRE explícitas (CLAUDE.md): [tolRel] no tiene valor por defecto.
 * Para un esperado igual a 0 la tolerancia relativa no sirve y hay que dar [tolAbs].
 * NaN nunca es "cercano" a nada, ni siquiera a otro NaN.
 */
fun assertCercano(esperado: Double, real: Double, tolRel: Double, tolAbs: Double = 0.0, mensaje: String? = null) {
    val ok = when {
        esperado.isNaN() || real.isNaN() -> false
        esperado == real -> true // cubre infinitos iguales
        esperado.isInfinite() || real.isInfinite() -> false
        else -> abs(real - esperado) <= max(tolAbs, tolRel * max(abs(esperado), abs(real)))
    }
    if (!ok) {
        throw AssertionError(
            (mensaje?.let { "$it: " } ?: "") +
                "esperado=$esperado real=$real |dif|=${abs(real - esperado)} (tolRel=$tolRel, tolAbs=$tolAbs)",
        )
    }
}

/**
 * Comprueba que [real] está a lo sumo a [maxUlps] unidades en el último lugar de [esperado].
 * Es la forma correcta de comparar funciones elementales entre la JVM y ART (riesgo R4 de PLAN.md).
 */
fun assertEnUlps(esperado: Double, real: Double, maxUlps: Int, mensaje: String? = null) {
    val ok = when {
        esperado.isNaN() || real.isNaN() -> false
        esperado == real -> true
        esperado.isInfinite() || real.isInfinite() -> false
        else -> abs(real - esperado) <= maxUlps * Math.ulp(esperado)
    }
    if (!ok) {
        val ulps = abs(real - esperado) / Math.ulp(esperado)
        throw AssertionError(
            (mensaje?.let { "$it: " } ?: "") + "esperado=$esperado real=$real distancia=$ulps ulp (máximo $maxUlps)",
        )
    }
}
