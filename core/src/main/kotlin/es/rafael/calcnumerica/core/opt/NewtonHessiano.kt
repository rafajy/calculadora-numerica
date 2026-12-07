package es.rafael.calcnumerica.core.opt

import es.rafael.calcnumerica.core.plataforma.toDouble
import java.lang.System
import es.rafael.calcnumerica.core.common.Aviso
import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.deriv.FuncionMultivariable
import es.rafael.calcnumerica.core.linalg.contextoPorOmision
import kotlin.math.max
import kotlin.math.sqrt

/**
 * **Newton con hessiana numérica** (SPEC §11; Nocedal y Wright, cap. 3.4): en cada iteración se calcula ∇f y la hessiana H por diferencias centradas y se
 * resuelve H·p = −∇f. Si H no es definida positiva se **modifica** sumando τ·I (el menor τ = β/2, β, 2β… para el que la factorización de Cholesky tiene éxito;
 * Nocedal y Wright, alg. 3.3): así p es siempre una dirección de descenso. El paso se acepta con retroceso de Armijo (α = 1 al principio). Converge
 * cuadráticamente cerca de un mínimo con H definida positiva (una cuadrática se resuelve en un paso) y cada iteración cuesta ≈ 2n² evaluaciones de f.
 */
object NewtonHessiano {
    fun minimizar(f: FuncionMultivariable, x0: DoubleArray, op: OpcionesOptimizacion = OpcionesOptimizacion(), ctx: ContextoCalculo = contextoPorOmision()): Resultado<ResultadoOptimizacion> {
        Validacion.entrada(x0, op)?.let { return Resultado.fallo(it) }
        val o = Objetivo(f, ctx)
        var fx = o.ev(x0)
        if (!fx.isFinite()) return Resultado.fallo(ErrorNumerico.FuncionNoDefinida(null, "f no está definida (o no es finita) en el punto inicial"), evaluaciones = o.evaluaciones)
        val metodo = MetodoId.OPT_NEWTON
        val n = x0.size
        val traza = TrazaOpt(listOf("iteración", "f(x)", "‖∇f‖∞", "‖paso‖∞", "τ (modificación de H)"))
        val x = x0.copyOf()
        val f0 = fx
        val x0Norma = normaInf(x0)
        var ultimoPaso = Double.NaN
        var modificadas = 0
        for (k in 1..op.maxIteraciones) {
            traza.punto(x)
            val g = Diferencias.gradiente(o, x) ?: return noConverge(o, x, k - 1, op.maxIteraciones, "f no está definida alrededor de x en la iteración $k", traza)
            if (gradienteRelativo(g, x, fx, f0) <= op.tolerancia && (ultimoPaso.isNaN() || ultimoPaso <= sqrt(op.tolerancia) * (1.0 + normaInf(x)))) {
                return cerrarExito(o, x, fx, f0, k - 1, CriterioParada.ToleranciaRelativa(op.tolerancia), metodo, traza, avisosModificadas(modificadas), ctx)
            }
            val h = Diferencias.hessiana(o, x, fx) ?: return noConverge(o, x, k - 1, op.maxIteraciones, "f no está definida alrededor de x: no se puede calcular la hessiana en la iteración $k", traza)
            val (p, tau) = direccion(h, g, n)
            if (tau > 0.0) modificadas++
            var gd = g.indices.sumOf { g[it] * p[it] }
            var d = p
            if (!(gd < 0.0)) { d = DoubleArray(n) { -g[it] }; gd = -g.sumOf { it * it } }
            val paso = BusquedaLineal.armijo(o, x, fx, gd, d, 1.0)
                ?: return estancado(o, x, fx, g, f0, k - 1, op, metodo, traza, avisosModificadas(modificadas), "ningún paso de Newton reduce f (hessiana numérica con ruido, o f no es dos veces diferenciable)", ctx)
            ultimoPaso = normaInf(DoubleArray(n) { paso.x[it] - x[it] })
            System.arraycopy(paso.x, 0, x, 0, n)
            fx = paso.fx
            traza.anotar(k.toDouble(), fx, normaInf(g), ultimoPaso, tau)
            if (noAcotada(x0Norma, x, fx)) return fallaNoAcotada(o, x, k, op.maxIteraciones, traza)
        }
        return noConverge(o, x, op.maxIteraciones, op.maxIteraciones, "f(x) = ${f3(fx)} tras ${op.maxIteraciones} iteraciones sin cumplir la tolerancia ${f3(op.tolerancia)}", traza)
    }

    private fun avisosModificadas(n: Int): List<Aviso> =
        if (n == 0) emptyList() else listOf(Aviso(CodigoAviso.GENERAL, "En $n iteraciones la hessiana no era definida positiva y se modificó (H + τI) para dar una dirección de descenso."))

    /** p con (H + τI)·p = −g y el τ usado: 0 si H ya es definida positiva. */
    private fun direccion(h: DoubleArray, g: DoubleArray, n: Int): Pair<DoubleArray, Double> {
        val beta = sqrt(h.sumOf { it * it })
        var tau = if ((0 until n).minOf { h[it * n + it] } > 0.0) 0.0 else beta / 2.0
        if (beta == 0.0) return DoubleArray(n) { -g[it] } to 0.0
        for (i in 0..80) {
            val l = Cholesky.factorizar(h, n, tau)
            if (l != null) return Cholesky.resolver(l, n, DoubleArray(n) { -g[it] }) to tau
            tau = max(2.0 * tau, beta / 2.0)
        }
        return DoubleArray(n) { -g[it] } to tau
    }
}

/** Cholesky denso mínimo (n pequeño) de H + τI, por filas; `null` si no es definida positiva. */
internal object Cholesky {
    fun factorizar(h: DoubleArray, n: Int, tau: Double): DoubleArray? {
        val l = DoubleArray(n * n)
        for (j in 0 until n) {
            var d = h[j * n + j] + tau
            for (k in 0 until j) d -= l[j * n + k] * l[j * n + k]
            if (!(d > 1e-300) || !d.isFinite()) return null
            val ljj = sqrt(d)
            l[j * n + j] = ljj
            for (i in j + 1 until n) {
                var s = h[i * n + j]
                for (k in 0 until j) s -= l[i * n + k] * l[j * n + k]
                l[i * n + j] = s / ljj
            }
        }
        return l
    }

    fun resolver(l: DoubleArray, n: Int, b: DoubleArray): DoubleArray {
        val y = DoubleArray(n)
        for (i in 0 until n) { var s = b[i]; for (k in 0 until i) s -= l[i * n + k] * y[k]; y[i] = s / l[i * n + i] }
        val x = DoubleArray(n)
        for (i in n - 1 downTo 0) { var s = y[i]; for (k in i + 1 until n) s -= l[k * n + i] * x[k]; x[i] = s / l[i * n + i] }
        return x
    }
}
