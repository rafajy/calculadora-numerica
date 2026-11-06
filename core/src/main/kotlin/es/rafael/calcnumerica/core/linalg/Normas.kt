package es.rafael.calcnumerica.core.linalg

import es.rafael.calcnumerica.core.common.Valor
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Normas de vectores y matrices. La norma 2 de una matriz (su mayor valor singular) llega con la SVD (fase 6B).
 *
 * - **Norma 1**: la mayor suma de |a_ij| por columnas. **Norma ∞**: la mayor suma por filas. **Frobenius**: √(Σ a_ij²), calculada con
 *   reescalado para que ni desborde (1e200) ni pierda todo en underflow (1e-200).
 */
object Normas {
    fun norma1(a: Valor.Matriz): Double {
        var mejor = 0.0
        for (j in 0 until a.columnas) {
            var s = 0.0
            for (i in 0 until a.filas) s += abs(a[i, j])
            mejor = max(mejor, s)
        }
        return mejor
    }

    fun normaInf(a: Valor.Matriz): Double {
        var mejor = 0.0
        for (i in 0 until a.filas) {
            var s = 0.0
            for (j in 0 until a.columnas) s += abs(a[i, j])
            mejor = max(mejor, s)
        }
        return mejor
    }

    fun normaFrobenius(a: Valor.Matriz): Double = norma2(a.aArray())

    /** ‖x‖₂ sin desbordar ni perder precisión: se escala por el mayor |x_i| (el método de LAPACK `dnrm2` en su forma simple). */
    fun norma2(x: DoubleArray): Double {
        var escala = 0.0
        for (v in x) escala = max(escala, abs(v))
        if (escala == 0.0 || !escala.isFinite()) return escala
        var s = 0.0
        for (v in x) {
            val t = v / escala
            s += t * t
        }
        return escala * sqrt(s)
    }

    fun normaInf(x: DoubleArray): Double = x.fold(0.0) { m, v -> max(m, abs(v)) }
    fun norma1(x: DoubleArray): Double = x.sumOf { abs(it) }

    internal fun normaInf(m: MatrizDensa): Double {
        var mejor = 0.0
        for (i in 0 until m.filas) {
            var s = 0.0
            for (j in 0 until m.columnas) s += abs(m[i, j])
            mejor = max(mejor, s)
        }
        return mejor
    }

    internal fun norma1(m: MatrizDensa): Double {
        var mejor = 0.0
        for (j in 0 until m.columnas) {
            var s = 0.0
            for (i in 0 until m.filas) s += abs(m[i, j])
            mejor = max(mejor, s)
        }
        return mejor
    }
}
