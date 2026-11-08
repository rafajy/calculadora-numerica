package es.rafael.calcnumerica.core.opt

import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.roots.FuncionEscalar
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** El resultado de una búsqueda lineal: el paso α, el punto x + αd, f ahí y, si se calculó, el gradiente. */
internal class Paso(val alfa: Double, val x: DoubleArray, val fx: Double, val g: DoubleArray? = null)

internal sealed interface ResultadoBusqueda {
    class Ok(val paso: Paso) : ResultadoBusqueda
    data object NoAcotada : ResultadoBusqueda
    data object Falla : ResultadoBusqueda
}

/**
 * **Búsquedas lineales** (Nocedal y Wright, *Numerical Optimization*, 2.ª ed., cap. 3):
 * - [armijo]: retroceso (α ← α/2) hasta la condición de descenso suficiente f(x + αd) ≤ f_ref + c₁·α·gᵀd, con f_ref = f(x) (monótona) o el máximo de las últimas f
 *   (no monótona, Grippo, Lampariello y Lucidi, 1986);
 * - [wolfe]: condiciones de Wolfe FUERTES (descenso suficiente y |∇f(x + αd)ᵀd| ≤ c₂|gᵀd|) con el algoritmo 3.5 (acotación) y 3.6 (zoom con interpolación
 *   cuadrática protegida): garantiza yᵀs > 0 y por tanto que BFGS mantiene la hessiana aproximada definida positiva;
 * - [enRecta]: minimización sin derivadas a lo largo de una dirección (acotación por expansión y Brent), para la búsqueda por coordenadas.
 */
internal object BusquedaLineal {
    fun armijo(o: Objetivo, x: DoubleArray, fref: Double, gd: Double, d: DoubleArray, alfa0: Double, c1: Double = 1e-4): Paso? {
        var alfa = alfa0
        while (alfa >= 1e-14 * alfa0) {
            val xt = DoubleArray(x.size) { x[it] + alfa * d[it] }
            val ft = o.ev(xt)
            if (ft <= fref + c1 * alfa * gd) return Paso(alfa, xt, ft)
            alfa *= 0.5
        }
        return null
    }

    fun wolfe(o: Objetivo, x: DoubleArray, fx: Double, g: DoubleArray, d: DoubleArray, alfa0: Double = 1.0, c1: Double = 1e-4, c2: Double = 0.9): ResultadoBusqueda {
        val gd0 = g.indices.sumOf { g[it] * d[it] }
        if (!(gd0 < 0.0)) return ResultadoBusqueda.Falla
        val nd = normaInf(d)
        fun punto(a: Double) = DoubleArray(x.size) { x[it] + a * d[it] }
        fun derivada(xt: DoubleArray): Pair<DoubleArray, Double>? {
            val gt = Diferencias.gradiente(o, xt) ?: return null
            return gt to gt.indices.sumOf { gt[it] * d[it] }
        }
        var aPrev = 0.0
        var fPrev = fx
        var dPrev = gd0
        var alfa = alfa0
        for (i in 1..60) {
            if (alfa * nd > 1e10 * (1.0 + normaInf(x))) return ResultadoBusqueda.NoAcotada
            val xt = punto(alfa)
            val ft = o.ev(xt)
            if (ft == Double.NEGATIVE_INFINITY) return ResultadoBusqueda.NoAcotada
            if (ft > fx + c1 * alfa * gd0 || (i > 1 && ft >= fPrev)) return zoom(o, x, fx, gd0, d, aPrev, fPrev, dPrev, alfa, ft, c1, c2)
            val (gt, dt) = derivada(xt) ?: return ResultadoBusqueda.Falla
            if (abs(dt) <= -c2 * gd0) return ResultadoBusqueda.Ok(Paso(alfa, xt, ft, gt))
            if (dt >= 0.0) return zoom(o, x, fx, gd0, d, alfa, ft, dt, aPrev, fPrev, c1, c2)
            aPrev = alfa
            fPrev = ft
            dPrev = dt
            alfa *= 2.0
        }
        return ResultadoBusqueda.Falla
    }

