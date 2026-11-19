package es.rafael.calcnumerica.core.deriv

import es.rafael.calcnumerica.core.common.Valor

/**
 * Fase 22D: una función que, además de evaluarse, da su gradiente y su hessiana EXACTOS (sin paso h). Los métodos de optimización los usan si la
 * función los tiene; si no (o si devuelve `null`), siguen con diferencias finitas.
 */
interface ConGradiente {
    /** ∇f(x), o `null` si no está definido en x. */
    fun gradiente(x: DoubleArray): DoubleArray?

    /** La hessiana n×n por filas, o `null` si no está definida en x. */
    fun hessiana(x: DoubleArray): DoubleArray?
}

/** Fase 22D: un campo F: ℝⁿ → ℝᵐ con su jacobiano EXACTO (los sistemas no lineales lo usan en lugar del central). */
interface ConJacobiano {
    /** El jacobiano m×n, o `null` si no está definido en x. */
    fun jacobiano(x: DoubleArray): Valor.Matriz?
}
