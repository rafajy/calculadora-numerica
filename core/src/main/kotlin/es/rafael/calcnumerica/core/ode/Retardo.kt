package es.rafael.calcnumerica.core.ode

import es.rafael.calcnumerica.core.common.Comprobacion
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorEstimado
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.OrigenError
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Salida
import es.rafael.calcnumerica.core.common.Valor
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * Fase 25F: y′(t) = f(t, y(t), [y(t − τ₁), …, y(t − τₖ)]) para t ∈ [t0, t1], con y(t) = historia(t) para t ≤ t0. [f] recibe t, y(t) y los
 * valores retardados (uno por retardo).
 */
data class ProblemaRetardo(
    val f: (Double, DoubleArray, Array<DoubleArray>) -> DoubleArray,
    val retardos: DoubleArray,
    val historia: (Double) -> DoubleArray,
    val t0: Double,
    val t1: Double,
)

/** Un paso de DOPRI5 con los coeficientes de su salida densa (y(ta + θh) = c1 + θ(c2 + (1 − θ)(c3 + θ(c4 + (1 − θ)c5)))). */
internal class PasoDenso(val ta: Double, val h: Double, val c: Array<DoubleArray>)

/** La solución: [ts] y [ys] en los puntos de salida, y [valor] en cualquier t (salida densa; la historia para t ≤ t0). */
class SolucionRetardo internal constructor(
    val ts: DoubleArray,
    val ys: Array<DoubleArray>,
    val pasos: Int,
    val rechazados: Int,
    val discontinuidades: DoubleArray,
    private val t0: Double,
    private val historia: (Double) -> DoubleArray,
    private val tramos: List<PasoDenso>,
) : ConSalidas {
    fun valor(t: Double): DoubleArray {
        if (t <= t0) return historia(t)
        var lo = 0; var hi = tramos.size - 1
        while (lo < hi) { val m = (lo + hi + 1) / 2; if (tramos[m].ta <= t) lo = m else hi = m - 1 }
        val p = tramos[lo]
        val th = ((t - p.ta) / p.h).coerceIn(0.0, 1.0)
        val c = p.c
        return DoubleArray(c[0].size) { i -> c[0][i] + th * (c[1][i] + (1 - th) * (c[2][i] + th * (c[3][i] + (1 - th) * c[4][i]))) }
    }

    override fun salidas(): List<Salida> = listOf(
        Salida("y(t1)", Valor.Vector(ys.last())),
        Salida("solución", Valor.Tabla(listOf("t") + ys[0].indices.map { "y${it + 1}" }, ts.indices.map { doubleArrayOf(ts[it]) + ys[it] })),
    )
}

/**
 * **Ecuaciones con retardo por el método de los pasos** (fase 25F, PM09; Bellen y Zennaro, *Numerical Methods for Delay Differential Equations*,
 * 2003, cap. 3; Hairer, Nørsett y Wanner, I, §II.17): Dormand–Prince 5(4) con paso adaptativo y su **salida densa** de orden 4, que da y(t − τ)
 * en cualquier punto ya calculado; el paso no pasa del menor retardo (así los valores retardados ya existen) y cae exactamente en las
 * **discontinuidades propagadas** t0 + Σ τ (hasta 5 retardos sumados: después la solución es suave para un método de orden 5).
 */
object Retardo {
    private val C = doubleArrayOf(0.0, 1.0 / 5, 3.0 / 10, 4.0 / 5, 8.0 / 9, 1.0, 1.0)
    private val A = arrayOf(
        doubleArrayOf(),
        doubleArrayOf(1.0 / 5),
        doubleArrayOf(3.0 / 40, 9.0 / 40),
        doubleArrayOf(44.0 / 45, -56.0 / 15, 32.0 / 9),
        doubleArrayOf(19372.0 / 6561, -25360.0 / 2187, 64448.0 / 6561, -212.0 / 729),
        doubleArrayOf(9017.0 / 3168, -355.0 / 33, 46732.0 / 5247, 49.0 / 176, -5103.0 / 18656),
        doubleArrayOf(35.0 / 384, 0.0, 500.0 / 1113, 125.0 / 192, -2187.0 / 6784, 11.0 / 84),
    )
    private val E = doubleArrayOf(71.0 / 57600, 0.0, -71.0 / 16695, 71.0 / 1920, -17253.0 / 339200, 22.0 / 525, -1.0 / 40)
    private val D = doubleArrayOf(-12715105075.0 / 11282082432, 0.0, 87487479700.0 / 32700410799, -10690763975.0 / 1880347072, 701980252875.0 / 199316789632, -1453857185.0 / 822651844, 69997945.0 / 29380423)
    private const val MAX_PASOS = 1_000_000