    @Suppress("LongParameterList")
    private fun zoom(
        o: Objetivo, x: DoubleArray, fx: Double, gd0: Double, d: DoubleArray, aLo0: Double, fLo0: Double, dLo0: Double, aHi0: Double, fHi0: Double, c1: Double, c2: Double,
    ): ResultadoBusqueda {
        var aLo = aLo0
        var fLo = fLo0
        var dLo = dLo0
        var aHi = aHi0
        var fHi = fHi0
        for (i in 1..40) {
            val delta = aHi - aLo
            if (abs(delta) <= 1e-16 * max(max(abs(aLo), abs(aHi)), 1e-300)) return ResultadoBusqueda.Falla
            // mínimo del modelo cuadrático que pasa por (aLo, fLo, dLo) y (aHi, fHi), protegido dentro del intervalo
            val denom = 2.0 * (fHi - fLo - dLo * delta)
            var a = if (denom != 0.0 && denom.isFinite()) aLo - dLo * delta * delta / denom else aLo + 0.5 * delta
            val minimo = min(aLo, aHi) + 0.1 * abs(delta)
            val maximo = max(aLo, aHi) - 0.1 * abs(delta)
            if (!a.isFinite() || a < minimo || a > maximo) a = aLo + 0.5 * delta
            val xt = DoubleArray(x.size) { x[it] + a * d[it] }
            val ft = o.ev(xt)
            if (ft > fx + c1 * a * gd0 || ft >= fLo) {
                aHi = a
                fHi = ft
            } else {
                val gt = Diferencias.gradiente(o, xt) ?: return ResultadoBusqueda.Falla
                val dt = gt.indices.sumOf { gt[it] * d[it] }
                if (abs(dt) <= -c2 * gd0) return ResultadoBusqueda.Ok(Paso(a, xt, ft, gt))
                if (dt * (aHi - aLo) >= 0.0) { aHi = aLo; fHi = fLo }
                aLo = a
                fLo = ft
                dLo = dt
            }
        }
        return ResultadoBusqueda.Falla
    }

    /**
     * Minimiza t ↦ f(x + t·d) sin derivadas partiendo de un paso inicial [h0]: acota el mínimo expandiendo (×2) en el sentido que descienda y lo refina con Brent. Nunca
     * empeora: si ningún t mejora f(x), devuelve t = 0. `null` si la función parece no acotada a lo largo de la recta.
     */
    fun enRecta(o: Objetivo, x: DoubleArray, fx: Double, d: DoubleArray, h0: Double, ctx: ContextoCalculo): Triple<Double, DoubleArray, Double>? {
        fun phi(t: Double): Double = o.ev(DoubleArray(x.size) { x[it] + t * d[it] })
        val nd = normaInf(d)
        if (nd == 0.0) return Triple(0.0, x, fx)
        var h = h0
        var sentido = 1.0
        var f1 = phi(h)
        var intentos = 0
        while (!(f1 < fx) && intentos < 3) {
            val f2 = phi(-h)
            if (f2 < fx) { sentido = -1.0; f1 = f2; break }
            h *= 0.1
            f1 = phi(h)
            intentos++
        }
        if (!(f1 < fx)) return Triple(0.0, x, fx)
        // x0 = 0, x1 = sentido·h ya mejora: se expande hasta que f deje de bajar
        var anterior = 0.0
        var actual = sentido * h
        var fActual = f1
        var paso = h
        for (k in 1..80) {
            if (fActual == Double.NEGATIVE_INFINITY || abs(actual) * nd > 1e12 * (1.0 + normaInf(x))) return null
            paso *= 2.0
            val siguiente = actual + sentido * paso
            val fs = phi(siguiente)
            if (fs >= fActual) {
                val lo = min(anterior, siguiente)
                val hi = max(anterior, siguiente)
                val r = (es.rafael.calcnumerica.core.opt.BrentMin.minimizar(FuncionEscalar { t -> phi(t).let { v -> if (v.isFinite()) v else 1e300 } }, lo, hi, ParametrosMinimo(tolAbs = 0.0, tolRel = 1e-9, maxIter = 100), ctx) as? Resultado.Exito)?.valor
                val t = r?.x ?: actual
                val xt = DoubleArray(x.size) { x[it] + t * d[it] }
                val ft = o.ev(xt)
                return if (ft <= fActual) Triple(t, xt, ft) else Triple(actual, DoubleArray(x.size) { x[it] + actual * d[it] }, fActual)
            }
            anterior = actual
            actual = siguiente
            fActual = fs
        }
        return null
    }
}
