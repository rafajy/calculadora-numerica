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

/**
 * ∇f̃ + Σ aᵢ·∇h̃ᵢ + Σ bⱼ·∇g̃ⱼ con a = [coefE](h̃) y b = [coefI](g̃): el gradiente EXACTO de la penalización, del Lagrangiano aumentado o de la violación a partir de los
 * de f y de las restricciones (que son lisos). Derivar por diferencias la función penalizada cruzaría el pico de máx(0, g)², con un error ≈ μ·h que con μ grande
 * arruina el gradiente. [conF] = false para la violación sola.
 */
internal fun gradienteCombinado(pi: ProblemaInterno, z: DoubleArray, coefE: (DoubleArray) -> DoubleArray, coefI: (DoubleArray) -> DoubleArray, conF: Boolean = true): DoubleArray? {
    val n = pi.n
    val g = if (conF) pi.gradF(z) ?: return null else DoubleArray(n)
    if (pi.mE > 0) {
        val a = coefE(pi.h(z))
        val jh = pi.jacH(z) ?: return null
        for (k in jh.indices) if (a[k] != 0.0) for (i in 0 until n) g[i] += a[k] * jh[k][i]
    }
    if (pi.mI > 0) {
        val b = coefI(pi.g(z))
        if (b.any { it != 0.0 }) {
            val jg = pi.jacG(z) ?: return null
            for (k in jg.indices) if (b[k] != 0.0) for (i in 0 until n) g[i] += b[k] * jg[k][i]
        }
    }
    return g
}

/** Lo común a penalización y Lagrangiano aumentado: resolver un subproblema con el motor de cotas y traducir su estado. */
private class Externo(val pi: ProblemaInterno, val op: OpcionesRestringidas, val ctx: ContextoCalculo, val traza: TrazaOpt) {
    var fallo: Resultado<ResultadoRestringido>? = null

    fun resolver(phi: (DoubleArray) -> Double, x: DoubleArray, k: Int, gradiente: (DoubleArray) -> DoubleArray?): NucleoCotas.Salida? {
        val r = NucleoCotas.minimizar(phi, x, pi.lo, pi.hi, op.tolerancia, 5000, ctx, gradienteDado = gradiente)
        when (r.estado) {
            NucleoCotas.Estado.NO_ACOTADA -> { fallo = falloNoAcotadaR(pi, r.x, k, op.maxIteraciones, traza); return null }
            NucleoCotas.Estado.NO_DEFINIDA -> {
                fallo = Resultado.fallo(ErrorNumerico.FuncionNoDefinida(null, "f o alguna restricción no está definida alrededor de x: no se puede calcular el gradiente"), Valor.Vector(r.x), k, pi.evaluaciones, emptyList(), traza.construir())
                return null
            }
            else -> return r
        }
    }

    /** La violación no baja aunque se apriete: se restaura la factibilidad; si ni así, el problema es infactible. */
    fun comprobarInfactible(x: DoubleArray, k: Int): Resultado<ResultadoRestringido>? {
        val (xr, vr) = restaurar(pi, x, op, ctx)
        return if (pi.factible(vr, xr, op)) null else Resultado.fallo(infactible("la violación mínima que se alcanza desde x es ${f3(vr)} (normalizada): ningún punto cumple todas las restricciones"), Valor.Vector(xr), k, pi.evaluaciones, emptyList(), traza.construir())
    }
}

/**
 * **Penalización cuadrática** (Courant, 1943; Nocedal y Wright, §17.1): se minimiza P(x; μ) = f̃(x) + μ/2·(Σh̃ᵢ² + Σmáx(0, g̃ⱼ)²) dentro de las cotas (que se tratan
 * exactamente, por proyección) para μ = 10, 100, 1000…, cada vez desde la solución anterior, hasta que las restricciones se cumplen con la tolerancia de
 * factibilidad. La violación baja como ≈ λ/μ, así que acercarse mucho exige μ grande y subproblemas mal condicionados: es el método más sencillo y el menos
 * preciso (el Lagrangiano aumentado lo corrige). Si la violación deja de bajar aunque μ crezca, se restaura la factibilidad y, si no se consigue, el problema es
 * infactible (error tipado).
 */
object Penalizacion {
    fun minimizar(p: ProblemaRestringido, x0: DoubleArray, op: OpcionesRestringidas = OpcionesRestringidas(), ctx: ContextoCalculo = contextoPorOmision()): Resultado<ResultadoRestringido> {
        validarRestringido(p, x0, op, "la penalización", soloCotas = false)?.let { return Resultado.fallo(it) }
        val pi = ProblemaInterno(p, x0.size, ctx)
        var x = pi.proyectar(x0)
        pi.escalar(x)?.let { return Resultado.fallo(it, evaluaciones = pi.evaluaciones) }
        val traza = TrazaOpt(listOf("iteración externa", "f(x)", "violación", "μ", "iteraciones internas"))
        val ext = Externo(pi, op, ctx, traza)
        var mu = 10.0
        var anterior = Double.POSITIVE_INFINITY
        var internas = 0
        for (k in 1..op.maxIteraciones) {
            traza.punto(x)
            val m = mu
            val phi = { z: DoubleArray -> pi.f(z) + 0.5 * m * (pi.h(z).sumOf { it * it } + pi.g(z).sumOf { max(0.0, it).let { c -> c * c } }) }
            val grad = { z: DoubleArray -> gradienteCombinado(pi, z, { hz -> DoubleArray(hz.size) { m * hz[it] } }, { gz -> DoubleArray(gz.size) { m * max(0.0, gz[it]) } }) }
            val r = ext.resolver(phi, x, k, grad) ?: return checkNotNull(ext.fallo)
            internas += r.iteraciones
            x = r.x
            val v = pi.violacion(x)
            traza.anotar(k.toDouble(), pi.fOriginal(x), v, mu, r.iteraciones.toDouble())
            if (pi.factible(v, x, op) && r.estado == NucleoCotas.Estado.CONVERGIDO) return cerrarRestringido(pi, x, k, CriterioParada.ToleranciaRelativa(op.tolFactibilidad), MetodoId.OPT_PENALIZACION, traza, emptyList(), r.pasoFinal, ctx)
            if (mu >= 1e6 && v > 0.9 * anterior) ext.comprobarInfactible(x, k)?.let { return it }
            if (mu >= 1e15) return falloIncumplidas(pi, x, v, k, op.maxIteraciones, traza, "la penalización llegó a μ = ${f3(mu)} sin cumplir las restricciones (violación ${f3(v)})")
            anterior = v
            mu *= 10.0
        }
        return falloIncumplidas(pi, x, pi.violacion(x), op.maxIteraciones, op.maxIteraciones, traza, "tras ${op.maxIteraciones} iteraciones externas las restricciones no se cumplen con la tolerancia ${f3(op.tolFactibilidad)}")
    }
}

