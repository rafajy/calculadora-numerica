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
 * **Nelder-Mead** (Nelder y Mead, 1965; Lagarias, Reeds, Wright y Wright, «Convergence properties of the Nelder-Mead simplex method in low dimensions», 1998): un
 * símplice de n + 1 puntos que se refleja (ρ = 1), se expande (χ = 2), se contrae (γ = ½) o se encoge (σ = ½) hacia el mejor vértice. No usa derivadas ni
 * guarda ninguna información de curvatura, y por eso puede estancarse en puntos que no son estacionarios (McKinnon, 1998): el punto final se comprueba con el
 * gradiente y la hessiana ([Diagnostico]) y, si no es un mínimo, se dice. El símplice inicial es el de MATLAB (x₀ y x₀ + 5 % en cada coordenada; 0,00025·máx(1, ‖x₀‖)
 * si la coordenada es 0). Se para cuando el tamaño del símplice es ≤ tolerancia·(1 + ‖x‖∞) y la dispersión de f ≤ tolerancia·máx(|f|, |f(x₀)|).
 */
object NelderMead {
    fun minimizar(f: FuncionMultivariable, x0: DoubleArray, op: OpcionesOptimizacion = OpcionesOptimizacion(), ctx: ContextoCalculo = contextoPorOmision()): Resultado<ResultadoOptimizacion> {
        Validacion.entrada(x0, op)?.let { return Resultado.fallo(it) }
        val o = Objetivo(f, ctx)
        val f0 = o.ev(x0)
        if (!f0.isFinite()) return Resultado.fallo(ErrorNumerico.FuncionNoDefinida(null, "f no está definida (o no es finita) en el punto inicial"), evaluaciones = o.evaluaciones)
        val metodo = MetodoId.OPT_NELDER_MEAD
        val n = x0.size
        val traza = TrazaOpt(listOf("iteración", "f(mejor vértice)", "tamaño del símplice", "evaluaciones de f"))
        val x0Norma = normaInf(x0)
        val v = Array(n + 1) { x0.copyOf() }
        for (i in 0 until n) v[i + 1][i] = if (x0[i] != 0.0) x0[i] * 1.05 else 0.00025 * max(1.0, x0Norma)
        val fv = DoubleArray(n + 1) { if (it == 0) f0 else o.ev(v[it]) }
        fun ordenar() {
            val idx = (0..n).sortedBy { fv[it] }
            val vv = idx.map { v[it] }
            val ff = idx.map { fv[it] }
            for (i in 0..n) { v[i] = vv[i]; fv[i] = ff[i] }
        }
        fun tamano(): Double = (1..n).maxOf { i -> (0 until n).maxOf { abs(v[i][it] - v[0][it]) } }
        traza.punto(x0)
        for (k in 1..op.maxIteraciones) {
            ordenar()
            traza.punto(v[0])
            val t = tamano()
            val dispersion = fv[n] - fv[0]
            if (t <= op.tolerancia * (1.0 + normaInf(v[0])) && dispersion <= op.tolerancia * max(abs(fv[0]), abs(f0))) {
                return cerrarExito(o, v[0], fv[0], f0, k - 1, CriterioParada.ToleranciaRelativa(op.tolerancia), metodo, traza, emptyList(), ctx)
            }
            if (!fv[0].isFinite() || noAcotada(x0Norma, v[0], fv[0])) return fallaNoAcotada(o, v[0], k, op.maxIteraciones, traza)
            val c = DoubleArray(n) { j -> (0 until n).sumOf { v[it][j] } / n }
            fun punto(coef: Double) = DoubleArray(n) { c[it] + coef * (v[n][it] - c[it]) }
            val xr = punto(-1.0)
            val fr = o.ev(xr)
            when {
                fr < fv[0] -> {
                    val xe = punto(-2.0)
                    val fe = o.ev(xe)
                    if (fe < fr) { v[n] = xe; fv[n] = fe } else { v[n] = xr; fv[n] = fr }
                }
                fr < fv[n - 1] -> { v[n] = xr; fv[n] = fr }
                else -> {
                    val fuera = fr < fv[n]
                    val xc = if (fuera) punto(-0.5) else punto(0.5)
                    val fc = o.ev(xc)
                    if (if (fuera) fc <= fr else fc < fv[n]) {
                        v[n] = xc; fv[n] = fc
                    } else {
                        for (i in 1..n) { v[i] = DoubleArray(n) { j -> v[0][j] + 0.5 * (v[i][j] - v[0][j]) }; fv[i] = o.ev(v[i]) }
                    }
                }
            }
            traza.anotar(k.toDouble(), fv.min(), t, o.evaluaciones.toDouble())
        }
        ordenar()
        return noConverge(o, v[0], op.maxIteraciones, op.maxIteraciones, "tamaño del símplice ${f3(tamano())} frente a la tolerancia ${f3(op.tolerancia)} (Nelder-Mead puede estancarse sin llegar a un punto estacionario)", traza)
    }
}
