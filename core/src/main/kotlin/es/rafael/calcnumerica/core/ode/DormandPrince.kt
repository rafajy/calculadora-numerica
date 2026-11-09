package es.rafael.calcnumerica.core.ode

import es.rafael.calcnumerica.core.common.ContextoCalculo
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sqrt

/**
 * **Dormand-Prince 5(4)** (Dormand y Prince, 1980) con control de paso y **salida densa** de orden 4, como el DOPRI5 de Hairer, Nørsett y
 * Wanner (*Solving ODE I*, §II.4-II.6): FSAL (la última etapa es la primera del paso siguiente), error local del método embebido medido con
 * sc = atol + rtol·máx(|yₙ|, |yₙ₊₁|) en norma cuadrática media, factor 0,9·err^(−1/5) acotado a [0,2; 10] (sin crecer tras un rechazo), paso
 * inicial de Hairer (§II.4) y el polinomio de Shampine para la salida densa en una rejilla equiespaciada.
 */
internal object DormandPrince {
    private const val EPS = 2.220446049250313E-16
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

    /** Coeficientes del error: b − b̂ (la 5.ª orden menos la 4.ª). */
    private val E = doubleArrayOf(71.0 / 57600, 0.0, -71.0 / 16695, 71.0 / 1920, -17253.0 / 339200, 22.0 / 525, -1.0 / 40)

    /** Salida densa de DOPRI5 (Hairer, `contd5`). */
    private val D = doubleArrayOf(-12715105075.0 / 11282082432, 0.0, 87487479700.0 / 32700410799, -10690763975.0 / 1880347072, 701980252875.0 / 199316789632, -1453857185.0 / 822651844, 69997945.0 / 29380423)

    class Singularidad(val t: Double) : RuntimeException(null, null, false, false)
    class DemasiadosPasos(val t: Double) : RuntimeException(null, null, false, false)

    class Salida(val t: DoubleArray, val y: List<DoubleArray>, val aceptados: Long, val rechazados: Long)

    fun integrar(ev: EvaluadorEdo, t0: Double, t1: Double, y0: DoubleArray, rtol: Double, atol: Double, puntos: Int, maxPasos: Long, ctx: ContextoCalculo): Salida {
        val n = y0.size
        val dir = sign(t1 - t0)
        val total = t1 - t0
        val rejilla = DoubleArray(puntos) { if (it == puntos - 1) t1 else t0 + total * it / (puntos - 1) }
        val ts = ArrayList<Double>(puntos)
        val ys = ArrayList<DoubleArray>(puntos)
        ts.add(t0); ys.add(y0.copyOf())
        var siguiente = 1
        val k = Array(7) { DoubleArray(n) }
        val aux = DoubleArray(n)
        val ynuevo = DoubleArray(n)
        var y = y0.copyOf()
        var t = t0
        ev.ev(t, y, k[0])
        var h = dir * pasoInicial(ev, t, y, k[0], rtol, atol, abs(total))
        var aceptados = 0L
        var rechazados = 0L
        var trasRechazo = false
        while (siguiente < puntos) {
            if (aceptados + rechazados >= maxPasos) throw DemasiadosPasos(t)
            if (abs(h) < 16 * EPS * max(abs(t), abs(total) * 1e-3)) throw Singularidad(t)
            if (dir * (t + h - t1) > 0) h = t1 - t // no pasarse del final
            for (s in 1..6) {
                for (i in 0 until n) {
                    var suma = 0.0
                    for (j in 0 until s) suma += A[s][j] * k[j][i]
                    aux[i] = y[i] + h * suma
                }
                ev.ev(t + C[s] * h, aux, k[s])
            }
            for (i in 0 until n) ynuevo[i] = aux[i] // la última etapa se evaluó en y + h·Σ bⱼkⱼ = yₙ₊₁: k[6] = f(t + h, yₙ₊₁) (FSAL)
            var err = 0.0
            for (i in 0 until n) {
                var e = 0.0
                for (s in 0..6) e += E[s] * k[s][i]
                val sc = atol + rtol * max(abs(y[i]), abs(ynuevo[i]))
                val r = h * e / sc
                err += r * r
            }
            err = sqrt(err / n)
            if (!err.isFinite()) err = 1e10
            if (err <= 1.0) {
                // salida densa en los puntos de la rejilla de (t, t + h]
                val tn = t + h
                while (siguiente < puntos && dir * (rejilla[siguiente] - tn) <= 0) {
                    val tt = rejilla[siguiente]
                    ys.add(if (tt == tn) ynuevo.copyOf() else denso(y, ynuevo, k, h, (tt - t) / h))
                    ts.add(tt)
                    siguiente++
                }
                for (i in 0 until n) if (!ynuevo[i].isFinite() || abs(ynuevo[i]) > 1e150) throw Singularidad(tn)
                y = ynuevo.copyOf()
                t = tn
                k[0] = k[6].copyOf()
                aceptados++
                val fac = if (err == 0.0) 10.0 else min(10.0, max(0.2, 0.9 * err.pow(-0.2)))
                h *= if (trasRechazo) min(1.0, fac) else fac
                trasRechazo = false
                ctx.punto()
            } else {
                rechazados++
                h *= max(0.2, 0.9 * err.pow(-0.2))
                trasRechazo = true
            }
        }
        return Salida(ts.toDoubleArray(), ys, aceptados, rechazados)
    }