    /** Las discontinuidades t0 + (suma de hasta 5 retardos) dentro de (t0, t1]. */
    internal fun discontinuidades(t0: Double, t1: Double, retardos: DoubleArray): DoubleArray {
        var nivel = setOf(0.0)
        val todas = HashSet<Double>()
        repeat(5) {
            nivel = nivel.flatMap { s -> retardos.map { s + it } }.filter { t0 + it <= t1 * (1 + 1e-14) + 1e-300 }.toSet()
            todas.addAll(nivel)
            if (todas.size > 10_000) return@repeat
        }
        val orden = todas.map { t0 + it }.sorted()
        val r = ArrayList<Double>()
        for (d in orden) if (r.isEmpty() || d - r.last() > 1e-12 * max(1.0, abs(d))) r.add(d)
        return r.filter { it > t0 && it <= t1 }.toDoubleArray()
    }

    fun resolver(p: ProblemaRetardo, rtol: Double = 1e-9, salidas: Int = 201, ctx: ContextoCalculo = ContextoLimitado(Limites.Predeterminados)): Resultado<SolucionRetardo> {
        if (!p.t0.isFinite() || !p.t1.isFinite() || p.t1 <= p.t0) return Resultado.fallo(ErrorNumerico.ParametroInvalido("intervalo", "t1 debe ser mayor que t0"))
        if (p.retardos.isEmpty() || p.retardos.any { !it.isFinite() || it <= 0 }) return Resultado.fallo(ErrorNumerico.ParametroInvalido("retardos", "cada retardo debe ser un número positivo"))
        if (!(rtol > 0 && rtol < 1)) return Resultado.fallo(ErrorNumerico.ParametroInvalido("tolerancia", "entre 0 y 1"))
        if (salidas !in 2..20_000) return Resultado.fallo(ErrorNumerico.ParametroInvalido("salidas", "entre 2 y 20000"))
        val r1 = integrar(p, rtol, salidas, ctx)
        if (r1 !is Resultado.Exito) return r1
        // comprobación: otra vez con la tolerancia 100 veces menor
        val r2 = integrar(p, rtol / 100, salidas, ctx)
        val dif = (r2 as? Resultado.Exito)?.valor?.let { s2 -> r1.valor.ys.indices.maxOf { k -> r1.valor.ys[k].indices.maxOf { i -> abs(r1.valor.ys[k][i] - s2.ys[k][i]) } } }
        val escala = r1.valor.ys.maxOf { y -> y.maxOf { abs(it) } }.coerceAtLeast(Double.MIN_VALUE)
        val comprobacion = dif?.let { Comprobacion("la misma ecuación con la tolerancia 100 veces menor", it <= 1e3 * rtol * escala, it) }
        return Resultado.exito(
            r1.valor, CriterioParada.ToleranciaCombinada(0.0, rtol), MetodoId.DDE_PASOS, errorEstimado = dif?.let { ErrorEstimado(it, it / escala, OrigenError.DIFERENCIA_ENTRE_MALLAS) },
            iteraciones = r1.valor.pasos, evaluaciones = r1.evaluaciones + (r2.evaluaciones), comprobacion = comprobacion,
        )
    }

