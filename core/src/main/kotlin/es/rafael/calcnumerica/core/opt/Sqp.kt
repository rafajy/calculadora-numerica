package es.rafael.calcnumerica.core.opt

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.common.Aviso
import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.linalg.MinimaNorma
import es.rafael.calcnumerica.core.linalg.contextoPorOmision
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

/**
 * **SQP** (programación cuadrática sucesiva; Han, 1977; Powell, 1978; Nocedal y Wright, alg. 18.3) con búsqueda lineal: en cada iteración se resuelve el
 * subproblema cuadrático
 *
 *   min ½dᵀBd + ∇f̃ᵀd  con  ∇h̃ᵢᵀd + h̃ᵢ = 0,  ∇g̃ⱼᵀd + g̃ⱼ ≤ 0  y  l ≤ x + d ≤ u
 *
 * ([SubproblemaQP]), donde B aproxima la hessiana del Lagrangiano por **BFGS amortiguado de Powell** (definida positiva siempre). El paso se acepta con la función de
 * mérito exacta ℓ₁, f̃ + ρ·(Σ|h̃| + Σmáx(0, g̃)) con ρ mayor que los multiplicadores, y retroceso de Armijo; si el paso completo se rechaza cerca de la región factible se
 * prueba una **corrección de segundo orden** (contra el efecto Maratos). Si el subproblema es infactible o el paso no avanza, se restaura la factibilidad; si no se
 * consigue, el problema es infactible (error tipado). Converge superlinealmente cerca de una solución regular.
 */
