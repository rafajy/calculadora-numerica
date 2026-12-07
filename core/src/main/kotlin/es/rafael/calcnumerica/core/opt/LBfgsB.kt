package es.rafael.calcnumerica.core.opt

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.linalg.contextoPorOmision
import kotlin.math.abs
import kotlin.math.cbrt
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * El motor de **L-BFGS con cotas** (variante proyectada): minimiza una función φ dentro de la caja l ≤ x ≤ u. Lo usan [LBfgsB] directamente y, como resolvedor de
 * los subproblemas, la penalización, el Lagrangiano aumentado y la restauración de factibilidad.
 *
 * En cada iteración se calcula el gradiente (diferencias centradas, o de un lado junto a una cota) y el **gradiente proyectado** (0 en las variables que están en una
 * cota y cuyo gradiente empuja hacia fuera); las variables «fijas» no se mueven y en las libres la dirección es la de L-BFGS (recursión de dos lazos con las 8 últimas
 * parejas s, y; Nocedal, 1980), con escala γ = sᵀy/yᵀy. El paso se proyecta sobre la caja y se acepta con retroceso de Armijo sobre el camino proyectado (Bertsekas,
 * «Projected Newton methods», 1982). No es el punto de Cauchy generalizado de Byrd, Lu, Nocedal y Zhu (1995), pero conserva su idea: métrica de cuasi-Newton en las
 * variables libres y proyección en las fijas. Converge cuando el gradiente proyectado relativo ≤ tolerancia y el último paso es pequeño.
 */
internal object NucleoCotas {
    enum class Estado { CONVERGIDO, ESTANCADO, NO_ACOTADA, NO_DEFINIDA, MAX_ITER }

    class Salida(val estado: Estado, val x: DoubleArray, val fx: Double, val iteraciones: Int, val pasoFinal: Double, val gradienteProyectado: Double)

    private const val MEMORIA = 8
    private val H = cbrt(2.220446049250313E-16)

