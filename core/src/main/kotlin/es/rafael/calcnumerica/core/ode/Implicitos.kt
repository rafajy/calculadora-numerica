package es.rafael.calcnumerica.core.ode

import es.rafael.calcnumerica.core.plataforma.ExcepcionLigera
import es.rafael.calcnumerica.core.common.ContextoCalculo
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sqrt

/** El Newton interno no converge al dar el paso que llega a [t]. */
internal class NewtonNoConverge(val t: Double) : ExcepcionLigera(null)

/**
 * **Newton interno** de los métodos implícitos (Hairer y Wanner, *Solving ODE II*, §IV.8): resuelve z = ψ + hγ·f(t, z) por Newton
 * simplificado con la matriz I − hγJ factorizada por LU con pivoteo, J = ∂f/∂y analítica si el sistema la trae (fase 24D) o por diferencias
 * progresivas (paso √ε·máx(|zⱼ|, 10⁻³·escala)).
 * Converge cuando la corrección es menor que 10⁻¹⁰ relativa (con la escala del problema como absoluta); si se estanca se recalcula J una vez;
 * si tampoco, `null` (el paso no se puede dar).
 */
internal object NewtonInterno {
    private val RAIZ_EPS = sqrt(2.220446049250313E-16)

    fun resolver(ev: EvaluadorEdo, t: Double, psi: DoubleArray, hg: Double, z0: DoubleArray, escala: Double): DoubleArray? {
        val n = psi.size
        val z = z0.copyOf()
        val fz = DoubleArray(n)
        val tolRel = 1e-10
        val tolAbs = 1e-10 * escala
        for (intento in 0..1) {
            val lu = factorizar(jacobiano(ev, t, z, escala), hg) ?: return null
            var anterior = Double.POSITIVE_INFINITY
            for (it in 1..10) {
                ev.ev(t, z, fz)
                val r = DoubleArray(n) { -(z[it] - psi[it] - hg * fz[it]) }
                val d = lu.resolver(r)
                var norma = 0.0
                for (i in 0 until n) {
                    z[i] += d[i]
                    if (!z[i].isFinite()) return null
                    norma = max(norma, abs(d[i]) / (tolRel * abs(z[i]) + tolAbs))
                }
                if (norma <= 1.0) return z
                if (it >= 3 && norma > 0.9 * anterior) break // se estanca o diverge: otra J
                anterior = norma
            }
        }
        return null
    }

    private fun jacobiano(ev: EvaluadorEdo, t: Double, z: DoubleArray, escala: Double): Array<DoubleArray> {
        ev.jacobianoAnalitico(t, z)?.let { return it }
        val n = z.size
        val f0 = DoubleArray(n)
        ev.ev(t, z, f0)
        val j = Array(n) { DoubleArray(n) }
        val f1 = DoubleArray(n)
        val zz = z.copyOf()
        for (c in 0 until n) {
            val d = RAIZ_EPS * max(abs(z[c]), max(1e-3 * escala, Double.MIN_VALUE))
            zz[c] = z[c] + d
            val dd = zz[c] - z[c]
            ev.ev(t, zz, f1)
            for (i in 0 until n) j[i][c] = (f1[i] - f0[i]) / dd
            zz[c] = z[c]
        }
        return j
    }

    /** LU con pivoteo parcial de I − hγJ (dimensión pequeña: la del sistema). */
    class Lu(private val a: Array<DoubleArray>, private val p: IntArray) {
        fun resolver(b0: DoubleArray): DoubleArray {
            val n = b0.size
            val b = DoubleArray(n) { b0[p[it]] }
            for (i in 0 until n) for (k in 0 until i) b[i] -= a[i][k] * b[k]
            for (i in n - 1 downTo 0) {
                for (k in i + 1 until n) b[i] -= a[i][k] * b[k]
                b[i] /= a[i][i]
            }
            return b
        }
    }

    private fun factorizar(j: Array<DoubleArray>, hg: Double): Lu? {
        val n = j.size
        val a = Array(n) { i -> DoubleArray(n) { k -> (if (i == k) 1.0 else 0.0) - hg * j[i][k] } }
        val p = IntArray(n) { it }
        var maximo = 0.0
        for (fila in a) for (v in fila) maximo = max(maximo, abs(v))
        for (k in 0 until n) {
            var piv = k
            for (i in k + 1 until n) if (abs(a[i][k]) > abs(a[piv][k])) piv = i
            if (!(abs(a[piv][k]) > n * 2.220446049250313E-16 * maximo)) return null
            if (piv != k) { val t = a[k]; a[k] = a[piv]; a[piv] = t; val q = p[k]; p[k] = p[piv]; p[piv] = q }
            for (i in k + 1 until n) {
                a[i][k] /= a[k][k]
                for (c in k + 1 until n) a[i][c] -= a[i][k] * a[k][c]
            }
        }
        return Lu(a, p)
    }
}

/**
 * **Implícitos de paso variable** (PLAN, decisión 7): trapecio y BDF2 con paso variable, error local estimado con un predictor explícito
 * (la parábola por yₙ₋₁, yₙ y fₙ; «artificio de Milne», Hairer, Nørsett y Wanner, *Solving ODE I*, §III.7) y salida densa de Hermite.
 * - **Trapecio**: z = yₙ + h/2·(fₙ + f(tₙ₊₁, z)); constante del error 1/12.
 * - **BDF2 de paso variable** (ω = hₙ/hₙ₋₁): z − (1+ω)²/(1+2ω)·yₙ + ω²/(1+2ω)·yₙ₋₁ = h(1+ω)/(1+2ω)·f(tₙ₊₁, z) (Grigorieff, 1983); estable
 *   para ω < 1 + √2, así que el paso crece como mucho ×2. El primer paso es de trapecio.
 * El error es c/(c − c_p)·(z − predicción), con c la constante del método y c_p = −(1 + 1/ω)/6 la del predictor. Control
 * 0,9·err^(−1/3) en norma cuadrática media con sc = atol + rtol·máx(|yₙ|, |yₙ₊₁|); un Newton que no converge divide h entre 4.
 */
