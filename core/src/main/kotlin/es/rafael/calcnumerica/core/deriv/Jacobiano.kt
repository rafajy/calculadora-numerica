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
import kotlin.math.cbrt
import kotlin.math.max

/**
 * **Jacobiano** de `F: ℝⁿ → ℝᵐ` (SPEC §5) por diferencias centradas de precisión 2: la columna j es
 * `(F(x + hⱼeⱼ) − F(x − hⱼeⱼ)) / (2hⱼ)`, con hⱼ = ε^(1/3)·max(|xⱼ|, 1) por omisión (el que equilibra el truncamiento h²·F‴/6 con el redondeo
 * ε·|F|/h para una F bien escalada) o el [h] pedido para todas. Es ESCALA POR VARIABLE: x = (1e8, 1e-8) no se trata con un único h.
 *
 * El error se estima repitiendo con h/2: el error de J(h) es ≈ |J(h) − J(h/2)|·4/3, más el redondeo. La comprobación posterior es esa
 * misma repetición: pasa si el error estimado es ≤ 1e-4·‖J‖∞ (o la matriz es nula dentro del redondeo).
 *
 * La condición κ₂ del jacobiano (SPEC §5, σ_máx/σ_mín por la SVD de la fase 6B) sale en un aviso.
 */
object Jacobiano {
    private const val PRECISION_ACEPTABLE = 1e-4
    private val H_PREDETERMINADO = cbrt(Stencil.EPSILON)

    fun calcular(f: CampoVectorial, x: DoubleArray, h: Double?, ctx: ContextoCalculo): Resultado<Valor.Matriz> {
        val n = x.size
        if (n == 0 || x.any { !it.isFinite() }) return Resultado.fallo(ErrorNumerico.ParametroInvalido("punto", "hace falta un número finito por variable"))
        if (h != null && (!h.isFinite() || h <= 0.0)) return Resultado.fallo(ErrorNumerico.ParametroInvalido("paso h", "debe ser un número positivo"))
        val inicio = ctx.evaluaciones
        fun ev(v: DoubleArray): DoubleArray? {
            ctx.punto()
            ctx.contarEvaluaciones(1)
            return f.evaluar(v).takeIf { r -> r.all { it.isFinite() } }
        }
        val f0 = ev(x) ?: return Resultado.fallo(ErrorNumerico.FuncionNoDefinida(null, "F no está definida (o no es finita) en el punto"), evaluaciones = ctx.evaluaciones - inicio)
        val m = f0.size
        if (m == 0) return Resultado.fallo(ErrorNumerico.ParametroInvalido("F", "debe devolver al menos una componente"))
        ctx.reservarCeldas(3L * m * n)

        /** J con el paso `factor·hⱼ`: devuelve la matriz (por filas) y el redondeo típico de cada entrada. */
        fun jac(factor: Double): Pair<DoubleArray, DoubleArray>? {
            val j = DoubleArray(m * n)
            val ruido = DoubleArray(m * n)
            for (c in 0 until n) {
                val hc = Barrido.pasoEfectivo(x[c], factor * (h ?: (H_PREDETERMINADO * max(abs(x[c]), 1.0))))
                val mas = x.copyOf().also { it[c] = x[c] + hc }
                val menos = x.copyOf().also { it[c] = x[c] - hc }
                val fp = ev(mas) ?: return null
                val fm = ev(menos) ?: return null
                if (fp.size != m || fm.size != m) return null
                for (r in 0 until m) {
                    j[r * n + c] = (fp[r] - fm[r]) / (2.0 * hc)
                    ruido[r * n + c] = Stencil.EPSILON * (abs(fp[r]) + abs(fm[r])) / (2.0 * hc)
                }
            }
            return j to ruido
        }

        val (j1, ruido) = jac(1.0) ?: return Resultado.fallo(ErrorNumerico.FuncionNoDefinida(null, "F no está definida (o cambia de dimensión) en los puntos x ± h·eⱼ"), evaluaciones = ctx.evaluaciones - inicio)
        val j2 = jac(0.5)?.first
        var truncamiento = Double.NaN
        if (j2 != null) {
            truncamiento = 0.0
            for (k in j1.indices) truncamiento = max(truncamiento, abs(j1[k] - j2[k]) * 4.0 / 3.0)
        }
        val redondeo = ruido.max()
        val error = (if (truncamiento.isNaN()) 0.0 else truncamiento) + redondeo
        val norma = j1.maxOf { abs(it) }
        val superada = !truncamiento.isNaN() && (error <= PRECISION_ACEPTABLE * norma || norma <= 10.0 * error && truncamiento <= redondeo)
        val avisos = ArrayList<Aviso>()
        avisos.add(Aviso(CodigoAviso.GENERAL, "Diferencias centradas de precisión 2 con " + (h?.let { "h = $it" } ?: "h = ε^(1/3)·max(|xⱼ|, 1) en cada variable") + "."))
        if (!superada) {
            avisos.add(Aviso(CodigoAviso.PRECISION_LIMITADA, "El jacobiano no se pudo comprobar con medio paso (error estimado ${"%.1e".formatear(error)} frente a ‖J‖ = ${"%.1e".formatear(norma)}): F puede no ser derivable en el punto."))
        }
        val matrizResultado = Valor.Matriz(m, n, j1)
        es.rafael.calcnumerica.core.linalg.Condicion.aviso(matrizResultado)?.let { avisos.add(it) }
        return Resultado.exito(
            matrizResultado,
            CriterioParada.PasosFijos(1),
            MetodoId.DERIV_JACOBIANO,
            errorEstimado = ErrorEstimado(error, if (norma > 0.0) error / norma else null, OrigenError.DIFERENCIA_ENTRE_MALLAS),
            evaluaciones = ctx.evaluaciones - inicio,
            avisos = avisos,
            comprobacion = Comprobacion("Medio paso (h/2)", superada, if (truncamiento.isNaN()) 0.0 else truncamiento * 3.0 / 4.0),
        )
    }
}
