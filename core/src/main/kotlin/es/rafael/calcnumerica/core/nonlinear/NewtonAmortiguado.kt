package es.rafael.calcnumerica.core.nonlinear

import java.lang.Math
import java.lang.System
import es.rafael.calcnumerica.core.common.Aviso
import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.deriv.CampoVectorial
import es.rafael.calcnumerica.core.linalg.LU
import es.rafael.calcnumerica.core.linalg.contextoPorOmision

/**
 * **Newton amortiguado** para F(x) = 0 con jacobiano por diferencias centradas (SPEC §10; Dennis y Schnabel, *Numerical Methods for Unconstrained Optimization and
 * Nonlinear Equations*, alg. 6.5.3; Nocedal y Wright, cap. 11): en cada iteración se resuelve J(xₖ)·δ = −F(xₖ) por LU y se avanza x ← x + αδ con el mayor
 * α = 1, ½, ¼… que reduzca ‖F‖₂ (condición de Armijo). Sin amortiguar sería el Newton clásico, de convergencia cuadrática cerca de una raíz regular y
 * divergente lejos de ella; amortiguado, cada paso reduce el residuo.
 *
 * Si J es singular se da un paso de Levenberg-Marquardt (regularizado) y se avisa. Si ningún α reduce ‖F‖ (mínimo local de ‖F‖ que no es raíz, o J singular) es
 * un fallo con la mejor aproximación; nunca un resultado. Exige tantas ecuaciones como incógnitas.
 */
object NewtonAmortiguado {
    fun resolver(f: CampoVectorial, x0: DoubleArray, op: OpcionesNoLineales = OpcionesNoLineales(), ctx: ContextoCalculo = contextoPorOmision()): Resultado<SolucionNoLineal> {
        Validacion.entrada(x0, op)?.let { return Resultado.fallo(it) }
        val ev = Evaluador(f, ctx)
        var fx = ev.ev(x0) ?: return Resultado.fallo(ErrorNumerico.FuncionNoDefinida(null, "F no está definida (o no es finita) en el punto inicial"), evaluaciones = ev.evaluaciones)
        Validacion.cuadrado("Newton", fx.size, x0.size)?.let { return Resultado.fallo(it) }
        val metodo = MetodoId.NOLINEAL_NEWTON
        val traza = TrazaNoLineal("α (amortiguación)")
        val normaF0 = normaInf(fx)
        val x = x0.copyOf()
        if (normaF0 == 0.0) return exacto(ev, x, fx, metodo, traza, ctx)
        val avisos = ArrayList<Aviso>()
        var regularizados = 0
        for (k in 1..op.maxIteraciones) {
            val j = JacobianoCentral.calcular(ev, x, ctx)
                ?: return noConverge(ev, x, k - 1, op.maxIteraciones, "F no está definida alrededor de x en la iteración $k", traza)
            val lu = LU.factorizarDensa(j.copia(), ctx)
            val delta = if (!lu.singular) {
                LU.resolver(lu, DoubleArray(fx.size) { -fx[it] })
            } else {
                regularizados++
                val jtj = Pasos.jtj(j)
                val mu = Math.sqrt(EPSILON) * (0 until jtj.filas).maxOf { jtj[it, it] }.coerceAtLeast(1e-300)
                Pasos.regularizado(jtj, Pasos.jtf(j, fx), mu, ctx)
                    ?: return noConverge(ev, x, k - 1, op.maxIteraciones, "el jacobiano es singular y el paso regularizado también", traza)
            }
            val paso = Pasos.retroceso(ev, x, delta, norma2(fx))
                ?: return Pasos.estancado(ev, x, fx, normaF0, k - 1, op, metodo, traza, avisos, "ningún paso amortiguado reduce ‖F‖₂: es un mínimo local de ‖F‖ que no es una raíz, o el jacobiano es singular", ctx)
            val (alfa, xn, fn) = paso
            val tamano = normaInf(DoubleArray(x.size) { alfa * delta[it] })
            System.arraycopy(xn, 0, x, 0, x.size)
            fx = fn
            traza.anotar(k, normaInf(fx), tamano, alfa)
            if (reducido(normaInf(fx), normaF0, op)) {
                if (regularizados > 0) avisos.add(Aviso(CodigoAviso.JACOBIANO_SINGULAR, "En $regularizados iteraciones el jacobiano era singular y se usó un paso regularizado (Levenberg-Marquardt)."))
                return cerrarExito(ev, x, fx, normaF0, k, CriterioParada.ToleranciaRelativa(op.tolerancia), metodo, traza, avisos, ctx)
            }
            if (tamano <= 4.0 * EPSILON * (1.0 + normaInf(x))) {
                return Pasos.estancado(ev, x, fx, normaF0, k, op, metodo, traza, avisos, "el paso es menor que el redondeo", ctx)
            }
        }
        return noConverge(ev, x, op.maxIteraciones, op.maxIteraciones, "‖F‖∞ = ${f3(normaInf(fx))} frente al residuo inicial ${f3(normaF0)} (se pide una reducción de ${f3(op.tolerancia)})", traza)
    }
}

internal fun vector(x: DoubleArray) = Valor.Vector(x)