internal object AdaptativoImplicito {
    private const val EPS = 2.220446049250313E-16

    class Salida(val t: DoubleArray, val y: List<DoubleArray>, val aceptados: Long, val rechazados: Long)

    fun integrar(
        bdf: Boolean, ev: EvaluadorEdo, t0: Double, t1: Double, y0: DoubleArray, rtol: Double, atol: ToleranciaAbsoluta, escala: Double,
        puntos: Int, maxPasos: Long, eventos: DetectorEventos?, ctx: ContextoCalculo,
    ): Salida {
        val n = y0.size
        val dir = sign(t1 - t0)
        val total = t1 - t0
        val rejilla = DoubleArray(puntos) { if (it == puntos - 1) t1 else t0 + total * it / (puntos - 1) }
        val ts = arrayListOf(t0)
        val ys = arrayListOf(y0.copyOf())
        var siguiente = 1
        var t = t0
        var y = y0.copyOf()
        var f = DoubleArray(n).also { ev.ev(t, y, it) }
        eventos?.inicio(t, y)
        var yPrevio: DoubleArray? = null
        var hPrevio = 0.0
        var h = dir * DormandPrince.pasoInicial(ev, t, y, f, rtol, atol.valor(), abs(total), 1.0 / 3)
        var aceptados = 0L
        var rechazados = 0L
        var trasRechazo = false
        val maxFactor = if (bdf) 2.0 else 5.0
        while (siguiente < puntos) {
            if (aceptados + rechazados >= maxPasos) throw DormandPrince.DemasiadosPasos(t)
            if (abs(h) < 16 * EPS * max(abs(t), abs(total) * 1e-3)) throw DormandPrince.Singularidad(t)
            if (dir * (t + h - t1) > 0) h = t1 - t
            val yp = yPrevio
            val pred: DoubleArray
            val psi: DoubleArray
            val gamma: Double
            val factorError: Double
            if (yp == null) {
                pred = DoubleArray(n) { y[it] + h * f[it] } // Euler: el primer paso se estima con holgura
                psi = DoubleArray(n) { y[it] + 0.5 * h * f[it] }
                gamma = 0.5
                factorError = 1.0
            } else {
                val w = h / hPrevio
                pred = DoubleArray(n) { val c = (yp[it] - y[it] + f[it] * hPrevio) / (hPrevio * hPrevio); y[it] + f[it] * h + c * h * h }
                val cp = -(1 + 1 / w) / 6
                if (bdf) {
                    val a1 = -(1 + w) * (1 + w) / (1 + 2 * w)
                    val a2 = w * w / (1 + 2 * w)
                    psi = DoubleArray(n) { -a1 * y[it] - a2 * yp[it] }
                    gamma = (1 + w) / (1 + 2 * w)
                    val s2 = -(1 + 1 / w)
                    val cm = -(a1 * -1.0 + a2 * s2 * s2 * s2) / 6
                    factorError = cm / (cm - cp)
                } else {
                    psi = DoubleArray(n) { y[it] + 0.5 * h * f[it] }
                    gamma = 0.5
                    factorError = (1.0 / 12) / (1.0 / 12 - cp)
                }
            }
            val z = NewtonInterno.resolver(ev, t + h, psi, h * gamma, pred, escala)
            if (z == null) {
                rechazados++
                h /= 4
                trasRechazo = true
                continue
            }
            var err = 0.0
            val atolPaso = atol.valor()
            for (i in 0 until n) {
                val sc = atolPaso + rtol * max(abs(y[i]), abs(z[i]))
                val e = factorError * (z[i] - pred[i]) / sc
                err += e * e
            }
            err = sqrt(err / n)
            if (!err.isFinite()) err = 1e10
            if (err <= 1.0) {
                val tn = t + h
                for (v in z) if (!v.isFinite() || abs(v) > 1e150) throw DormandPrince.Singularidad(tn)
                val fz = DoubleArray(n).also { ev.ev(tn, z, it) }
                val denso = DetectorEventos.hermite(t, y, f, tn, z, fz)
                val terminal = eventos?.paso(t, tn, z, denso)
                val limite = terminal?.t ?: tn
                while (siguiente < puntos && dir * (rejilla[siguiente] - limite) <= 0) {
                    val tt = rejilla[siguiente]
                    ys.add(if (tt == tn) z.copyOf() else denso(tt))
                    ts.add(tt)
                    siguiente++
                }
                aceptados++
                if (terminal != null) {
                    if (ts.last() != terminal.t) { ts.add(terminal.t); ys.add(terminal.y) }
                    return Salida(ts.toDoubleArray(), ys, aceptados, rechazados)
                }
                yPrevio = y
                hPrevio = h
                t = tn
                y = z
                atol.ver(y)
                f = fz
                val fac = if (err == 0.0) maxFactor else min(maxFactor, max(0.2, 0.9 * err.pow(-1.0 / 3)))
                h *= if (trasRechazo) min(1.0, fac) else fac
                trasRechazo = false
                ctx.punto()
            } else {
                rechazados++
                h *= max(0.2, 0.9 * err.pow(-1.0 / 3))
                trasRechazo = true
            }
        }
        return Salida(ts.toDoubleArray(), ys, aceptados, rechazados)
    }
}
