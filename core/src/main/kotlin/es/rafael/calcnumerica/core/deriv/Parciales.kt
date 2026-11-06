package es.rafael.calcnumerica.core.deriv

import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.roots.FuncionEscalar

/** Una función de varias variables `f: ℝⁿ → ℝ`. Mismo contrato que `FuncionEscalar`: NaN (o ∞) si no está definida en el punto. */
fun interface FuncionMultivariable {
    fun evaluar(x: DoubleArray): Double
}

/** Un campo `F: ℝⁿ → ℝᵐ` (m componentes; NaN o ∞ en alguna si no está definido). Debe devolver siempre m valores. */
fun interface CampoVectorial {
    fun evaluar(x: DoubleArray): DoubleArray
}

/**
 * **Derivadas parciales** (SPEC §5: «argumento elegible»). La parcial respecto a la variable [indice] es la derivada ordinaria de la
 * función de UNA variable que deja fijas las demás en [punto]; por eso valen para ella todos los métodos de derivación (diferencias finitas,
 * Richardson, paso complejo, barrido de h).
 */
object Parciales {
    /** La función de una variable `t ↦ g(punto con punto[indice] = t)`. El [punto] original no se modifica. */
    fun parcial(g: FuncionMultivariable, punto: DoubleArray, indice: Int): FuncionEscalar {
        val base = punto.copyOf()
        return FuncionEscalar { t ->
            val x = base.copyOf()
            x[indice] = t
            g.evaluar(x)
        }
    }

    fun derivar(g: FuncionMultivariable, punto: DoubleArray, indice: Int, p: ParametrosDerivada, ctx: ContextoCalculo): Resultado<Valor.Escalar> {
        if (punto.isEmpty() || punto.any { !it.isFinite() }) return Resultado.fallo(ErrorNumerico.ParametroInvalido("punto", "hace falta un número finito por variable"))
        if (indice !in punto.indices) return Resultado.fallo(ErrorNumerico.ParametroInvalido("variable", "la variable ${indice + 1} no existe (hay ${punto.size})"))
        return Derivacion.derivar(parcial(g, punto, indice), punto[indice], p, ctx)
    }
}
