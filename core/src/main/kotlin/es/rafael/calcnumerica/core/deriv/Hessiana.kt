package es.rafael.calcnumerica.core.deriv

import es.rafael.calcnumerica.core.formato.formatear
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
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

/**
 * **Hessiana** de `f: ℝⁿ → ℝ` (SPEC §5) por diferencias centradas de precisión 2:
 *
 *     Hᵢᵢ = (f(x + hᵢeᵢ) − 2f(x) + f(x − hᵢeᵢ)) / hᵢ²
 *     Hᵢⱼ = (f(x + hᵢeᵢ + hⱼeⱼ) − f(x + hᵢeᵢ − hⱼeⱼ) − f(x − hᵢeᵢ + hⱼeⱼ) + f(x − hᵢeᵢ − hⱼeⱼ)) / (4hᵢhⱼ)
 *
 * Por omisión hᵢ = ε^(1/4)·max(|xᵢ|, 1): para derivadas segundas el redondeo es ε·|f|/h², así que el paso óptimo es mayor que el del jacobiano.
 * La matriz sale SIMÉTRICA por construcción (se calcula el triángulo superior). El error se estima, como en el [Jacobiano], con h/2.
 *
 * La condición de la hessiana (SPEC §5) necesita la SVD (fase 6B).
 */
object Hessiana {
    const val DIMENSION_MAXIMA = 30
    private const val PRECISION_ACEPTABLE = 1e-4
    private val H_PREDETERMINADO = sqrt(sqrt(Stencil.EPSILON))

    fun calcular(f: FuncionMultivariable, x: DoubleArray, h: Double?, ctx: ContextoCalculo): Resultado<Valor.Matriz> {
        val n = x.size
        if (n == 0 || x.any { !it.isFinite() }) return Resultado.fallo(ErrorNumerico.ParametroInvalido("punto", "hace falta un número finito por variable"))
        if (n > DIMENSION_MAXIMA) return Resultado.fallo(ErrorNumerico.ParametroInvalido("punto", "como máximo $DIMENSION_MAXIMA variables (la hessiana cuesta ~2n² evaluaciones)"))
        if (h != null && (!h.isFinite() || h <= 0.0)) return Resultado.fallo(ErrorNumerico.ParametroInvalido("paso h", "debe ser un número positivo"))
        val inicio = ctx.evaluaciones
        ctx.reservarCeldas(2L * n * n)
        fun ev(v: DoubleArray): Double {
            ctx.punto()
            ctx.contarEvaluaciones(1)
            return f.evaluar(v)
        }
        val f0 = ev(x)
        if (!f0.isFinite()) return Resultado.fallo(ErrorNumerico.FuncionNoDefinida(null, "f no está definida (o no es finita) en el punto"), evaluaciones = ctx.evaluaciones - inicio)

        /** H con el paso `factor·hᵢ`; `null` si f no está definida en algún nodo. */
        fun hess(factor: Double): Pair<DoubleArray, Double>? {
            val hs = DoubleArray(n) { Barrido.pasoEfectivo(x[it], factor * (h ?: (H_PREDETERMINADO * max(abs(x[it]), 1.0)))) }
            val r = DoubleArray(n * n)
            var ruido = 0.0
            fun en(i: Int, si: Double, j: Int, sj: Double): Double {
                val v = x.copyOf()
                v[i] = x[i] + si * hs[i]
                if (j >= 0) v[j] = x[j] + sj * hs[j]
                return ev(v)
            }
            for (i in 0 until n) {
                val fp = en(i, 1.0, -1, 0.0)
                val fm = en(i, -1.0, -1, 0.0)
                if (!fp.isFinite() || !fm.isFinite()) return null
                r[i * n + i] = (fp - 2.0 * f0 + fm) / (hs[i] * hs[i])
                ruido = max(ruido, Stencil.EPSILON * (abs(fp) + 2.0 * abs(f0) + abs(fm)) / (hs[i] * hs[i]))
                for (j in i + 1 until n) {
                    val a = en(i, 1.0, j, 1.0)
                    val b = en(i, 1.0, j, -1.0)
                    val c = en(i, -1.0, j, 1.0)
                    val d = en(i, -1.0, j, -1.0)
                    if (!a.isFinite() || !b.isFinite() || !c.isFinite() || !d.isFinite()) return null
                    val v = (a - b - c + d) / (4.0 * hs[i] * hs[j])
                    r[i * n + j] = v
                    r[j * n + i] = v
                    ruido = max(ruido, Stencil.EPSILON * (abs(a) + abs(b) + abs(c) + abs(d)) / (4.0 * hs[i] * hs[j]))
                }
            }
            return r to ruido
        }

        val (h1, ruido) = hess(1.0) ?: return Resultado.fallo(ErrorNumerico.FuncionNoDefinida(null, "f no está definida en los nodos x ± h·eᵢ ± h·eⱼ"), evaluaciones = ctx.evaluaciones - inicio)
        val h2 = hess(0.5)?.first
        var truncamiento = Double.NaN
        if (h2 != null) {
            truncamiento = 0.0
            for (k in h1.indices) truncamiento = max(truncamiento, abs(h1[k] - h2[k]) * 4.0 / 3.0)
        }
        val error = (if (truncamiento.isNaN()) 0.0 else truncamiento) + ruido
        val norma = h1.maxOf { abs(it) }
        val superada = !truncamiento.isNaN() && (error <= PRECISION_ACEPTABLE * norma || norma <= 10.0 * error && truncamiento <= ruido)
        val avisos = ArrayList<Aviso>()
        avisos.add(Aviso(CodigoAviso.GENERAL, "Diferencias centradas de precisión 2 con " + (h?.let { "h = $it" } ?: "h = ε^(1/4)·max(|xᵢ|, 1) en cada variable") + "."))
        if (!superada) {
            avisos.add(Aviso(CodigoAviso.PRECISION_LIMITADA, "La hessiana no se pudo comprobar con medio paso (error estimado ${"%.1e".formatear(error)} frente a ‖H‖ = ${"%.1e".formatear(norma)}): f puede no ser dos veces derivable en el punto."))
        }
        val matrizResultado = Valor.Matriz(n, n, h1)
        es.rafael.calcnumerica.core.linalg.Condicion.aviso(matrizResultado)?.let { avisos.add(it) }
        return Resultado.exito(
            matrizResultado,
            CriterioParada.PasosFijos(1),
            MetodoId.DERIV_HESSIANA,
            errorEstimado = ErrorEstimado(error, if (norma > 0.0) error / norma else null, OrigenError.DIFERENCIA_ENTRE_MALLAS),
            evaluaciones = ctx.evaluaciones - inicio,
            avisos = avisos,
            comprobacion = Comprobacion("Medio paso (h/2)", superada, if (truncamiento.isNaN()) 0.0 else truncamiento * 3.0 / 4.0),
        )
    }
}