object Sqp {
    fun minimizar(p: ProblemaRestringido, x0: DoubleArray, op: OpcionesRestringidas = OpcionesRestringidas(), ctx: ContextoCalculo = contextoPorOmision()): Resultado<ResultadoRestringido> {
        validarRestringido(p, x0, op, "SQP", soloCotas = false)?.let { return Resultado.fallo(it) }
        val n = x0.size
        val pi = ProblemaInterno(p, n, ctx)
        var x = pi.proyectar(x0)
        pi.escalar(x)?.let { return Resultado.fallo(it, evaluaciones = pi.evaluaciones) }
        val traza = TrazaOpt(listOf("iteración", "f(x)", "violación", "‖d‖∞", "α"))
        val x0Norma = normaInf(x0)
        val b0 = 1.0 / (max(1.0, x0Norma) * max(1.0, x0Norma))
        val b = DoubleArray(n * n)
        fun reiniciarB(escala: Double) { java.util.Arrays.fill(b, 0.0); for (i in 0 until n) b[i * n + i] = escala }
        reiniciarB(b0)
        var primera = true
        var rho = 1.0
        var restauraciones = 0
        var reinicios = 0
        val avisos = ArrayList<Aviso>()
        fun noDefinida(z: DoubleArray, k: Int) = Resultado.fallo(ErrorNumerico.FuncionNoDefinida(null, "f o alguna restricción no está definida alrededor de x: no se puede calcular su gradiente"), Valor.Vector(z), k, pi.evaluaciones, emptyList(), traza.construir())
        var fx = pi.f(x)
        var gf = pi.gradF(x) ?: return noDefinida(x, 0)
        var hv = pi.h(x)
        var gv = pi.g(x)
        var jh = pi.jacH(x) ?: return noDefinida(x, 0)
        var jg = pi.jacG(x) ?: return noDefinida(x, 0)
        var ultimo = Double.NaN
        for (k in 1..op.maxIteraciones) {
            traza.punto(x)
            ctx.punto()
            val (ai, bi) = filas(pi, x, jg, gv)
            val sol = SubproblemaQP.resolver(b, gf, jh, DoubleArray(pi.mE) { -hv[it] }, ai, bi)
            if (sol == null) {
                val (xr, vr) = restaurar(pi, x, op, ctx)
                if (!pi.factible(vr, xr, op)) return Resultado.fallo(infactible("las restricciones linealizadas no tienen solución y la violación mínima que se alcanza desde x es ${f3(vr)} (normalizada)"), Valor.Vector(xr), k, pi.evaluaciones, emptyList(), traza.construir())
                if (++restauraciones > 5) return falloIncumplidas(pi, x, pi.violacion(x), k, op.maxIteraciones, traza, "el subproblema cuadrático sigue siendo infactible tras restaurar la factibilidad 5 veces")
                x = xr; fx = pi.f(x); gf = pi.gradF(x) ?: return noDefinida(x, k); hv = pi.h(x); gv = pi.g(x)
                jh = pi.jacH(x) ?: return noDefinida(x, k); jg = pi.jacG(x) ?: return noDefinida(x, k)
                reiniciarB(b0); primera = true
                continue
            }
            val d = sol.d
            val v = pi.violacionDe(x, hv, gv)
            if (normaInf(d) <= op.tolerancia * (1.0 + normaInf(x)) && pi.factible(v, x, op)) {
                return cerrarRestringido(pi, x, k - 1, CriterioParada.ToleranciaRelativa(op.tolerancia), MetodoId.OPT_SQP, traza, avisos, ultimo, ctx)
            }
            val lamQ = sol.multEq
            val muQ = DoubleArray(pi.mI) { sol.multIneq[it] }
            rho = max(rho, 1.5 * max(lamQ.maxOfOrNull { abs(it) } ?: 0.0, muQ.maxOfOrNull { abs(it) } ?: 0.0) + 1e-8)
            fun viol1(hz: DoubleArray, gz: DoubleArray) = hz.sumOf { abs(it) } + gz.sumOf { max(0.0, it) }
            val phi0 = fx + rho * viol1(hv, gv)
            var deriv = gf.indices.sumOf { gf[it] * d[it] } - rho * viol1(hv, gv)
            if (!(deriv < 0.0)) deriv = -1e-12 * (1.0 + abs(phi0))
            // búsqueda lineal con la función de mérito ℓ₁ (y corrección de segundo orden si el paso completo se rechaza)
            var aceptado: DoubleArray? = null
            var alfa = 1.0
            while (alfa >= 1e-10) {
                val xt = pi.proyectar(DoubleArray(n) { x[it] + alfa * d[it] })
                val ft = pi.f(xt)
                val phiT = ft + rho * viol1(pi.h(xt), pi.g(xt))
                if (phiT <= phi0 + 1e-4 * alfa * deriv) { aceptado = xt; break }
                if (alfa == 1.0 && v <= 1e-2 * (1.0 + normaInf(x))) {
                    correccion(pi, xt, jh, jg, sol, gv, ai.size)?.let { xs ->
                        val fs = pi.f(xs)
                        val phiS = fs + rho * viol1(pi.h(xs), pi.g(xs))
                        if (phiS <= phi0 + 1e-4 * deriv) aceptado = xs
                    }
                    if (aceptado != null) break
                }
                alfa *= 0.5
            }
            val xn = aceptado
            if (xn == null) {
                if (reinicios < 3) { reiniciarB(b0); primera = true; reinicios++; continue }
                if (!pi.factible(v, x, op)) {
                    val (xr, vr) = restaurar(pi, x, op, ctx)
                    if (!pi.factible(vr, xr, op)) return Resultado.fallo(infactible("la función de mérito no baja y la violación mínima que se alcanza desde x es ${f3(vr)} (normalizada)"), Valor.Vector(xr), k, pi.evaluaciones, emptyList(), traza.construir())
                    return falloIncumplidas(pi, x, v, k, op.maxIteraciones, traza, "la función de mérito no baja (‖d‖∞ = ${f3(normaInf(d))})")
                }
                if (normaInf(d) <= sqrt(op.tolerancia) * (1.0 + normaInf(x))) return cerrarRestringido(pi, x, k - 1, CriterioParada.PrecisionMaquina, MetodoId.OPT_SQP, traza, avisos, ultimo, ctx)
                return Resultado.fallo(ErrorNumerico.NoConverge(k, op.maxIteraciones, "la función de mérito no baja en la dirección del subproblema (‖d‖∞ = ${f3(normaInf(d))}): gradientes numéricos con ruido o restricciones degeneradas"), Valor.Vector(x), k, pi.evaluaciones, emptyList(), traza.construir())
            }
            val fn = pi.f(xn)
            val gfn = pi.gradF(xn) ?: return noDefinida(xn, k)
            val jhn = pi.jacH(xn) ?: return noDefinida(xn, k)
            val jgn = pi.jacG(xn) ?: return noDefinida(xn, k)
            val s = DoubleArray(n) { xn[it] - x[it] }
            val gradL = { g0: DoubleArray, eh: List<DoubleArray>, eg: List<DoubleArray> -> DoubleArray(n) { i -> g0[i] + eh.indices.sumOf { lamQ[it] * eh[it][i] } + eg.indices.sumOf { muQ[it] * eg[it][i] } } }
            val ln = gradL(gfn, jhn, jgn)
            val l0 = gradL(gf, jh, jg)
            val y = DoubleArray(n) { ln[it] - l0[it] }
            actualizarAmortiguado(b, s, y, n, primera)
            primera = false
            ultimo = normaInf(s)
            x = xn; fx = fn; gf = gfn; hv = pi.h(x); gv = pi.g(x); jh = jhn; jg = jgn
            traza.anotar(k.toDouble(), pi.fOriginal(x), pi.violacionDe(x, hv, gv), normaInf(d), alfa)
            if (noAcotada(x0Norma, x, fx)) return falloNoAcotadaR(pi, x, k, op.maxIteraciones, traza)
        }
        val v = pi.violacionDe(x, hv, gv)
        if (!pi.factible(v, x, op)) return falloIncumplidas(pi, x, v, op.maxIteraciones, op.maxIteraciones, traza, "tras ${op.maxIteraciones} iteraciones las restricciones no se cumplen")
        avisos.add(Aviso(CodigoAviso.GENERAL, "SQP agotó las iteraciones con x factible."))
        return Resultado.fallo(ErrorNumerico.NoConverge(op.maxIteraciones, op.maxIteraciones, "x es factible pero el paso no se ha reducido a la tolerancia ${f3(op.tolerancia)}"), Valor.Vector(x), op.maxIteraciones, pi.evaluaciones, avisos, traza.construir())
    }