    fun minimizar(
        phi: (DoubleArray) -> Double, x0: DoubleArray, lo: DoubleArray, hi: DoubleArray, tol: Double, maxIter: Int, ctx: ContextoCalculo, traza: TrazaOpt? = null,
        /** El gradiente de φ si se conoce mejor que por diferencias (p. ej. a partir de los de f y de las restricciones, sin derivar a través de un máx(0, ·)). */
        gradienteDado: ((DoubleArray) -> DoubleArray?)? = null,
    ): Salida {
        val n = x0.size
        fun p(v: DoubleArray) = DoubleArray(n) { min(max(v[it], lo[it]), hi[it]) }
        fun ev(v: DoubleArray): Double = phi(v).let { if (it.isNaN()) Double.POSITIVE_INFINITY else it }
        fun gradiente(v: DoubleArray, fv: Double): DoubleArray? {
            if (gradienteDado != null) return gradienteDado(v)?.takeIf { g -> g.all { it.isFinite() } }
            val g = DoubleArray(n)
            for (i in 0 until n) {
                ctx.punto()
                val h = H * max(abs(v[i]), 1.0)
                val vi = v[i]
                v[i] = vi + h; val fp = ev(v); val hp = v[i] - vi
                v[i] = vi - h; val fm = ev(v); val hm = vi - v[i]
                v[i] = vi
                g[i] = when {
                    fp.isFinite() && fm.isFinite() -> (fp - fm) / (hp + hm)
                    fp.isFinite() -> (fp - fv) / hp
                    fm.isFinite() -> (fv - fm) / hm
                    else -> return null
                }
            }
            return g
        }
        var x = p(x0)
        var fx = ev(x)
        if (!fx.isFinite()) return Salida(Estado.NO_DEFINIDA, x, fx, 0, Double.NaN, Double.NaN)
        val f0 = fx
        val x0Norma = normaInf(x0)
        var g = gradiente(x, fx) ?: return Salida(Estado.NO_DEFINIDA, x, fx, 0, Double.NaN, Double.NaN)
        val ss = ArrayDeque<DoubleArray>()
        val yy = ArrayDeque<DoubleArray>()
        var ultimoPaso = Double.NaN
        fun proyectado(v: DoubleArray, gv: DoubleArray) = DoubleArray(n) { i ->
            val holgura = 1e-12 * (1.0 + abs(v[i]))
            val enInf = v[i] <= lo[i] + holgura && gv[i] > 0.0
            val enSup = v[i] >= hi[i] - holgura && gv[i] < 0.0
            if (enInf || enSup) 0.0 else gv[i]
        }
        for (k in 1..maxIter) {
            ctx.punto()
            traza?.punto(x)
            val pg = proyectado(x, g)
            val rel = gradienteRelativo(pg, x, fx, f0)
            if (rel <= tol && (ultimoPaso.isNaN() || ultimoPaso <= sqrt(tol) * (1.0 + normaInf(x)))) return Salida(Estado.CONVERGIDO, x, fx, k - 1, ultimoPaso, normaInf(pg))
            val libre = BooleanArray(n) { pg[it] != 0.0 || (x[it] > lo[it] && x[it] < hi[it]) }
            // L-BFGS de dos lazos sobre las variables libres
            val q = DoubleArray(n) { if (libre[it]) pg[it] else 0.0 }
            val alfas = DoubleArray(ss.size)
            val rhos = DoubleArray(ss.size)
            for (j in ss.indices.reversed()) {
                val s = ss[j]; val y = yy[j]
                val sy = (0 until n).sumOf { if (libre[it]) s[it] * y[it] else 0.0 }
                rhos[j] = if (sy > 0.0) 1.0 / sy else 0.0
                alfas[j] = rhos[j] * (0 until n).sumOf { if (libre[it]) s[it] * q[it] else 0.0 }
                for (i in 0 until n) if (libre[i]) q[i] -= alfas[j] * y[i]
            }
            val gamma = if (ss.isNotEmpty()) {
                val s = ss.last(); val y = yy.last()
                val sy = (0 until n).sumOf { if (libre[it]) s[it] * y[it] else 0.0 }
                val y2 = (0 until n).sumOf { if (libre[it]) y[it] * y[it] else 0.0 }
                if (sy > 0.0 && y2 > 0.0) sy / y2 else 0.1 * max(1.0, norma2(x)) / max(norma2(pg), 1e-300)
            } else {
                0.1 * max(1.0, norma2(x)) / max(norma2(pg), 1e-300)
            }
            for (i in 0 until n) q[i] *= gamma
            for (j in ss.indices) {
                val s = ss[j]; val y = yy[j]
                val beta = rhos[j] * (0 until n).sumOf { if (libre[it]) y[it] * q[it] else 0.0 }
                for (i in 0 until n) if (libre[i]) q[i] += s[i] * (alfas[j] - beta)
            }
            var d = DoubleArray(n) { if (libre[it]) -q[it] else 0.0 }
            if (!((0 until n).sumOf { pg[it] * d[it] } < 0.0)) {
                val esc = 0.1 * max(1.0, norma2(x)) / max(norma2(pg), 1e-300)
                d = DoubleArray(n) { -esc * pg[it] }
                ss.clear(); yy.clear()
            }
            // retroceso de Armijo sobre el camino proyectado
            var alfa = 1.0
            var xt: DoubleArray? = null
            var ft = 0.0
            while (alfa >= 1e-14) {
                val cand = p(DoubleArray(n) { x[it] + alfa * d[it] })
                val fc = ev(cand)
                val descenso = (0 until n).sumOf { g[it] * (cand[it] - x[it]) }
                if (fc == Double.NEGATIVE_INFINITY) return Salida(Estado.NO_ACOTADA, cand, fc, k, Double.NaN, Double.NaN)
                if (fc <= fx + 1e-4 * descenso && descenso < 0.0) { xt = cand; ft = fc; break }
                alfa *= 0.5
            }
            if (xt == null) return Salida(if (rel <= 1000.0 * tol) Estado.CONVERGIDO else Estado.ESTANCADO, x, fx, k - 1, ultimoPaso, normaInf(pg))
            val gt = gradiente(xt, ft) ?: return Salida(Estado.NO_DEFINIDA, xt, ft, k, Double.NaN, Double.NaN)
            val s = DoubleArray(n) { xt[it] - x[it] }
            val y = DoubleArray(n) { gt[it] - g[it] }
            val sy = s.indices.sumOf { s[it] * y[it] }
            if (sy > 1e-10 * norma2(s) * norma2(y)) {
                ss.addLast(s); yy.addLast(y)
                if (ss.size > MEMORIA) { ss.removeFirst(); yy.removeFirst() }
            }
            ultimoPaso = normaInf(s)
            x = xt
            fx = ft
            g = gt
            traza?.anotar(k.toDouble(), fx, normaInf(proyectado(x, g)), ultimoPaso, alfa)
            if (noAcotada(x0Norma, x, fx)) return Salida(Estado.NO_ACOTADA, x, fx, k, ultimoPaso, Double.NaN)
        }
        return Salida(Estado.MAX_ITER, x, fx, maxIter, ultimoPaso, normaInf(proyectado(x, g)))
    }
}

