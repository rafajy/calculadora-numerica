package es.rafael.calcnumerica.core.deriv

import es.rafael.calcnumerica.core.formato.formatearRaiz
import es.rafael.calcnumerica.core.common.Aviso
import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.Comprobacion
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorEstimado
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.OrigenError
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.expr.Analizado
import es.rafael.calcnumerica.core.expr.Analiticidad
import es.rafael.calcnumerica.core.expr.CompiladorComplejo
import es.rafael.calcnumerica.core.expr.CompiladorReal
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.core.expr.ModoAngulo
import es.rafael.calcnumerica.core.roots.FuncionEscalar
import kotlin.math.abs
import kotlin.math.max

/**
 * **Derivación por paso complejo** (SPEC §5: «solo si la expresión es analítica»). Si f es real en el eje real y analítica, entonces
 *
 *     f(x + ih) = f(x) + i·h·f′(x) − h²·f″(x)/2 − …    ⇒    f′(x) ≈ Im f(x + ih) / h
 *
 * Aquí NO hay resta de dos números casi iguales, así que h puede ser minúsculo (1e-20) y el error de truncamiento O(h²) desaparece: la
 * derivada sale con precisión de máquina (Lyness y Moler, «Numerical differentiation of analytic functions», *SIAM J. Numer. Anal.* 4(2),
 * 1967; Squire y Trapp, «Using complex variables to estimate derivatives of real functions», *SIAM Review* 40(1), 1998).
 *
 * Se rechaza una expresión no analítica (`abs`, `floor`, `max`, `mod`, `!`…) con un error que dice cuál es la culpable. Se comprueba que
 * la parte real de f(x + ih) coincide con f(x) (si no, la rama compleja difiere de la real) y, como comprobación posterior, la derivada se
 * contrasta con diferencias finitas centradas de precisión 4 con paso automático.
 */
object PasoComplejo {
    /** El paso imaginario: el error de truncamiento es ≈ h²·|f‴|/6 ≈ 1e-40, muy por debajo de la precisión de máquina. */
    const val H = 1e-20

    fun derivar(
        fuente: String,
        variables: List<String>,
        punto: DoubleArray,
        indice: Int,
        contexto: Contexto,
        ctx: ContextoCalculo,
        modoAngulo: ModoAngulo = contexto.modoAngulo,
    ): Resultado<Valor.Escalar> {
        if (variables.isEmpty() || variables.toSet().size != variables.size) return Resultado.fallo(ErrorNumerico.ParametroInvalido("variables", "hace falta al menos una variable, sin repetir"))
        if (punto.size != variables.size || punto.any { !it.isFinite() }) return Resultado.fallo(ErrorNumerico.ParametroInvalido("punto", "hace falta un número finito por variable (${variables.size})"))
        if (indice !in variables.indices) return Resultado.fallo(ErrorNumerico.ParametroInvalido("variable", "la variable ${indice + 1} no existe"))
        val inicio = ctx.evaluaciones

        val informe = when (val a = Analiticidad.analizar(fuente, variables, contexto)) {
            is Analizado.Ok -> a.valor
            is Analizado.Error -> return Resultado.fallo(a.error)
        }
        if (!informe.analitica) {
            return Resultado.fallo(
                ErrorNumerico.ParametroInvalido(
                    "expresión",
                    "no es analítica (${informe.noAnaliticas.joinToString(", ")}): el paso complejo no vale; usa diferencias finitas o Richardson",
                ),
            )
        }
        val fc = when (val c = CompiladorComplejo.compilar(fuente, variables, contexto, modoAngulo)) {
            is Analizado.Ok -> c.valor
            is Analizado.Error -> return Resultado.fallo(c.error)
        }
        val ceros = DoubleArray(punto.size)
        val f0 = fc.evaluar(punto, ceros, ctx)
        if (f0 == null || abs(f0[1]) > 1e-12 * max(1.0, abs(f0[0]))) {
            return Resultado.fallo(ErrorNumerico.FuncionNoDefinida(punto[indice], "f no está definida (o no es real) en el punto"), evaluaciones = ctx.evaluaciones - inicio)
        }
        val im = DoubleArray(punto.size).also { it[indice] = H }
        val v = fc.evaluar(punto, im, ctx)
            ?: return Resultado.fallo(ErrorNumerico.FuncionNoDefinida(punto[indice], "f no está definida en x + ih (¿en el corte de una rama compleja?)"), evaluaciones = ctx.evaluaciones - inicio)
        if (abs(v[0] - f0[0]) > 1e-10 * max(1.0, abs(f0[0]))) {
            return Resultado.fallo(
                ErrorNumerico.ProblemaIncompatible("la parte real de f(x + ih) no coincide con f(x): la rama compleja de la expresión difiere de la real, el paso complejo no vale"),
                evaluaciones = ctx.evaluaciones - inicio,
            )
        }
        val d = v[1] / H
        if (!d.isFinite()) return Resultado.fallo(ErrorNumerico.ResultadoNoFinito("la derivada no es finita"), evaluaciones = ctx.evaluaciones - inicio)

        // comprobación posterior: diferencias finitas centradas de precisión 4, paso automático, sobre la misma expresión real
        var comprobacion: Comprobacion? = null
        val avisos = ArrayList<Aviso>()
        val fr = (CompiladorReal.compilar(fuente, variables, contexto, modoAngulo) as? Analizado.Ok)?.valor
        if (fr != null) {
            val parcial = FuncionEscalar { t ->
                val x = punto.copyOf()
                x[indice] = t
                fr.evaluar(x)
            }
            val fd = Derivacion.derivar(parcial, punto[indice], ParametrosDerivada(1, Esquema.CENTRADA, 4), ctx)
            if (fd is Resultado.Exito<Valor.Escalar>) {
                val dfd = fd.valor.valor
                val tolerancia = max(10.0 * (fd.errorEstimado?.absoluto ?: 0.0), 1e-6 * abs(d))
                val discrepancia = abs(d - dfd)
                comprobacion = Comprobacion("Diferencias finitas centradas de precisión 4", discrepancia <= tolerancia, discrepancia)
                if (discrepancia > tolerancia) {
                    avisos.add(Aviso(CodigoAviso.PRECISION_LIMITADA, "El paso complejo (${"%.12g".formatearRaiz(d)}) y las diferencias finitas (${"%.12g".formatearRaiz(dfd)}) no coinciden: revisa la expresión."))
                }
            }
        }
        if (informe.conCortes.isNotEmpty()) {
            avisos.add(Aviso(CodigoAviso.GENERAL, "La expresión usa funciones con corte de rama (${informe.conCortes.joinToString(", ")}): el resultado es válido porque f es real en el punto."))
        }
        return Resultado.exito(
            Valor.Escalar(d),
            CriterioParada.PasosFijos(1),
            MetodoId.DERIV_PASO_COMPLEJO,
            errorEstimado = ErrorEstimado(4.0 * Stencils.EpsilonPublico * abs(d), null, OrigenError.COTA_TEORICA),
            evaluaciones = ctx.evaluaciones - inicio,
            avisos = avisos,
            comprobacion = comprobacion,
        )
    }
}