/**
 * **Lagrangiano aumentado** de Powell, Hestenes y Rockafellar (Nocedal y Wright, §17.3-17.4; Birgin y Martínez, *Practical Augmented Lagrangian Methods*, 2014):
 *
 *   L_A(x; λ, ν, μ) = f̃ + Σ(λᵢh̃ᵢ + μ/2·h̃ᵢ²) + 1/(2μ)·Σ(máx(0, νⱼ + μg̃ⱼ)² − νⱼ²),
 *
 * minimizado dentro de las cotas (exactas, por proyección); después λᵢ ← λᵢ + μh̃ᵢ, νⱼ ← máx(0, νⱼ + μg̃ⱼ), y μ ×10 solo si la violación no se ha reducido a la cuarta
 * parte. Con multiplicadores bien estimados basta un μ moderado: converge a la solución exacta sin el mal condicionamiento de la penalización pura.
 */
object LagrangianoAumentado {
    fun minimizar(p: ProblemaRestringido, x0: DoubleArray, op: OpcionesRestringidas = OpcionesRestringidas(), ctx: ContextoCalculo = contextoPorOmision()): Resultado<ResultadoRestringido> {
        validarRestringido(p, x0, op, "el Lagrangiano aumentado", soloCotas = false)?.let { return Resultado.fallo(it) }
        val pi = ProblemaInterno(p, x0.size, ctx)
        var x = pi.proyectar(x0)
        pi.escalar(x)?.let { return Resultado.fallo(it, evaluaciones = pi.evaluaciones) }
        val traza = TrazaOpt(listOf("iteración externa", "f(x)", "violación", "μ", "iteraciones internas"))
        val ext = Externo(pi, op, ctx, traza)
        val lam = DoubleArray(pi.mE)
        val nu = DoubleArray(pi.mI)
        var mu = 10.0
        var anterior = Double.POSITIVE_INFINITY
        for (k in 1..op.maxIteraciones) {
            traza.punto(x)
            val m = mu
            val l = lam.copyOf()
            val w = nu.copyOf()
            val phi = { z: DoubleArray ->
                val hz = pi.h(z)
                val gz = pi.g(z)
                pi.f(z) + hz.indices.sumOf { l[it] * hz[it] + 0.5 * m * hz[it] * hz[it] } + gz.indices.sumOf { (max(0.0, w[it] + m * gz[it]).let { c -> c * c } - w[it] * w[it]) / (2.0 * m) }
            }
            val grad = { z: DoubleArray -> gradienteCombinado(pi, z, { hz -> DoubleArray(hz.size) { l[it] + m * hz[it] } }, { gz -> DoubleArray(gz.size) { max(0.0, w[it] + m * gz[it]) } }) }
            val r = ext.resolver(phi, x, k, grad) ?: return checkNotNull(ext.fallo)
            x = r.x
            val hv = pi.h(x)
            val gv = pi.g(x)
            val v = pi.violacionDe(x, hv, gv)
            traza.anotar(k.toDouble(), pi.fOriginal(x), v, mu, r.iteraciones.toDouble())
            if (pi.factible(v, x, op) && r.estado == NucleoCotas.Estado.CONVERGIDO) {
                return cerrarRestringido(pi, x, k, CriterioParada.ToleranciaRelativa(op.tolFactibilidad), MetodoId.OPT_LAGRANGIANO, traza, emptyList(), r.pasoFinal, ctx)
            }
            for (i in lam.indices) lam[i] += mu * hv[i]
            for (j in nu.indices) nu[j] = max(0.0, nu[j] + mu * gv[j])
            if (mu >= 1e8 && v > 0.9 * anterior) ext.comprobarInfactible(x, k)?.let { return it }
            if (v > 0.25 * anterior) mu *= 10.0
            if (mu >= 1e15) return falloIncumplidas(pi, x, v, k, op.maxIteraciones, traza, "el Lagrangiano aumentado llegó a μ = ${f3(mu)} sin cumplir las restricciones (violación ${f3(v)})")
            anterior = v
        }
        return falloIncumplidas(pi, x, pi.violacion(x), op.maxIteraciones, op.maxIteraciones, traza, "tras ${op.maxIteraciones} iteraciones externas las restricciones no se cumplen con la tolerancia ${f3(op.tolFactibilidad)}")
    }
}
