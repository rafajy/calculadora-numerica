package es.rafael.calcnumerica.core.opt

import es.rafael.calcnumerica.core.plataforma.toDouble
import java.lang.System
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.deriv.FuncionMultivariable
import es.rafael.calcnumerica.core.linalg.contextoPorOmision
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * **Descenso por el gradiente** con el paso de **Barzilai-Borwein** (Barzilai y Borwein, 1988) y búsqueda lineal **no monótona** de Grippo-Lampariello-Lucidi
 * (Raydan, «The Barzilai and Borwein gradient method for the large scale unconstrained minimization problem», 1997): la dirección es −∇f y el paso inicial
 * α = sᵀs/sᵀy (con s = xₖ − xₖ₋₁, y = ∇fₖ − ∇fₖ₋₁) imita una hessiana escalar. El descenso clásico con paso exacto zigzaguea y necesita decenas de miles de
 * iteraciones en el valle de Rosenbrock; con el paso de B-B (que no es monótono en f) se resuelve en unas cien, de ahí la búsqueda lineal que compara con el
 * máximo de las últimas 10 f. El gradiente es numérico (diferencias centradas) y el primer paso mide 0,1·máx(1, ‖x‖), así que no depende de la escala de f.
 */
object Gradiente {
    private const val MEMORIA = 10

    fun minimizar(f: FuncionMultivariable, x0: DoubleArray, op: OpcionesOptimizacion = OpcionesOptimizacion(), ctx: ContextoCalculo = contextoPorOmision()): Resultado<ResultadoOptimizacion> {
        Validacion.entrada(x0, op)?.let { return Resultado.fallo(it) }
        val o = Objetivo(f, ctx)
        var fx = o.ev(x0)
        if (!fx.isFinite()) return Resultado.fallo(ErrorNumerico.FuncionNoDefinida(null, "f no está definida (o no es finita) en el punto inicial"), evaluaciones = o.evaluaciones)
        val metodo = MetodoId.OPT_GRADIENTE
        val traza = TrazaOpt(listOf("iteración", "f(x)", "‖∇f‖∞", "‖paso‖∞", "α"))
        val x = x0.copyOf()
        var g = Diferencias.gradiente(o, x) ?: return Resultado.fallo(ErrorNumerico.FuncionNoDefinida(null, "f no está definida alrededor del punto inicial: no se puede calcular el gradiente"), evaluaciones = o.evaluaciones)
        val f0 = fx
        val x0Norma = normaInf(x0)
        val historia = ArrayDeque<Double>()
        historia.addLast(fx)
        var alfa = if (norma2(g) == 0.0) 1.0 else 0.1 * max(1.0, norma2(x)) / norma2(g)
        val alfa0 = alfa
        var ultimoPaso = Double.NaN
        for (k in 1..op.maxIteraciones) {
            traza.punto(x)
            if (gradienteRelativo(g, x, fx, f0) <= op.tolerancia && (ultimoPaso.isNaN() || ultimoPaso <= sqrt(op.tolerancia) * (1.0 + normaInf(x)))) {
                return cerrarExito(o, x, fx, f0, k - 1, CriterioParada.ToleranciaRelativa(op.tolerancia), metodo, traza, emptyList(), ctx)
            }
            val d = DoubleArray(x.size) { -g[it] }
            val gd = -g.sumOf { it * it }
            val paso = BusquedaLineal.armijo(o, x, historia.max(), gd, d, alfa)
                ?: return estancado(o, x, fx, g, f0, k - 1, op, metodo, traza, emptyList(), "ningún paso a lo largo de −∇f reduce f (gradiente numérico con ruido, o f no es diferenciable)", ctx)
            val gNuevo = Diferencias.gradiente(o, paso.x)
                ?: return noConverge(o, x, k - 1, op.maxIteraciones, "f no está definida alrededor de x en la iteración $k", traza)
            val s = DoubleArray(x.size) { paso.x[it] - x[it] }
            val y = DoubleArray(x.size) { gNuevo[it] - g[it] }
            val sy = s.indices.sumOf { s[it] * y[it] }
            alfa = if (sy > 0.0) (s.sumOf { it * it } / sy).coerceIn(1e-10 * alfa0, 1e10 * alfa0) else min(alfa * 2.0, 1e10 * alfa0)
            System.arraycopy(paso.x, 0, x, 0, x.size)
            fx = paso.fx
            g = gNuevo
            ultimoPaso = normaInf(s)
            historia.addLast(fx)
            if (historia.size > MEMORIA) historia.removeFirst()
            traza.anotar(k.toDouble(), fx, normaInf(g), ultimoPaso, paso.alfa)
            if (noAcotada(x0Norma, x, fx)) return fallaNoAcotada(o, x, k, op.maxIteraciones, traza)
        }
        return noConverge(o, x, op.maxIteraciones, op.maxIteraciones, "gradiente relativo ${f3(gradienteRelativo(g, x, fx, f0))} frente a la tolerancia ${f3(op.tolerancia)}", traza)
    }
}
