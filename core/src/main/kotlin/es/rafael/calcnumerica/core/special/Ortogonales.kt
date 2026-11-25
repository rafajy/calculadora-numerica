package es.rafael.calcnumerica.core.special

/** Las familias de polinomios ortogonales clásicos (fase 28A). */
enum class FamiliaOrtogonal(val nombre: String) {
    LEGENDRE("legendre"), CHEBYSHEV_T("chebyshevt"), CHEBYSHEV_U("chebyshevu"), HERMITE("hermite"), LAGUERRE("laguerre"),
}

/**
 * **Polinomios ortogonales** por su recurrencia de tres términos (Abramowitz y Stegun 22.7; estable hacia delante en las cuatro familias, Gautschi,
 * *Orthogonal Polynomials*, 2004, §2.1):
 * - Legendre: (n + 1)Pₙ₊₁ = (2n + 1)x·Pₙ − n·Pₙ₋₁, P₀ = 1, P₁ = x.
 * - Chebyshev de primera y segunda especie: Tₙ₊₁ = 2x·Tₙ − Tₙ₋₁ (T₁ = x) y Uₙ₊₁ = 2x·Uₙ − Uₙ₋₁ (U₁ = 2x).
 * - Hermite (la de los físicos): Hₙ₊₁ = 2x·Hₙ − 2n·Hₙ₋₁, H₁ = 2x.
 * - Laguerre: (n + 1)Lₙ₊₁ = (2n + 1 − x)Lₙ − n·Lₙ₋₁, L₁ = 1 − x.
 *
 * El grado es un entero de 0 a [MAX_GRADO]; si el valor no cabe en un double, ±∞ (nunca ∞ − ∞ = NaN).
 */
object Ortogonales {
    const val MAX_GRADO = 10_000

    fun valor(familia: FamiliaOrtogonal, n: Int, x: Double): Double {
        if (x.isNaN() || n < 0) return Double.NaN
        if (n == 0) return 1.0
        var anterior = 1.0
        var actual = when (familia) {
            FamiliaOrtogonal.LEGENDRE, FamiliaOrtogonal.CHEBYSHEV_T -> x
            FamiliaOrtogonal.CHEBYSHEV_U, FamiliaOrtogonal.HERMITE -> 2 * x
            FamiliaOrtogonal.LAGUERRE -> 1 - x
        }
        for (k in 1 until n) {
            val siguiente = when (familia) {
                FamiliaOrtogonal.LEGENDRE -> ((2 * k + 1.0) * x * actual - k * anterior) / (k + 1.0)
                FamiliaOrtogonal.CHEBYSHEV_T, FamiliaOrtogonal.CHEBYSHEV_U -> 2 * x * actual - anterior
                FamiliaOrtogonal.HERMITE -> 2 * x * actual - 2.0 * k * anterior
                FamiliaOrtogonal.LAGUERRE -> ((2 * k + 1.0 - x) * actual - k * anterior) / (k + 1.0)
            }
            anterior = actual
            actual = siguiente
            if (actual.isInfinite()) return actual // desbordado: se para antes de llegar a ∞ − ∞
        }
        return actual
    }
}
