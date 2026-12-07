package es.rafael.calcnumerica.core.nonlinear

import java.lang.System
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.deriv.CampoVectorial
import es.rafael.calcnumerica.core.linalg.LU
import es.rafael.calcnumerica.core.linalg.contextoPorOmision
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * **Dogleg de Powell** (Powell, 1970; Nocedal y Wright, §4.1 y §11.2) para F(x) = 0 cuadrado: región de confianza ‖p‖₂ ≤ Δ sobre el modelo lineal
 * ‖F + J·p‖₂². El paso es el de Newton p_N = −J⁻¹F si cabe en la región; si no, el punto del «camino de pata de perro» que va del punto de Cauchy
 * (el mínimo del modelo a lo largo de −JᵀF) a p_N y cruza la frontera. La razón ρ = (‖F‖² − ‖F(x+p)‖²)/(‖F‖² − ‖F+Jp‖²) acepta o rechaza el paso y
 * agranda (ρ > ¾) o encoge (ρ < ¼) Δ. Si J es singular se usa solo el punto de Cauchy.
 */
object Dogleg {
    fun resolver(f: CampoVectorial, x0: DoubleArray, op: OpcionesNoLineales = OpcionesNoLineales(), ctx: ContextoCalculo = contextoPorOmision()): Resultado<SolucionNoLineal> {
        Validacion.entrada(x0, op)?.let { return Resultado.fallo(it) }
        val ev = Evaluador(f, ctx)
        var fx = ev.ev(x0) ?: return Resultado.fallo(ErrorNumerico.FuncionNoDefinida(null, "F no está definida (o no es finita) en el punto inicial"), evaluaciones = ev.evaluaciones)
        Validacion.cuadrado("el dogleg", fx.size, x0.size)?.let { return Resultado.fallo(it) }
        val n = x0.size
        val metodo = MetodoId.NOLINEAL_DOGLEG
        val traza = TrazaNoLineal("Δ (radio de confianza)")
        val normaF0 = normaInf(fx)
        val x = x0.copyOf()
        if (normaF0 == 0.0) return exacto(ev, x, fx, metodo, traza, ctx)
        var radio = -1.0
        for (k in 1..op.maxIteraciones) {
            val j = JacobianoCentral.calcular(ev, x, ctx) ?: return noConverge(ev, x, k - 1, op.maxIteraciones, "F no está definida alrededor de x en la iteración $k", traza)
            val g = Pasos.jtf(j, fx)
            val lu = LU.factorizarDensa(j.copia(), ctx)
            val newton = if (!lu.singular) LU.resolver(lu, DoubleArray(n) { -fx[it] }) else null
            val jg = Pasos.jp(j, g)
            val gg = g.sumOf { it * it }
            val jgjg = jg.sumOf { it * it }
            if (gg == 0.0) return Pasos.estancado(ev, x, fx, normaF0, k - 1, op, metodo, traza, emptyList(), "el gradiente JᵀF se anula con F ≠ 0: es un mínimo local de ‖F‖₂ que no es una raíz", ctx)
            val cauchy = DoubleArray(n) { -(gg / jgjg) * g[it] }
            if (radio < 0.0) radio = newton?.let { min(norma2(it), max(1.0, norma2(x))) } ?: 0.5 * norma2(cauchy)
            var aceptado = false
            var intentos = 0
            while (!aceptado && intentos < 60) {
                intentos++
                ctx.punto()
                val p = camino(newton, cauchy, radio)
                val tamano = normaInf(p)
                if (tamano <= 4.0 * EPSILON * (1.0 + normaInf(x)) || radio <= 1e-14 * (1.0 + norma2(x))) {
                    return Pasos.estancado(ev, x, fx, normaF0, k - 1, op, metodo, traza, emptyList(), "la región de confianza se redujo hasta el redondeo sin encontrar un paso que reduzca ‖F‖₂", ctx)
                }
                val xt = DoubleArray(n) { x[it] + p[it] }
                val ft = ev.ev(xt)
                val modelo = Pasos.jp(j, p).let { jp -> DoubleArray(n) { fx[it] + jp[it] } }
                val prediccion = fx.sumOf { it * it } - modelo.sumOf { it * it }
                val rho = if (ft != null && prediccion > 0.0) (fx.sumOf { it * it } - ft.sumOf { it * it }) / prediccion else -1.0
                if (rho < 0.25) radio *= 0.25 else if (rho > 0.75 && norma2(p) >= 0.99 * radio) radio *= 2.0
                if (rho > 1e-4 && ft != null) {
                    System.arraycopy(xt, 0, x, 0, n)
                    fx = ft
                    aceptado = true
                    traza.anotar(k, normaInf(fx), tamano, radio)
                }
            }
            if (!aceptado) return Pasos.estancado(ev, x, fx, normaF0, k - 1, op, metodo, traza, emptyList(), "ningún radio de confianza da un paso que reduzca ‖F‖₂", ctx)
            if (reducido(normaInf(fx), normaF0, op)) return cerrarExito(ev, x, fx, normaF0, k, CriterioParada.ToleranciaRelativa(op.tolerancia), metodo, traza, emptyList(), ctx)
        }
        return noConverge(ev, x, op.maxIteraciones, op.maxIteraciones, "‖F‖∞ = ${f3(normaInf(fx))} frente al residuo inicial ${f3(normaF0)} (se pide una reducción de ${f3(op.tolerancia)})", traza)
    }

    /** El paso del camino de pata de perro con radio [radio]: Newton si cabe, Cauchy truncado si no llega, o el punto de la recta Cauchy→Newton sobre la frontera. */
    private fun camino(newton: DoubleArray?, cauchy: DoubleArray, radio: Double): DoubleArray {
        if (newton != null && norma2(newton) <= radio) return newton
        val nc = norma2(cauchy)
        if (newton == null || nc >= radio) return DoubleArray(cauchy.size) { cauchy[it] * (radio / nc) }
        // |c + τ(n − c)|² = Δ²  con τ ∈ [0, 1]
        val d = DoubleArray(cauchy.size) { newton[it] - cauchy[it] }
        val a = d.sumOf { it * it }
        val b = 2.0 * (0 until d.size).sumOf { cauchy[it] * d[it] }
        val c = nc * nc - radio * radio
        val tau = (-b + sqrt(max(b * b - 4.0 * a * c, 0.0))) / (2.0 * a)
        return DoubleArray(cauchy.size) { cauchy[it] + tau * d[it] }
    }
}