/**
 * **L-BFGS con cotas** (SPEC §11): minimiza f con l ≤ x ≤ u (solo cotas) con el motor [NucleoCotas] sobre f normalizada. La solución pasa la comprobación KKT, que
 * aquí da también los multiplicadores de las cotas activas.
 */
object LBfgsB {
    fun minimizar(p: ProblemaRestringido, x0: DoubleArray, op: OpcionesRestringidas = OpcionesRestringidas(), ctx: ContextoCalculo = contextoPorOmision()): Resultado<ResultadoRestringido> {
        validarRestringido(p, x0, op, "L-BFGS-B", soloCotas = true)?.let { return Resultado.fallo(it) }
        val pi = ProblemaInterno(p, x0.size, ctx)
        val xp = pi.proyectar(x0)
        pi.escalar(xp)?.let { return Resultado.fallo(it, evaluaciones = pi.evaluaciones) }
        val traza = TrazaOpt(listOf("iteración", "f (normalizada)", "‖gradiente proyectado‖∞", "‖paso‖∞", "α"))
        val r = NucleoCotas.minimizar(pi::f, xp, pi.lo, pi.hi, op.tolerancia, op.maxIteraciones, ctx, traza)
        return when (r.estado) {
            NucleoCotas.Estado.CONVERGIDO -> cerrarRestringido(pi, r.x, r.iteraciones, CriterioParada.ToleranciaRelativa(op.tolerancia), MetodoId.OPT_LBFGSB, traza, emptyList(), r.pasoFinal, ctx)
            NucleoCotas.Estado.NO_ACOTADA -> falloNoAcotadaR(pi, r.x, r.iteraciones, op.maxIteraciones, traza)
            NucleoCotas.Estado.NO_DEFINIDA -> Resultado.fallo(es.rafael.calcnumerica.core.common.ErrorNumerico.FuncionNoDefinida(null, "f no está definida alrededor de x: no se puede calcular el gradiente"), es.rafael.calcnumerica.core.common.Valor.Vector(r.x), r.iteraciones, pi.evaluaciones, emptyList(), traza.construir())
            NucleoCotas.Estado.ESTANCADO -> Resultado.fallo(es.rafael.calcnumerica.core.common.ErrorNumerico.NoConverge(r.iteraciones, op.maxIteraciones, "ningún paso proyectado reduce f (gradiente proyectado ${f3(r.gradienteProyectado)})"), es.rafael.calcnumerica.core.common.Valor.Vector(r.x), r.iteraciones, pi.evaluaciones, emptyList(), traza.construir())
            NucleoCotas.Estado.MAX_ITER -> Resultado.fallo(es.rafael.calcnumerica.core.common.ErrorNumerico.NoConverge(r.iteraciones, op.maxIteraciones, "gradiente proyectado ${f3(r.gradienteProyectado)} tras ${op.maxIteraciones} iteraciones"), es.rafael.calcnumerica.core.common.Valor.Vector(r.x), r.iteraciones, pi.evaluaciones, emptyList(), traza.construir())
        }
    }
}
