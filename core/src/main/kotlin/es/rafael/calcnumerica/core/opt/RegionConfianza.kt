package es.rafael.calcnumerica.core.opt

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.linalg.contextoPorOmision
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * **Región de confianza** con hessiana numérica para problemas con cotas (Conn, Gould y Toint, *Trust-Region Methods*, 2000; Nocedal y Wright, cap. 4): en cada
 * iteración se minimiza el modelo cuadrático m(p) = ∇f̃ᵀp + ½pᵀBp en la intersección de la región ‖p‖∞ ≤ Δ con las cotas, que es otra caja, así que el
 * subproblema es un QP con cotas ([SubproblemaQP]); B = H + τI con el menor τ que la hace definida positiva. La razón ρ = (f(x) − f(x + p))/(m(0) − m(p))
 * decide si se acepta el paso y si Δ crece (ρ > ¾ y el paso toca la frontera) o se reduce (ρ < ¼). No hace búsqueda lineal: la región regula el paso.
 */
object RegionConfianza {
    fun minimizar(p: ProblemaRestringido, x0: DoubleArray, op: OpcionesRestringidas = OpcionesRestringidas(), ctx: ContextoCalculo = contextoPorOmision()): Resultado<ResultadoRestringido> {
        validarRestringido(p, x0, op, "La región de confianza", soloCotas = true)?.let { return Resultado.fallo(it) }
        val n = x0.size
        val pi = ProblemaInterno(p, n, ctx)
        var x = pi.proyectar(x0)
        pi.escalar(x)?.let { return Resultado.fallo(it, evaluaciones = pi.evaluaciones) }
        val traza = TrazaOpt(listOf("iteración", "f (normalizada)", "‖gradiente proyectado‖∞", "‖paso‖∞", "Δ"))
        val x0Norma = normaInf(x0)
        var fx = pi.f(x)
        val f0 = fx
        var radio = 0.5 * max(1.0, normaInf(x))
        var ultimo = Double.NaN
        fun noDefinida(k: Int) = Resultado.fallo(ErrorNumerico.FuncionNoDefinida(null, "f no está definida alrededor de x: no se pueden calcular sus derivadas"), Valor.Vector(x), k, pi.evaluaciones, emptyList(), traza.construir())
        for (k in 1..op.maxIteraciones) {
            traza.punto(x)
            ctx.punto()
            val g = pi.gradF(x) ?: return noDefinida(k - 1)
            val pg = DoubleArray(n) { i ->
                val holgura = 1e-12 * (1.0 + kotlin.math.abs(x[i]))
                if ((x[i] <= pi.lo[i] + holgura && g[i] > 0.0) || (x[i] >= pi.hi[i] - holgura && g[i] < 0.0)) 0.0 else g[i]
            }
            val rel = gradienteRelativo(pg, x, fx, f0)
            if (rel <= op.tolerancia && (ultimo.isNaN() || ultimo <= sqrt(op.tolerancia) * (1.0 + normaInf(x)))) {
                return cerrarRestringido(pi, x, k - 1, CriterioParada.ToleranciaRelativa(op.tolerancia), MetodoId.OPT_REGION_CONFIANZA, traza, emptyList(), ultimo, ctx)
            }
            val h = pi.hessianaF(x, fx) ?: return noDefinida(k - 1)
            val bm = definidaPositiva(h, n, g, radio)
            var aceptado = false
            var intentos = 0
            while (!aceptado && intentos++ < 60) {
                if (radio <= 1e-14 * (1.0 + normaInf(x))) {
                    if (rel <= 1000.0 * op.tolerancia) return cerrarRestringido(pi, x, k - 1, CriterioParada.PrecisionMaquina, MetodoId.OPT_REGION_CONFIANZA, traza, emptyList(), ultimo, ctx)
                    return Resultado.fallo(ErrorNumerico.NoConverge(k, op.maxIteraciones, "la región de confianza se redujo hasta el redondeo con gradiente proyectado relativo ${f3(rel)}"), Valor.Vector(x), k, pi.evaluaciones, emptyList(), traza.construir())
                }
                val filas = ArrayList<DoubleArray>()
                val lados = ArrayList<Double>()
                for (i in 0 until n) {
                    filas.add(DoubleArray(n).also { it[i] = 1.0 }); lados.add(min(pi.hi[i] - x[i], radio))
                    filas.add(DoubleArray(n).also { it[i] = -1.0 }); lados.add(-max(pi.lo[i] - x[i], -radio))
                }
                val sol = SubproblemaQP.resolver(bm, g, emptyList(), DoubleArray(0), filas, lados.toDoubleArray())
                if (sol == null) { radio *= 0.25; continue }
                val paso = sol.d
                val pred = -(g.indices.sumOf { g[it] * paso[it] } + 0.5 * (0 until n).sumOf { i -> paso[i] * (0 until n).sumOf { j -> bm[i * n + j] * paso[j] } })
                if (!(pred > 0.0)) {
                    if (rel <= 1000.0 * op.tolerancia) return cerrarRestringido(pi, x, k - 1, CriterioParada.PrecisionMaquina, MetodoId.OPT_REGION_CONFIANZA, traza, emptyList(), ultimo, ctx)
                    radio *= 0.25
                    continue
                }
                // a la cota exacta si el paso la deja a menos del redondeo (si no, el gradiente proyectado no se anularía nunca)
                val xt = pi.proyectar(DoubleArray(n) { i ->
                    val v = x[i] + paso[i]
                    val holgura = 1e-12 * (1.0 + kotlin.math.abs(v))
                    when {
                        pi.lo[i].isFinite() && v - pi.lo[i] <= holgura -> pi.lo[i]
                        pi.hi[i].isFinite() && pi.hi[i] - v <= holgura -> pi.hi[i]
                        else -> v
                    }
                })
                val ft = pi.f(xt)
                val rho = (fx - ft) / pred
                val tamano = normaInf(paso)
                if (rho < 0.25) radio = 0.25 * tamano else if (rho > 0.75 && tamano >= 0.99 * radio) radio *= 2.0
                if (rho > 1e-4 && ft.isFinite()) {
                    ultimo = normaInf(DoubleArray(n) { xt[it] - x[it] })
                    x = xt
                    fx = ft
                    aceptado = true
                    traza.anotar(k.toDouble(), fx, normaInf(pg), ultimo, radio)
                    if (noAcotada(x0Norma, x, fx) || ft == Double.NEGATIVE_INFINITY) return falloNoAcotadaR(pi, x, k, op.maxIteraciones, traza)
                }
            }
            if (!aceptado) return Resultado.fallo(ErrorNumerico.NoConverge(k, op.maxIteraciones, "ningún radio de confianza da un paso que reduzca f"), Valor.Vector(x), k, pi.evaluaciones, emptyList(), traza.construir())
        }
        return Resultado.fallo(ErrorNumerico.NoConverge(op.maxIteraciones, op.maxIteraciones, "tras ${op.maxIteraciones} iteraciones el gradiente proyectado no cumple la tolerancia ${f3(op.tolerancia)}"), Valor.Vector(x), op.maxIteraciones, pi.evaluaciones, emptyList(), traza.construir())
    }

    /**
     * B = H + τI con el menor τ = 0, β/2, β… (β = ‖H‖_F) para el que Cholesky tiene éxito. Si H no es definida positiva, τ ≥ ‖g‖∞/Δ: así el mínimo del modelo
     * convexificado no está mucho más lejos que la región (con H = 0, una función lineal, el paso va a la esquina de la región).
     */
    private fun definidaPositiva(h: DoubleArray, n: Int, g: DoubleArray, radio: Double): DoubleArray {
        val beta = sqrt(h.sumOf { it * it })
        var tau = if ((0 until n).minOf { h[it * n + it] } > 0.0) 0.0 else max(beta / 2.0, normaInf(g) / radio + 1e-300)
        for (i in 0..80) {
            if (Cholesky.factorizar(h, n, tau) != null) return DoubleArray(n * n) { h[it] + if (it / n == it % n) tau else 0.0 }
            tau = max(2.0 * tau, max(beta / 2.0, 1e-300))
        }
        return DoubleArray(n * n) { if (it / n == it % n) max(beta, 1.0) else 0.0 }
    }
}
