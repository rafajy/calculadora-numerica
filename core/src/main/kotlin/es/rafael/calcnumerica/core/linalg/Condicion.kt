package es.rafael.calcnumerica.core.linalg

import es.rafael.calcnumerica.core.common.Aviso
import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.Comprobacion
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Salida
import es.rafael.calcnumerica.core.common.Valor
import kotlin.math.log10

/** El número de condición κ(A) en la norma [tipo]. */
class ResultadoCondicion(val valor: Double, val tipo: TipoNorma) : ConSalidas {
    override fun salidas(): List<Salida> = listOf(Salida("κ", Valor.Escalar(valor)))
    override fun toString() = "ResultadoCondicion($tipo, κ=$valor)"
}

/**
 * **Número de condición** κ(A) = ‖A‖·‖A⁻¹‖ (SPEC §9): en norma 2 es σ_máx/σ_mín por la SVD (vale para matrices rectangulares, con A⁺ en lugar de
 * A⁻¹); en norma 1, ∞ y Frobenius se calcula con la inversa por LU (matrices cuadradas). Una matriz singular (σ_mín ≤ máx(m,n)·ε·σ_máx, o un pivote
 * nulo) tiene κ = ∞: es un [ErrorNumerico.MatrizSingular], no un número enorme. κ(A) acota cuántas cifras se pierden al resolver A·x = b:
 * ≈ log₁₀ κ.
 */
object Condicion {
    fun de(a: Valor.Matriz, tipo: TipoNorma, ctx: ContextoCalculo = contextoPorOmision()): Resultado<ResultadoCondicion> {
        Entrada.problema(a)?.let { return Resultado.fallo(it) }
        if (tipo == TipoNorma.DOS) return cond2(a, ctx)
        Entrada.cuadrada(a)?.let { return Resultado.fallo(it) }
        val inv = when (val r = LU.inversa(a, ctx)) {
            is Resultado.Fallo -> return Resultado.fallo(ErrorNumerico.MatrizSingular("κ = ∞: la matriz es singular o casi (${(r.error as? ErrorNumerico.MatrizSingular)?.detalle ?: r.error.mensaje})"))
            is Resultado.Exito -> r.valor.inversa
        }
        val kappa = when (tipo) {
            TipoNorma.UNO -> Normas.norma1(a) * Normas.norma1(inv)
            TipoNorma.INFINITO -> Normas.normaInf(a) * Normas.normaInf(inv)
            TipoNorma.FROBENIUS -> Normas.normaFrobenius(a) * Normas.normaFrobenius(inv)
            TipoNorma.DOS -> throw IllegalStateException()
        }
        return exito(kappa, tipo)
    }

    private fun cond2(a: Valor.Matriz, ctx: ContextoCalculo): Resultado<ResultadoCondicion> {
        val svd = when (val r = SVD.factorizar(a, ctx)) {
            is Resultado.Fallo -> return Resultado.fallo(r.error, avisos = r.avisos, iteraciones = r.iteraciones)
            is Resultado.Exito -> r.valor
        }
        val s1 = svd.s[0]
        val sk = svd.s[svd.k - 1]
        if (s1 == 0.0 || sk <= maxOf(a.filas, a.columnas) * EPS * s1) {
            return Resultado.fallo(ErrorNumerico.MatrizSingular("κ₂ = ∞: σ_mín = ${"%.3g".format(java.util.Locale.ROOT, sk)} es ≈ 0 frente a σ_máx = ${"%.3g".format(java.util.Locale.ROOT, s1)} (la matriz es singular o deficiente de rango)"))
        }
        return exito(s1 / sk, TipoNorma.DOS, svd.barridos)
    }

    private fun exito(kappa: Double, tipo: TipoNorma, iteraciones: Int = 0): Resultado<ResultadoCondicion> {
        val avisos = ArrayList<Aviso>()
        if (kappa > 1e12) avisos.add(Aviso(CodigoAviso.MATRIZ_MAL_CONDICIONADA, "κ ≈ ${"%.3g".format(java.util.Locale.ROOT, kappa)}: al resolver A·x = b se pierden ≈ ${log10(kappa).toInt()} cifras decimales."))
        return Resultado.exito(
            ResultadoCondicion(kappa, tipo), CriterioParada.MetodoDirecto, MetodoId.MATRICES_COND,
            iteraciones = iteraciones, avisos = avisos,
            comprobacion = Comprobacion("κ ≥ 1 (propiedad de toda norma submultiplicativa)", kappa >= 1.0 - 1e-12, 0.0),
        )
    }

    /** Un aviso con κ₂ de una matriz (los jacobianos y hessianas lo añaden a su resultado, SPEC §5); `null` si no se puede calcular. */
    fun aviso(a: Valor.Matriz): Aviso? {
        val r = de(a, TipoNorma.DOS)
        return when (r) {
            is Resultado.Exito -> Aviso(
                if (r.valor.valor > 1e8) CodigoAviso.JACOBIANO_SINGULAR else CodigoAviso.GENERAL,
                "Número de condición κ₂ = ${"%.4g".format(java.util.Locale.ROOT, r.valor.valor)} (σ_máx/σ_mín)" + if (r.valor.valor > 1e8) ": casi singular, un sistema con esta matriz perdería ≈ ${log10(r.valor.valor).toInt()} cifras." else ".",
            )
            is Resultado.Fallo -> if (r.error is ErrorNumerico.MatrizSingular) Aviso(CodigoAviso.JACOBIANO_SINGULAR, "Número de condición κ₂ = ∞: la matriz es singular o deficiente de rango.") else null
        }
    }
}