    private fun integrar(p: ProblemaRetardo, rtol: Double, salidas: Int, ctx: ContextoCalculo): Resultado<SolucionRetardo> {
        val y0 = p.historia(p.t0)
        val n = y0.size
        if (n == 0 || y0.any { !it.isFinite() }) return Resultado.fallo(ErrorNumerico.FuncionNoDefinida(p.t0, "la historia no está definida (o no es finita) en t0"))
        val tauMin = p.retardos.min()
        val disc = discontinuidades(p.t0, p.t1, p.retardos)
        val tramos = ArrayList<PasoDenso>()
        val sol = SolucionRetardo(DoubleArray(0), arrayOf(), 0, 0, disc, p.t0, p.historia, tramos)
        val k = Array(7) { DoubleArray(n) }
        var t = p.t0
        var y = y0.copyOf()
        var maxY = y.maxOf { abs(it) }
        var h = min(tauMin, p.t1 - p.t0) / 16
        var ev = 0L
        var pasos = 0; var rechazados = 0
        var iDisc = 0
        fun eval(tt: Double, yy: DoubleArray, out: DoubleArray): Boolean {
            val ret = Array(p.retardos.size) { j -> sol.valor(tt - p.retardos[j]) }
            val v = p.f(tt, yy, ret)
            ev++
            if (v.size != n) throw IllegalStateException("dimensión")
            for (i in 0 until n) { if (!v[i].isFinite()) return false; out[i] = v[i] }
            return true
        }
        try {
            while (t < p.t1) {
                ctx.punto()
                if (pasos + rechazados > MAX_PASOS) return Resultado.fallo(ErrorNumerico.NoConverge(pasos, MAX_PASOS, "demasiados pasos"))
                while (iDisc < disc.size && disc[iDisc] <= t + 1e-14 * max(1.0, abs(t))) iDisc++
                val tope = min(p.t1, if (iDisc < disc.size) disc[iDisc] else p.t1)
                h = min(h, tauMin).coerceAtMost(tope - t)
                val llega = h >= tope - t
                if (llega) h = tope - t
                if (!eval(t, y, k[0])) return Resultado.fallo(ErrorNumerico.FuncionNoDefinida(t, "f no está definida en t = $t"))
                var ok = true
                val yt = DoubleArray(n)
                for (s in 1..6) {
                    for (i in 0 until n) { var acc = y[i]; for (j in 0 until s) acc += h * A[s][j] * k[j][i]; yt[i] = acc }
                    if (!eval(t + C[s] * h, yt, k[s])) { ok = false; break }
                }
                // la última etapa (c = 1, con los pesos b) es y_{n+1}: k[6] = f(t + h, y_{n+1})
                val ynew = yt.copyOf()
                if (!ok) { h /= 4; rechazados++; if (h < 1e-14 * max(1.0, abs(t))) return Resultado.fallo(ErrorNumerico.FuncionNoDefinida(t, "f no está definida cerca de t = $t (¿la solución explota?)")); continue }
                var err = 0.0
                val atol = rtol * max(maxY, 1e-300)
                for (i in 0 until n) {
                    var e = 0.0
                    for (j in 0 until 7) e += E[j] * k[j][i]
                    e *= h
                    val sc = atol + rtol * max(abs(y[i]), abs(ynew[i]))
                    err += (e / sc) * (e / sc)
                }
                err = sqrt(err / n)
                if (err <= 1.0) {
                    val c = Array(5) { DoubleArray(n) }
                    for (i in 0 until n) {
                        c[0][i] = y[i]
                        c[1][i] = ynew[i] - y[i]
                        c[2][i] = h * k[0][i] - c[1][i]
                        c[3][i] = c[1][i] - h * k[6][i] - c[2][i]
                        var d = 0.0
                        for (j in 0 until 7) d += D[j] * k[j][i]
                        c[4][i] = h * d
                    }
                    tramos.add(PasoDenso(t, h, c))
                    t = if (llega) tope else t + h
                    y = ynew
                    maxY = max(maxY, y.maxOf { abs(it) })
                    if (maxY > 1e150) return Resultado.fallo(ErrorNumerico.ResultadoNoFinito("la solución crece sin límite cerca de t = $t"))
                    pasos++
                }
                val fac = if (err == 0.0) 5.0 else (0.9 * err.pow(-0.2)).coerceIn(0.2, 5.0)
                if (err > 1.0) rechazados++
                h *= fac
            }
        } catch (e: IllegalStateException) {
            return Resultado.fallo(ErrorNumerico.ParametroInvalido("ecuaciones", "f debe dar tantos valores como estados ($n)"))
        }
        ctx.contarEvaluaciones(0)
        val ts = DoubleArray(salidas) { p.t0 + (p.t1 - p.t0) * it / (salidas - 1) }
        ts[salidas - 1] = p.t1
        val ys = Array(salidas) { sol.valor(ts[it]) }
        return Resultado.exito(
            SolucionRetardo(ts, ys, pasos, rechazados, disc, p.t0, p.historia, tramos), CriterioParada.ToleranciaCombinada(0.0, rtol), MetodoId.DDE_PASOS,
            iteraciones = pasos, evaluaciones = ev,
        )
    }
}