    /** y(t + θh) = r₁ + θ(r₂ + (1 − θ)(r₃ + θ(r₄ + (1 − θ)r₅))) con los r de DOPRI5. */
    private fun denso(y: DoubleArray, yn: DoubleArray, k: Array<DoubleArray>, h: Double, theta: Double): DoubleArray {
        val n = y.size
        val th1 = 1 - theta
        return DoubleArray(n) { i ->
            val dif = yn[i] - y[i]
            val bspl = h * k[0][i] - dif
            val r4 = dif - h * k[6][i] - bspl
            var r5 = 0.0
            for (s in 0..6) r5 += D[s] * k[s][i]
            r5 *= h
            y[i] + theta * (dif + th1 * (bspl + theta * (r4 + th1 * r5)))
        }
    }

    /** El paso inicial de Hairer, Nørsett y Wanner (§II.4): h₀ = 0,01·‖y₀‖/‖f₀‖, afinado con una evaluación en y₀ + h₀f₀. */
    private fun pasoInicial(ev: EvaluadorEdo, t: Double, y: DoubleArray, f0: DoubleArray, rtol: Double, atol: Double, longitud: Double): Double {
        val n = y.size
        var d0 = 0.0
        var d1 = 0.0
        for (i in 0 until n) {
            val sc = atol + rtol * abs(y[i])
            d0 += (y[i] / sc) * (y[i] / sc)
            d1 += (f0[i] / sc) * (f0[i] / sc)
        }
        d0 = sqrt(d0 / n)
        d1 = sqrt(d1 / n)
        val h0 = if (d0 < 1e-5 || d1 < 1e-5) 1e-6 * longitud else 0.01 * d0 / d1
        val y1 = DoubleArray(n) { y[it] + h0 * f0[it] }
        val f1 = DoubleArray(n)
        ev.ev(t + h0, y1, f1)
        var d2 = 0.0
        for (i in 0 until n) {
            val sc = atol + rtol * abs(y[i])
            d2 += ((f1[i] - f0[i]) / sc).let { it * it }
        }
        d2 = sqrt(d2 / n) / h0
        val h1 = if (max(d1, d2) <= 1e-15) max(1e-6 * longitud, h0 * 1e-3) else (0.01 / max(d1, d2)).pow(0.2)
        return min(min(100 * h0, h1), longitud)
    }
}
