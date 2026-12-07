package es.rafael.calcnumerica.core.nonlinear

import java.lang.System
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.deriv.CampoVectorial
import es.rafael.calcnumerica.core.linalg.contextoPorOmision
import kotlin.math.max

/**
 * **Levenberg-Marquardt** (Levenberg, 1944; Marquardt, 1963; actualización de μ de Nielsen, «Damping parameter in Marquardt's method», 1999) para F(x) = 0 con
 * m ≥ n ecuaciones: resuelve (JᵀJ + μI)·δ = −JᵀF, que interpola entre Gauss-Newton (μ → 0) y el descenso por el gradiente (μ grande). La razón de ganancia
 * ρ = (‖F‖² − ‖F(x+δ)‖²)/(δᵀ(μδ − JᵀF)) decide si se acepta el paso y cómo cambia μ; μ₀ = 10⁻³·máx(JᵀJ)ᵢᵢ, así que no depende de la escala de F.
 *
 * Es el único método que admite MÁS ecuaciones que incógnitas (minimiza ‖F‖₂). Si el gradiente JᵀF se anula con F ≠ 0 es un mínimo local de ‖F‖ que NO es una
 * raíz: fallo, no resultado.
 */
object LevenbergMarquardt {
    fun resolver(f: CampoVectorial, x0: DoubleArray, op: OpcionesNoLineales = OpcionesNoLineales(), ctx: ContextoCalculo = contextoPorOmision()): Resultado<SolucionNoLineal> {
        Validacion.entrada(x0, op)?.let { return Resultado.fallo(it) }
        val ev = Evaluador(f, ctx)
        var fx = ev.ev(x0) ?: return Resultado.fallo(ErrorNumerico.FuncionNoDefinida(null, "F no está definida (o no es finita) en el punto inicial"), evaluaciones = ev.evaluaciones)
        val n = x0.size
        if (fx.size < n) return Resultado.fallo(ErrorNumerico.ProblemaIncompatible("el sistema tiene ${fx.size} ecuaciones y $n incógnitas: Levenberg-Marquardt necesita al menos tantas ecuaciones como incógnitas"))
        val metodo = MetodoId.NOLINEAL_LM
        val traza = TrazaNoLineal("μ (amortiguación)")
        val normaF0 = normaInf(fx)
        val x = x0.copyOf()
        if (normaF0 == 0.0) return exacto(ev, x, fx, metodo, traza, ctx)
        var nu = 2.0
        var mu = -1.0
        for (k in 1..op.maxIteraciones) {
            val j = JacobianoCentral.calcular(ev, x, ctx) ?: return noConverge(ev, x, k - 1, op.maxIteraciones, "F no está definida alrededor de x en la iteración $k", traza)
            val jtj = Pasos.jtj(j)
            val g = Pasos.jtf(j, fx)
            val maxDiag = (0 until n).maxOf { jtj[it, it] }.coerceAtLeast(1e-300)
            if (mu < 0.0) mu = 1e-3 * maxDiag
            if (normaInf(g) <= 1e-14 * max(norma2(fx), 1e-300) * kotlin.math.sqrt(maxDiag)) {
                return Pasos.estancado(ev, x, fx, normaF0, k - 1, op, metodo, traza, emptyList(), "el gradiente JᵀF se anula con F ≠ 0: es un mínimo local de ‖F‖₂ que no es una raíz", ctx)
            }
            var aceptado = false
            var intentos = 0
            while (!aceptado && intentos < 60) {
                intentos++
                ctx.punto()
                val delta = Pasos.regularizado(jtj, g, mu, ctx)
                if (delta == null) { mu *= nu; nu *= 2.0; continue }
                val tamano = normaInf(delta)
                if (tamano <= 4.0 * EPSILON * (1.0 + normaInf(x))) {
                    return Pasos.estancado(ev, x, fx, normaF0, k - 1, op, metodo, traza, emptyList(), "el paso es menor que el redondeo", ctx)
                }
                val xt = DoubleArray(n) { x[it] + delta[it] }
                val ft = ev.ev(xt)
                val prediccion = (0 until n).sumOf { delta[it] * (mu * delta[it] - g[it]) }
                val antes = fx.sumOf { it * it }
                val rho = if (ft != null && prediccion > 0.0) (antes - ft.sumOf { it * it }) / prediccion else -1.0
                if (rho > 0.0 && ft != null) {
                    System.arraycopy(xt, 0, x, 0, n)
                    fx = ft
                    val t = 2.0 * rho - 1.0
                    mu *= max(1.0 / 3.0, 1.0 - t * t * t)
                    nu = 2.0
                    aceptado = true
                    traza.anotar(k, normaInf(fx), tamano, mu)
                } else {
                    mu *= nu
                    nu *= 2.0
                }
            }
            if (!aceptado) return Pasos.estancado(ev, x, fx, normaF0, k - 1, op, metodo, traza, emptyList(), "ningún valor de μ da un paso que reduzca ‖F‖₂: es un mínimo local de ‖F‖ que no es una raíz", ctx)
            if (reducido(normaInf(fx), normaF0, op)) return cerrarExito(ev, x, fx, normaF0, k, CriterioParada.ToleranciaRelativa(op.tolerancia), metodo, traza, emptyList(), ctx)
        }
        return noConverge(ev, x, op.maxIteraciones, op.maxIteraciones, "‖F‖∞ = ${f3(normaInf(fx))} frente al residuo inicial ${f3(normaF0)} (se pide una reducción de ${f3(op.tolerancia)})", traza)
    }
}
