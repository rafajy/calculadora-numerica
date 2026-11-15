package es.rafael.calcnumerica.core.multi

import es.rafael.calcnumerica.core.common.Aviso
import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.Comprobacion
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.deriv.FuncionMultivariable
import es.rafael.calcnumerica.core.interp.FormulaLegible
import es.rafael.calcnumerica.core.quad.Muestreo
import es.rafael.calcnumerica.core.quad.NoDefinidaEn
import es.rafael.calcnumerica.core.quad.NucleoMonteCarlo
import es.rafael.calcnumerica.core.quad.OpcionesMonteCarlo

/**
 * **Integrales dobles y triples por Monte Carlo o Halton** (fase 19F; Press et al., *Numerical Recipes*, §7.7; Niederreiter, *Random Number
 * Generation and Quasi-Monte Carlo Methods*, 1992). La región con límites variables se lleva al cubo unidad con el cambio iterado
 * vⱼ = aⱼ(v₁…vⱼ₋₁) + (bⱼ − aⱼ)·uⱼ (de la variable exterior a la interior), cuyo jacobiano es Π(bⱼ − aⱼ); con el de las coordenadas (r, ρ² sin φ):
 * I = ∫_{(0,1)^d} f(v(u))·J(v)·Π(bⱼ − aⱼ) du, que se estima con la media en N puntos. Su error baja como N^(−½) en CUALQUIER dimensión (por eso
 * es el método de las integrales de muchas variables); Halton (bases 2, 3, 5) converge casi como 1/N si el integrando transformado es suave.
 */
object MonteCarloMultiple {
    fun integrar(
        f: FuncionMultivariable,
        limites: List<Limite>,
        coordenadas: Coordenadas,
        op: OpcionesMonteCarlo,
        ctx: ContextoCalculo = ContextoLimitado(Limites.Predeterminados),
    ): Resultado<ResultadoMultiple> {
        val d = limites.size
        if (d !in 2..3) return Resultado.fallo(ErrorNumerico.ParametroInvalido("dimensión", "solo integrales dobles o triples (hay $d límites)"))
        if (!coordenadas.admite(d)) return Resultado.fallo(ErrorNumerico.ParametroInvalido("coordenadas", "las ${coordenadas.name.lowercase()} son de dimensión ${coordenadas.dimension}, no $d"))
        op.problema()?.let { return Resultado.fallo(it) }
        val v = DoubleArray(d)
        val g = { u: DoubleArray ->
            var peso = 1.0
            for (j in 0 until d) {
                val exteriores = v.copyOf(j)
                val a = limites[j].inferior.evaluar(exteriores)
                val b = limites[j].superior.evaluar(exteriores)
                if (!a.isFinite() || !b.isFinite()) throw NoDefinidaEn(exteriores)
                v[j] = a + (b - a) * u[j]
                peso *= b - a
            }
            f.evaluar(v) * coordenadas.jacobiano(v) * peso
        }
        try {
            val e = NucleoMonteCarlo.estimar(d, op, op.muestreo, ctx, g)
            var evaluaciones = op.muestras.toLong()
            var comprobacion: Comprobacion? = null
            val avisos = arrayListOf(NucleoMonteCarlo.aviso(op.muestreo, op.muestras))
            if (op.comprobar) {
                val otro = if (op.muestreo == Muestreo.HALTON) Muestreo.ALEATORIO else Muestreo.HALTON
                val o = NucleoMonteCarlo.estimar(d, op, otro, ctx, g)
                evaluaciones += op.muestras
                comprobacion = NucleoMonteCarlo.comprobacion(op.muestreo, e.valor, e.error, o.valor, o.error)
                if (!comprobacion.superada) {
                    avisos.add(Aviso(CodigoAviso.PRECISION_LIMITADA, "con el otro muestreo la integral cambia ${FormulaLegible.corto(comprobacion.discrepancia)}, más que el error estimado: ¿un pico estrecho o una varianza enorme?"))
                }
            }
            return Resultado.exito(
                ResultadoMultiple(e.valor, 0, op.muestras.toLong(), 0), CriterioParada.PasosFijos(op.muestras.toLong()), MetodoId.MULTI_MONTE_CARLO,
                errorEstimado = NucleoMonteCarlo.errorEstimado(op.muestreo, e.valor, e.error), iteraciones = 1, evaluaciones = evaluaciones,
                avisos = avisos, comprobacion = comprobacion, traza = NucleoMonteCarlo.traza(e),
            )
        } catch (x: NoDefinidaEn) {
            // el punto es el de las variables de integración ya calculadas (o el punto del cubo si falló el integrando)
            val p = v.copyOf()
            return Resultado.fallo(ErrorNumerico.FuncionNoDefinida(p.firstOrNull(), "el integrando o un límite no está definido (o no es finito) en (${p.joinToString(", ") { FormulaLegible.corto(it) }})"))
        }
    }
}
