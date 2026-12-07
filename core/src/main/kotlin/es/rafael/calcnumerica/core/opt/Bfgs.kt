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
import kotlin.math.sqrt

/**
 * **BFGS** (Broyden, Fletcher, Goldfarb y Shanno, 1970; Nocedal y Wright, alg. 6.1) con búsqueda lineal de Wolfe fuerte: mantiene una aproximación H de la
 * INVERSA de la hessiana, H ← (I − ρsyᵀ)H(I − ρysᵀ) + ρssᵀ con ρ = 1/yᵀs, que sigue siendo definida positiva porque Wolfe garantiza yᵀs > 0. La dirección es
 * p = −H∇f. H₀ = γI con γ = 0,1·máx(1, ‖x‖)/‖∇f‖ (el primer paso mide 0,1·máx(1, ‖x‖): no depende de la escala de f) y tras el primer paso se reescala a
 * γ = yᵀs/yᵀy (Nocedal y Wright, ec. 6.20). Convergencia superlineal; el gradiente es numérico (diferencias centradas).
 */
object Bfgs {
    fun minimizar(f: FuncionMultivariable, x0: DoubleArray, op: OpcionesOptimizacion = OpcionesOptimizacion(), ctx: ContextoCalculo = contextoPorOmision()): Resultado<ResultadoOptimizacion> {
        Validacion.entrada(x0, op)?.let { return Resultado.fallo(it) }
        val o = Objetivo(f, ctx)
        var fx = o.ev(x0)
        if (!fx.isFinite()) return Resultado.fallo(ErrorNumerico.FuncionNoDefinida(null, "f no está definida (o no es finita) en el punto inicial"), evaluaciones = o.evaluaciones)
        val metodo = MetodoId.OPT_BFGS
        val n = x0.size
        val traza = TrazaOpt(listOf("iteración", "f(x)", "‖∇f‖∞", "‖paso‖∞", "α (Wolfe)"))
        val x = x0.copyOf()
        var g = Diferencias.gradiente(o, x) ?: return Resultado.fallo(ErrorNumerico.FuncionNoDefinida(null, "f no está definida alrededor del punto inicial: no se puede calcular el gradiente"), evaluaciones = o.evaluaciones)
        val f0 = fx
        val x0Norma = normaInf(x0)
        val h = DoubleArray(n * n)
        fun reiniciar(g: DoubleArray) {
            val gamma = if (norma2(g) == 0.0) 1.0 else 0.1 * max(1.0, norma2(x)) / norma2(g)
            java.util.Arrays.fill(h, 0.0)
            for (i in 0 until n) h[i * n + i] = gamma
        }
        reiniciar(g)
        var primera = true
        var reinicios = 0
        var ultimoPaso = Double.NaN
        for (k in 1..op.maxIteraciones) {
            traza.punto(x)
            if (gradienteRelativo(g, x, fx, f0) <= op.tolerancia && (ultimoPaso.isNaN() || ultimoPaso <= sqrt(op.tolerancia) * (1.0 + normaInf(x)))) {
                return cerrarExito(o, x, fx, f0, k - 1, CriterioParada.ToleranciaRelativa(op.tolerancia), metodo, traza, emptyList(), ctx)
            }
            var d = DoubleArray(n) { i -> -(0 until n).sumOf { j -> h[i * n + j] * g[j] } }
            if (!(g.indices.sumOf { g[it] * d[it] } < 0.0)) { reiniciar(g); d = DoubleArray(n) { i -> -h[i * n + i] * g[i] } }
            when (val r = BusquedaLineal.wolfe(o, x, fx, g, d)) {
                is ResultadoBusqueda.NoAcotada -> return fallaNoAcotada(o, x, k, op.maxIteraciones, traza)
                is ResultadoBusqueda.Falla -> {
                    if (reinicios < 3) { reiniciar(g); primera = true; reinicios++; continue }
                    return estancado(o, x, fx, g, f0, k - 1, op, metodo, traza, emptyList(), "la búsqueda lineal de Wolfe no encuentra un paso aceptable (gradiente numérico con ruido, o f no es diferenciable)", ctx)
                }
                is ResultadoBusqueda.Ok -> {
                    val p = r.paso
                    val gNuevo = checkNotNull(p.g)
                    val s = DoubleArray(n) { p.x[it] - x[it] }
                    val y = DoubleArray(n) { gNuevo[it] - g[it] }
                    val sy = s.indices.sumOf { s[it] * y[it] }
                    if (sy > 1e-12 * norma2(s) * norma2(y)) {
                        if (primera) {
                            val gamma = sy / y.sumOf { it * it }
                            java.util.Arrays.fill(h, 0.0)
                            for (i in 0 until n) h[i * n + i] = gamma
                            primera = false
                        }
                        actualizar(h, s, y, sy, n)
                    }
                    System.arraycopy(p.x, 0, x, 0, n)
                    fx = p.fx
                    g = gNuevo
                    ultimoPaso = normaInf(s)
                    traza.anotar(k.toDouble(), fx, normaInf(g), ultimoPaso, p.alfa)
                    if (noAcotada(x0Norma, x, fx)) return fallaNoAcotada(o, x, k, op.maxIteraciones, traza)
                }
            }
        }
        return noConverge(o, x, op.maxIteraciones, op.maxIteraciones, "gradiente relativo ${f3(gradienteRelativo(g, x, fx, f0))} frente a la tolerancia ${f3(op.tolerancia)}", traza)
    }

    /** H ← H − ρ(s(Hy)ᵀ + (Hy)sᵀ) + (ρ²·yᵀHy + ρ)·ssᵀ  (equivale a (I − ρsyᵀ)H(I − ρysᵀ) + ρssᵀ). */
    private fun actualizar(h: DoubleArray, s: DoubleArray, y: DoubleArray, sy: Double, n: Int) {
        val rho = 1.0 / sy
        val hy = DoubleArray(n) { i -> (0 until n).sumOf { j -> h[i * n + j] * y[j] } }
        val yhy = y.indices.sumOf { y[it] * hy[it] }
        val c = rho * rho * yhy + rho
        for (i in 0 until n) for (j in 0 until n) h[i * n + j] += -rho * (s[i] * hy[j] + hy[i] * s[j]) + c * s[i] * s[j]
    }
}
