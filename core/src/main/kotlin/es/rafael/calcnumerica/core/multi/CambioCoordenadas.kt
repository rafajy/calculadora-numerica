package es.rafael.calcnumerica.core.multi

import es.rafael.calcnumerica.core.deriv.FuncionMultivariable
import kotlin.math.cos
import kotlin.math.sin

/**
 * Los sistemas de coordenadas de una integral múltiple (SPEC §7), con las variables en el orden de integración (de la exterior a la interior),
 * el paso a cartesianas y el **jacobiano** |∂(x, y, z)/∂(…)| que multiplica al integrando:
 * - cartesianas: x, y (, z), jacobiano 1;
 * - polares: θ, r → x = r·cos θ, y = r·sin θ; jacobiano r;
 * - cilíndricas: θ, r, z → (r·cos θ, r·sin θ, z); jacobiano r;
 * - esféricas: θ (azimut), φ (desde el eje z), ρ → (ρ·sin φ·cos θ, ρ·sin φ·sin θ, ρ·cos φ); jacobiano ρ²·sin φ.
 */
enum class Coordenadas(
    /** La dimensión del sistema (`null`: cartesianas, de 2 o de 3). */
    val dimension: Int?,
    private val nombres: List<String>,
) {
    CARTESIANAS(null, listOf("x", "y", "z")),
    POLARES(2, listOf("theta", "r")),
    CILINDRICAS(3, listOf("theta", "r", "z")),
    ESFERICAS(3, listOf("theta", "phi", "rho"));

    /** Las variables de integración, de la exterior a la interior (en cartesianas, las tres). */
    val variables: List<String> get() = nombres

    fun variables(dim: Int): List<String> = if (this == CARTESIANAS) nombres.take(dim) else nombres

    fun admite(dim: Int): Boolean = dimension == null && dim in 2..3 || dimension == dim

    /** (x, y) o (x, y, z) a partir de las variables de integración [v]. */
    fun aCartesianas(v: DoubleArray): DoubleArray = when (this) {
        CARTESIANAS -> v.copyOf()
        POLARES -> doubleArrayOf(v[1] * cos(v[0]), v[1] * sin(v[0]))
        CILINDRICAS -> doubleArrayOf(v[1] * cos(v[0]), v[1] * sin(v[0]), v[2])
        ESFERICAS -> doubleArrayOf(v[2] * sin(v[1]) * cos(v[0]), v[2] * sin(v[1]) * sin(v[0]), v[2] * cos(v[1]))
    }

    /** |det ∂(x, y, z)/∂(variables)| (con su signo: en esféricas sin φ ≥ 0 para φ ∈ [0, π]). */
    fun jacobiano(v: DoubleArray): Double = when (this) {
        CARTESIANAS -> 1.0
        POLARES, CILINDRICAS -> v[1]
        ESFERICAS -> v[2] * v[2] * sin(v[1])
    }
}

/**
 * Los límites de una variable de integración: funciones de las variables MÁS EXTERIORES (el argumento son sus valores, de la exterior hacia
 * dentro): ∫ₐᵇ ∫_{c(x)}^{d(x)} ∫_{e(x,y)}^{f(x,y)} (SPEC §7, «límites que dependen de variables externas»).
 */
class Limite(val inferior: FuncionMultivariable, val superior: FuncionMultivariable)
