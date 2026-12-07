package es.rafael.calcnumerica.core.nonlinear

import java.lang.System
import es.rafael.calcnumerica.core.common.Aviso
import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.deriv.CampoVectorial
import es.rafael.calcnumerica.core.linalg.LU
import es.rafael.calcnumerica.core.linalg.contextoPorOmision

/**
 * **Broyden amortiguado** (Broyden, 1965; Dennis y Schnabel, alg. 8.1.1): calcula el jacobiano por diferencias centradas UNA vez y después lo actualiza con la
 * modificación de rango 1 «buena» de Broyden, J ← J + ((y − J·s)·sᵀ)/(sᵀs) con s = αδ e y = F(x + s) − F(x), que cumple la ecuación secante J·s = y. Cada
 * iteración cuesta una sola evaluación de F (Newton cuesta 2n + 1) y la convergencia es superlineal. Si la búsqueda lineal falla con un jacobiano
 * actualizado se recalcula por diferencias y se reintenta una vez; si falla con uno recién calculado, es un fallo.
 */
object Broyden {
    fun resolver(f: CampoVectorial, x0: DoubleArray, op: OpcionesNoLineales = OpcionesNoLineales(), ctx: ContextoCalculo = contextoPorOmision()): Resultado<SolucionNoLineal> {
        Validacion.entrada(x0, op)?.let { return Resultado.fallo(it) }
        val ev = Evaluador(f, ctx)
        var fx = ev.ev(x0) ?: return Resultado.fallo(ErrorNumerico.FuncionNoDefinida(null, "F no está definida (o no es finita) en el punto inicial"), evaluaciones = ev.evaluaciones)
        Validacion.cuadrado("Broyden", fx.size, x0.size)?.let { return Resultado.fallo(it) }
        val n = x0.size
        val metodo = MetodoId.NOLINEAL_BROYDEN
        val traza = TrazaNoLineal("α (amortiguación)")
        val normaF0 = normaInf(fx)
        val x = x0.copyOf()
        if (normaF0 == 0.0) return exacto(ev, x, fx, metodo, traza, ctx)
        val avisos = ArrayList<Aviso>()
        var j = JacobianoCentral.calcular(ev, x, ctx) ?: return noConverge(ev, x, 0, op.maxIteraciones, "F no está definida alrededor del punto inicial", traza)
        var fresco = true
        var recalculos = 0
        for (k in 1..op.maxIteraciones) {
            val lu = LU.factorizarDensa(j.copia(), ctx)
            val delta = if (!lu.singular) LU.resolver(lu, DoubleArray(n) { -fx[it] }) else null
            val paso = delta?.let { Pasos.retroceso(ev, x, it, norma2(fx)) }
            if (delta == null || paso == null) {
                if (fresco) {
                    return Pasos.estancado(ev, x, fx, normaF0, k - 1, op, metodo, traza, avisos, "ningún paso reduce ‖F‖₂ con el jacobiano recién calculado: es un mínimo local de ‖F‖ que no es una raíz, o el jacobiano es singular", ctx)
                }
                j = JacobianoCentral.calcular(ev, x, ctx) ?: return noConverge(ev, x, k - 1, op.maxIteraciones, "F no está definida alrededor de x en la iteración $k", traza)
                fresco = true
                recalculos++
                continue
            }
            val (alfa, xn, fn) = paso
            val s = DoubleArray(n) { xn[it] - x[it] }
            val y = DoubleArray(n) { fn[it] - fx[it] }
            val ss = s.sumOf { it * it }
            val js = DoubleArray(n) { r -> (0 until n).sumOf { c -> j[r, c] * s[c] } }
            for (r in 0 until n) for (c in 0 until n) j[r, c] += (y[r] - js[r]) * s[c] / ss
            fresco = false
            System.arraycopy(xn, 0, x, 0, n)
            fx = fn
            val tamano = normaInf(s)
            traza.anotar(k, normaInf(fx), tamano, alfa)
            if (reducido(normaInf(fx), normaF0, op)) {
                if (recalculos > 0) avisos.add(Aviso(CodigoAviso.GENERAL, "El jacobiano se recalculó por diferencias $recalculos vez/veces porque la actualización de Broyden dejó de dar direcciones de descenso."))
                return cerrarExito(ev, x, fx, normaF0, k, CriterioParada.ToleranciaRelativa(op.tolerancia), metodo, traza, avisos, ctx)
            }
            if (tamano <= 4.0 * EPSILON * (1.0 + normaInf(x))) return Pasos.estancado(ev, x, fx, normaF0, k, op, metodo, traza, avisos, "el paso es menor que el redondeo", ctx)
        }
        return noConverge(ev, x, op.maxIteraciones, op.maxIteraciones, "‖F‖∞ = ${f3(normaInf(fx))} frente al residuo inicial ${f3(normaF0)} (se pide una reducción de ${f3(op.tolerancia)})", traza)
    }
}
