package es.rafael.calcnumerica.core.deriv

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.plataforma.Sincronizada
import java.math.BigDecimal
import java.math.MathContext

/**
 * Pesos de diferencias finitas para nodos cualesquiera: **algoritmo de Fornberg**, «Generation of finite difference formulas on
 * arbitrarily spaced grids», *Mathematics of Computation* 51(184), 1988. `pesos(m, z, x)[k][j]` es el peso del nodo `x[j]` en la
 * aproximación de la derivada k-ésima en `z` (k = 0..m): `f⁽ᵏ⁾(z) ≈ Σⱼ c[k][j]·f(x[j])`.
 *
 * Se calcula con `BigDecimal` de 34 dígitos y se redondea a `double` al final, así que los pesos de los esquemas con nodos enteros
 * son los racionales exactos (−1/2, 4/3, −1/12…) correctamente redondeados, sin los errores de cancelación de la recurrencia en `double`.
 */
object Fornberg {
    private val MC = MathContext.DECIMAL128

    fun pesos(m: Int, z: Double, x: DoubleArray): Array<DoubleArray> {
        require(m >= 0) { "orden de derivada negativo: $m" }
        require(x.isNotEmpty()) { "hacen falta nodos" }
        require(x.toSet().size == x.size) { "nodos repetidos" }
        val n = x.size - 1
        val xs = Array(x.size) { BigDecimal(x[it]) }
        val zz = BigDecimal(z)
        val c = Array(m + 1) { Array(n + 1) { BigDecimal.ZERO } }
        var c1 = BigDecimal.ONE
        var c4 = xs[0].subtract(zz)
        c[0][0] = BigDecimal.ONE
        for (i in 1..n) {
            val mn = minOf(i, m)
            var c2 = BigDecimal.ONE
            val c5 = c4
            c4 = xs[i].subtract(zz)
            for (j in 0 until i) {
                val c3 = xs[i].subtract(xs[j])
                c2 = c2.multiply(c3, MC)
                if (j == i - 1) {
                    for (k in mn downTo 1) {
                        c[k][i] = c1.multiply(BigDecimal(k).multiply(c[k - 1][i - 1], MC).subtract(c5.multiply(c[k][i - 1], MC)), MC).divide(c2, MC)
                    }
                    c[0][i] = c1.negate().multiply(c5, MC).multiply(c[0][i - 1], MC).divide(c2, MC)
                }
                for (k in mn downTo 1) {
                    c[k][j] = c4.multiply(c[k][j], MC).subtract(BigDecimal(k).multiply(c[k - 1][j], MC)).divide(c3, MC)
                }
                c[0][j] = c4.multiply(c[0][j], MC).divide(c3, MC)
            }
            c1 = c2
        }
        return Array(m + 1) { k -> DoubleArray(n + 1) { j -> c[k][j].toDouble() } }
    }
}

/** Dónde se toman los puntos respecto a x: hacia delante, hacia atrás o a los dos lados. */
enum class Esquema { PROGRESIVA, REGRESIVA, CENTRADA }

/**
 * Un esquema de diferencias finitas para la derivada de orden [orden] con error de truncamiento O(hᵖ) ([precision] = p):
 * `f⁽ᵈ⁾(x) ≈ (1/hᵈ)·Σ pesos[i]·f(x + desplazamientos[i]·h)`.
 */
class Stencil(val orden: Int, val esquema: Esquema, val precision: Int, val desplazamientos: IntArray, val pesos: DoubleArray) {
    /** El valor del esquema con la función [f] dada por desplazamiento entero y el paso [h]. */
    fun aplicar(f: (Int) -> Double, h: Double): Double {
        var s = 0.0
        for (i in pesos.indices) if (pesos[i] != 0.0) s += pesos[i] * f(desplazamientos[i])
        var hd = 1.0
        repeat(orden) { hd *= h }
        return s / hd
    }

    /** Σ|wᵢ·fᵢ| / hᵈ · ε : el error de redondeo típico del esquema con los valores [fs] de f en sus nodos. */
    fun redondeo(fs: DoubleArray, h: Double): Double {
        var s = 0.0
        for (i in pesos.indices) s += kotlin.math.abs(pesos[i] * fs[i])
        var hd = 1.0
        repeat(orden) { hd *= h }
        return EPSILON * s / hd
    }

    override fun toString() = "Stencil($esquema d=$orden p=$precision ${desplazamientos.toList()})"

    companion object {
        const val EPSILON = 2.220446049250313E-16
    }
}

/**
 * Los esquemas de diferencias finitas de SPEC §5: derivadas de orden 1 a 4, progresivas, regresivas y centradas, con precisión
 * [MAX_PRECISION] como máximo. Los centrados tienen un número impar de puntos simétricos y precisión PAR (la expansión del error
 * solo tiene potencias pares); los progresivos y regresivos usan `d + p` puntos.
 *
 * Referencia: Fornberg (1988); LeVeque, *Finite Difference Methods for Ordinary and Partial Differential Equations*, SIAM 2007, cap. 1.
 */
object Stencils {
    const val ORDEN_MAXIMO = 4

    /** ε de máquina del `double` (2⁻⁵²). */
    const val EpsilonPublico = Stencil.EPSILON
    const val MAX_PRECISION = 8
    private val cache = HashMap<Triple<Int, Esquema, Int>, Stencil>()

    /** Mensaje (en español) de por qué los parámetros no valen, o `null` si valen. */
    fun problema(orden: Int, esquema: Esquema, precision: Int): String? = when {
        orden !in 1..ORDEN_MAXIMO -> "el orden de la derivada debe estar entre 1 y $ORDEN_MAXIMO"
        precision !in 1..MAX_PRECISION -> "el orden de precisión debe estar entre 1 y $MAX_PRECISION"
        esquema == Esquema.CENTRADA && precision % 2 != 0 -> "un esquema centrado tiene precisión par (2, 4, 6 u 8)"
        else -> null
    }

    @Sincronizada
    fun de(orden: Int, esquema: Esquema, precision: Int): Stencil {
        problema(orden, esquema, precision)?.let { throw IllegalArgumentException(it) }
        return cache.getOrPut(Triple(orden, esquema, precision)) {
            val desplazamientos: IntArray = when (esquema) {
                Esquema.CENTRADA -> {
                    var puntos = orden + precision - 1
                    if (puntos % 2 == 0) puntos++
                    val k = puntos / 2
                    IntArray(2 * k + 1) { it - k }
                }
                Esquema.PROGRESIVA -> IntArray(orden + precision) { it }
                Esquema.REGRESIVA -> IntArray(orden + precision) { it - (orden + precision - 1) }
            }
            val pesos = Fornberg.pesos(orden, 0.0, DoubleArray(desplazamientos.size) { desplazamientos[it].toDouble() })[orden]
            // los pesos de una derivada no son ruido: un 0 «casi» exacto de la recurrencia se deja en 0
            for (i in pesos.indices) if (kotlin.math.abs(pesos[i]) < 1e-30) pesos[i] = 0.0
            Stencil(orden, esquema, precision, desplazamientos, pesos)
        }
    }
}
