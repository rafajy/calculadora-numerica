package es.rafael.calcnumerica.core.opt

import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.deriv.FuncionMultivariable
import es.rafael.calcnumerica.core.linalg.JacobiSimetrica
import es.rafael.calcnumerica.core.linalg.contextoPorOmision
import kotlin.math.abs
import kotlin.math.max

/** La clasificación de un punto: su [tipo], los [autovalores] ascendentes de la hessiana numérica, el gradiente y la propia hessiana (por filas). */
class Clasificacion internal constructor(
    val tipo: TipoPunto,
    val autovalores: DoubleArray,
    val gradiente: DoubleArray,
    internal val hessiana: DoubleArray?,
) {
    val normaGradiente: Double get() = normaInf(gradiente)
}

/**
 * **Diagnóstico de un punto estacionario por la hessiana** (SPEC §11): con H por diferencias centradas (paso ε^(1/4)·máx(|xᵢ|, 1)) y sus autovalores por Jacobi, el
 * punto es un mínimo local si todos son > τ, un máximo si todos son < −τ, una silla si hay de los dos signos, e INDETERMINADO si alguno es ≈ 0 (|λ| ≤ τ) o si
 * la hessiana cambia más de un 10 % al duplicar el paso (f no es lo bastante lisa, o la curvatura es nula, como en x⁴ en 0). El umbral τ = 20·ε·|f|/h² +
 * 10⁻¹⁰·|λ|máx cubre el ruido de redondeo de las diferencias; con n > 100 variables no se clasifica.
 */
object Diagnostico {
    private const val EPS = 2.220446049250313E-16
    private const val LADO_MAXIMO = 100

    fun clasificar(f: FuncionMultivariable, x: DoubleArray, ctx: ContextoCalculo = contextoPorOmision()): Clasificacion? {
        val o = Objetivo(f, ctx)
        val fx = o.ev(x)
        if (!fx.isFinite()) return null
        return clasificar(o, x, fx)
    }

    internal fun clasificar(o: Objetivo, x: DoubleArray, fx: Double): Clasificacion? {
        val n = x.size
        if (n > LADO_MAXIMO || !fx.isFinite()) return null
        val g = Diferencias.gradiente(o, x) ?: return null
        val h1 = Diferencias.hessiana(o, x, fx, 1.0) ?: return null
        val h2 = Diferencias.hessiana(o, x, fx, 2.0) ?: return null
        val l1 = autovalores(h1, n) ?: return null
        val l2 = autovalores(h2, n) ?: return null
        val maximo = l1.maxOf { abs(it) }
        val hMin = Diferencias.H_HESSIANA * (0 until n).minOf { max(abs(x[it]), 1.0) }
        val umbral = 20.0 * EPS * abs(fx) / (hMin * hMin) + 1e-10 * maximo
        val estable = l1.indices.all { abs(l1[it] - l2[it]) <= 0.1 * maximo + 4.0 * umbral }
        val tipo = when {
            !estable -> TipoPunto.INDETERMINADO
            l1.any { abs(it) <= umbral } -> TipoPunto.INDETERMINADO
            l1.all { it > 0.0 } -> TipoPunto.MINIMO_LOCAL
            l1.all { it < 0.0 } -> TipoPunto.MAXIMO_LOCAL
            else -> TipoPunto.SILLA
        }
        return Clasificacion(tipo, l1, g, h1)
    }

    private fun autovalores(h: DoubleArray, n: Int): DoubleArray? {
        val r = JacobiSimetrica.de(Valor.Matriz(n, n, h)) as? Resultado.Exito ?: return null
        return r.valor.valores.aArray().sortedArray()
    }
}
