package es.rafael.calcnumerica.core.opt

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.deriv.FuncionMultivariable
import es.rafael.calcnumerica.core.linalg.contextoPorOmision
import kotlin.math.abs
import kotlin.math.max

/**
 * **Búsqueda por coordenadas** (descenso coordenado cíclico, Bertsekas, *Nonlinear Programming*, §1.7) **con aceleración** de Powell (1964) / Hooke y Jeeves (1961):
 * en cada ciclo se minimiza f a lo largo de cada eje, uno tras otro, y después a lo largo del desplazamiento total del ciclo x_fin − x_ini, que sigue los valles
 * oblicuos donde el descenso por ejes puro avanza a pasitos (en el valle de Rosenbrock necesita decenas de miles de ciclos; con la aceleración, unas decenas). No usa
 * derivadas. Cada minimización lineal acota el mínimo expandiendo (×2) y lo refina con Brent. Se para cuando un ciclo mueve x menos de tolerancia·(1 + ‖x‖∞) y baja f
 * menos de tolerancia·máx(|f|, |f(x₀)|).
 */
object Coordenadas {
    fun minimizar(f: FuncionMultivariable, x0: DoubleArray, op: OpcionesOptimizacion = OpcionesOptimizacion(), ctx: ContextoCalculo = contextoPorOmision()): Resultado<ResultadoOptimizacion> {
        Validacion.entrada(x0, op)?.let { return Resultado.fallo(it) }
        val o = Objetivo(f, ctx)
        var fx = o.ev(x0)
        if (!fx.isFinite()) return Resultado.fallo(ErrorNumerico.FuncionNoDefinida(null, "f no está definida (o no es finita) en el punto inicial"), evaluaciones = o.evaluaciones)
        val metodo = MetodoId.OPT_COORDENADAS
        val n = x0.size
        val traza = TrazaOpt(listOf("iteración", "f(x)", "‖desplazamiento del ciclo‖∞", "evaluaciones de f"))
        var x = x0.copyOf()
        val f0 = fx
        val x0Norma = normaInf(x0)
        val paso = DoubleArray(n) { 0.1 * max(1.0, abs(x0[it])) }
        for (k in 1..op.maxIteraciones) {
            traza.punto(x)
            val inicio = x.copyOf()
            val fInicio = fx
            for (i in 0 until n) {
                val e = DoubleArray(n).also { it[i] = 1.0 }
                val r = BusquedaLineal.enRecta(o, x, fx, e, paso[i], ctx) ?: return fallaNoAcotada(o, x, k, op.maxIteraciones, traza)
                if (r.first != 0.0) paso[i] = max(abs(r.first), 1e-6 * max(1.0, abs(x[i])))
                x = r.second
                fx = r.third
            }
            val d = DoubleArray(n) { x[it] - inicio[it] }
            if (normaInf(d) > 0.0) {
                val r = BusquedaLineal.enRecta(o, x, fx, d, 1.0, ctx) ?: return fallaNoAcotada(o, x, k, op.maxIteraciones, traza)
                if (r.third < fx) { x = r.second; fx = r.third }
            }
            val desplazamiento = normaInf(DoubleArray(n) { x[it] - inicio[it] })
            traza.anotar(k.toDouble(), fx, desplazamiento, o.evaluaciones.toDouble())
            if (noAcotada(x0Norma, x, fx)) return fallaNoAcotada(o, x, k, op.maxIteraciones, traza)
            if (desplazamiento <= op.tolerancia * (1.0 + normaInf(x)) && fInicio - fx <= op.tolerancia * max(abs(fx), abs(f0))) {
                return cerrarExito(o, x, fx, f0, k, CriterioParada.ToleranciaRelativa(op.tolerancia), metodo, traza, emptyList(), ctx)
            }
        }
        return noConverge(o, x, op.maxIteraciones, op.maxIteraciones, "f(x) = ${f3(fx)} tras ${op.maxIteraciones} ciclos sin cumplir la tolerancia ${f3(op.tolerancia)}", traza)
    }
}