    /** Las filas de desigualdad del subproblema: las linealizadas ∇g̃ⱼᵀd ≤ −g̃ⱼ y las de las cotas −dᵢ ≤ xᵢ − lᵢ, dᵢ ≤ uᵢ − xᵢ. */
    private fun filas(pi: ProblemaInterno, x: DoubleArray, jg: List<DoubleArray>, gv: DoubleArray): Pair<List<DoubleArray>, DoubleArray> {
        val n = pi.n
        val filas = ArrayList<DoubleArray>()
        val lados = ArrayList<Double>()
        for (j in jg.indices) { filas.add(jg[j]); lados.add(-gv[j]) }
        for (i in 0 until n) {
            if (pi.lo[i].isFinite()) { filas.add(DoubleArray(n).also { it[i] = -1.0 }); lados.add(x[i] - pi.lo[i]) }
            if (pi.hi[i].isFinite()) { filas.add(DoubleArray(n).also { it[i] = 1.0 }); lados.add(pi.hi[i] - x[i]) }
        }
        return filas to lados.toDoubleArray()
    }

    /** Corrección de segundo orden: el p de norma mínima con ∇c·p = −c(x + d) para las igualdades y las desigualdades activas en el subproblema. */
    private fun correccion(pi: ProblemaInterno, xt: DoubleArray, jh: List<DoubleArray>, jg: List<DoubleArray>, sol: SolucionQP, gv: DoubleArray, @Suppress("UNUSED_PARAMETER") filas: Int): DoubleArray? {
        val n = pi.n
        val ht = pi.h(xt)
        val gt = pi.g(xt)
        val activas = jg.indices.filter { sol.multIneq[it] > 0.0 || gt[it] > 0.0 && gv[it] >= -1e-8 }
        val rows = jh + activas.map { jg[it] }
        if (rows.isEmpty()) return null
        val rhs = DoubleArray(rows.size) { if (it < jh.size) -ht[it] else -gt[activas[it - jh.size]] }
        val a = Valor.Matriz(rows.size, n, DoubleArray(rows.size * n) { rows[it / n][it % n] })
        val p = (MinimaNorma.de(a, rhs) as? Resultado.Exito)?.valor?.x?.aArray() ?: return null
        return pi.proyectar(DoubleArray(n) { xt[it] + p[it] })
    }

    /** BFGS amortiguado de Powell (Nocedal y Wright, procedimiento 18.2): mantiene B definida positiva aunque sᵀy ≤ 0. La primera vez se escala B₀ = (yᵀy/sᵀy)·I. */
    private fun actualizarAmortiguado(b: DoubleArray, s: DoubleArray, y: DoubleArray, n: Int, primera: Boolean) {
        val sy = s.indices.sumOf { s[it] * y[it] }
        val yy = y.sumOf { it * it }
        if (primera && sy > 0.0 && yy > 0.0) { java.util.Arrays.fill(b, 0.0); for (i in 0 until n) b[i * n + i] = yy / sy }
        val bs = DoubleArray(n) { i -> (0 until n).sumOf { b[i * n + it] * s[it] } }
        val sbs = s.indices.sumOf { s[it] * bs[it] }
        if (!(sbs > 0.0)) return
        val r = if (sy >= 0.2 * sbs) y else {
            val theta = 0.8 * sbs / (sbs - sy)
            DoubleArray(n) { theta * y[it] + (1.0 - theta) * bs[it] }
        }
        val sr = s.indices.sumOf { s[it] * r[it] }
        if (!(sr > 0.0)) return
        for (i in 0 until n) for (j in 0 until n) b[i * n + j] += -bs[i] * bs[j] / sbs + r[i] * r[j] / sr
    }
}
