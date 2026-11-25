package es.rafael.calcnumerica.core.special

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * **Funciones de Airy** Ai(x) y Bi(x), las soluciones de y″ = x·y (fase 28A; Abramowitz y Stegun §10.4, DLMF §9).
 *
 * - |x| ≥ 10: los desarrollos asintóticos de A&S 10.4.59–10.4.64 (ζ = ⅔|x|^(3/2) ≥ 21, así que su error de truncamiento óptimo, ≈ e^(−2ζ), queda
 *   por debajo de 10⁻¹⁸). ζ se calcula en doble-doble y la fase ζ + π/4 se forma con sin ζ y cos ζ de la biblioteca (que reducen bien el
 *   argumento), para no perder cifras cuando |x| es grande; e^(−ζ) se corrige con la parte baja de ζ.
 * - |x| < 10: la serie de Taylor de la EDO, y_{k+2} = (x₀·y_k + y_{k−1})/((k + 1)(k + 2)), a pasos de longitud ≤ ½, siempre en la dirección
 *   ESTABLE: Bi crece hacia la derecha, así que se integra desde x = 0 (valores iniciales exactos, A&S 10.4.4–10.4.5); Ai decrece, así que para
 *   x > 1 se integra hacia la izquierda desde x = 10 (valores asintóticos) y para x ≤ 1 desde 0. En el lado oscilante (x < 0) el problema es
 *   neutro y el error crece con el número de pasos: en [−5, 0] se integra desde 0 y en (−10, −5) desde −10 (valores asintóticos).
 */
object Airy {
    private const val R = 10.0
    private const val PASO = 0.5
    private const val EPS = 1e-17

    /** Ai(0) = 1/(3^(2/3)·Γ(2/3)), Ai′(0) = −1/(3^(1/3)·Γ(1/3)), Bi(0) = √3·Ai(0), Bi′(0) = −√3·Ai′(0). */
    private const val AI0 = 0.3550280538878172392600631860041831763980
    private const val DAI0 = -0.2588194037928067984051835601892039634791
    private const val BI0 = 0.6149266274460007351509223690936135535947
    private const val DBI0 = 0.4482883573538263579148237103988283908662

    /** (Ai(10), Ai′(10)) por el desarrollo asintótico, el punto de partida de Ai en (1, 10). */
    private val enR: DoubleArray by lazy { positivo(R, false) }

    /** (Ai(−10), Bi(−10), Ai′(−10), Bi′(−10)): en (−10, −5) se integra desde −10 y en [−5, 0] desde 0, para no pasar de 10 pasos. */
    private val enMenosR: DoubleArray by lazy { negativo(R) }

    fun ai(x: Double): Double = when {
        x.isNaN() -> Double.NaN
        x == Double.POSITIVE_INFINITY -> 0.0
        x == Double.NEGATIVE_INFINITY -> 0.0
        x >= R -> positivo(x, false)[0]
        x <= -R -> negativo(-x)[0]
        x > 1 -> integrar(R, enR[0], enR[1], x)
        x < -R / 2 -> integrar(-R, enMenosR[0], enMenosR[2], x)
        else -> integrar(0.0, AI0, DAI0, x)
    }

    fun bi(x: Double): Double = when {
        x.isNaN() -> Double.NaN
        x == Double.POSITIVE_INFINITY -> Double.POSITIVE_INFINITY
        x == Double.NEGATIVE_INFINITY -> 0.0
        x >= R -> positivo(x, true)[0]
        x <= -R -> negativo(-x)[1]
        x < -R / 2 -> integrar(-R, enMenosR[1], enMenosR[3], x)
        else -> integrar(0.0, BI0, DBI0, x)
    }

    /** Integra y″ = x·y desde (x0, y, y′) hasta [x] por la serie de Taylor a pasos de longitud ≤ [PASO]. */
    private fun integrar(x0: Double, y0: Double, dy0: Double, x: Double): Double {
        if (x == x0) return y0
        val n = ceil(abs(x - x0) / PASO).toInt()
        val h = (x - x0) / n
        var y = y0
        var dy = dy0
        for (k in 0 until n) {
            val c = x0 + k * h
            val r = taylor(c, y, dy, if (k == n - 1) x - c else h)
            y = r[0]
            dy = r[1]
        }
        return y
    }

    /** y(c + h) e y′(c + h) para y″ = x·y con y(c) = [y], y′(c) = [dy]. */
    private fun taylor(c: Double, y: Double, dy: Double, h: Double): DoubleArray {
        // a_k: coeficientes de Taylor en c; a₂ = c·a₀/2, a_k = (c·a_{k−2} + a_{k−3})/(k(k − 1))
        var am3 = 0.0
        var am2 = y
        var am1 = dy
        var suma = y + dy * h
        var sumaD = dy
        var potencia = h // h^(k−1)
        var despreciables = 0
        var k = 2
        while (k < 120) {
            val a = (c * am2 + am3) / (k * (k - 1.0))
            val termD = k * a * potencia
            potencia *= h
            val term = a * potencia
            suma += term
            sumaD += termD
            despreciables = if (abs(term) <= EPS * abs(suma) && abs(termD) <= EPS * abs(sumaD)) despreciables + 1 else 0
            if (despreciables >= 3) break
            am3 = am2
            am2 = am1
            am1 = a
            k++
        }
        return doubleArrayOf(suma, sumaD)
    }

    /** uₖ = (2k + 1)(2k + 3)…(6k − 1)/(216ᵏ·k!) y vₖ = −(6k + 1)/(6k − 1)·uₖ (A&S 10.4.58), hasta que dejan de servir para ζ ≥ 21. */
    private val U: DoubleArray by lazy {
        val u = DoubleArray(60)
        u[0] = 1.0
        for (k in 1 until u.size) u[k] = u[k - 1] * (6 * k - 5.0) * (6 * k - 3.0) * (6 * k - 1.0) / (216.0 * k * (2 * k - 1.0))
        u
    }
    private val V: DoubleArray by lazy { DoubleArray(U.size) { k -> if (k == 0) 1.0 else -(6 * k + 1.0) / (6 * k - 1.0) * U[k] } }

    /** Suma Σ sᵏ cₖ/ζᵏ (s = ±1) hasta el término más pequeño o hasta ε. */
    private fun sumaAsintotica(c: DoubleArray, zeta: Double, alterna: Boolean): Double {
        var suma = 0.0
        var potencia = 1.0
        var anterior = Double.MAX_VALUE
        for (k in c.indices) {
            val t = c[k] * potencia
            if (abs(t) > anterior) break
            suma += if (alterna && k % 2 == 1) -t else t
            if (abs(t) <= EPS * abs(suma)) break
            anterior = abs(t)
            potencia /= zeta
        }
        return suma
    }

    /** x ≥ 10: [Ai(x), Ai′(x)] o [Bi(x), Bi′(x)] (A&S 10.4.59–10.4.66). */
    private fun positivo(x: Double, b: Boolean): DoubleArray {
        val z = DobleDoble.zetaAiry(x)
        val raiz4 = sqrt(sqrt(x))
        val sp = sqrt(PI)
        return if (!b) {
            if (z[0] > 745) return doubleArrayOf(0.0, -0.0)
            val e = exp(-z[0]) * (1 - z[1])
            doubleArrayOf(e / (2 * sp * raiz4) * sumaAsintotica(U, z[0], true), -raiz4 * e / (2 * sp) * sumaAsintotica(V, z[0], true))
        } else {
            if (z[0] > 710) return doubleArrayOf(Double.POSITIVE_INFINITY, Double.POSITIVE_INFINITY)
            val e = exp(z[0]) * (1 + z[1])
            doubleArrayOf(e / (sp * raiz4) * sumaAsintotica(U, z[0], false), raiz4 * e / sp * sumaAsintotica(V, z[0], false))
        }
    }

    /**
     * t = −x ≥ 10: [Ai(−t), Bi(−t), Ai′(−t), Bi′(−t)] (A&S 10.4.60, 10.4.64, 10.4.62 y 10.4.67), con P = Σ(−1)ᵏu₂ₖζ^(−2k),
     * Q = Σ(−1)ᵏu₂ₖ₊₁ζ^(−2k−1) y sus análogas R y S con los vₖ.
     */
    private fun negativo(t: Double): DoubleArray {
        val z = DobleDoble.zetaAiry(t)
        val zeta = z[0]
        val (p, q) = pares(U, zeta)
        val (rr, ss) = pares(V, zeta)
        // θ = ζ + π/4: sin θ = (sin ζ + cos ζ)/√2 y cos θ = (cos ζ − sin ζ)/√2, con la corrección de la parte baja de ζ
        val s0 = sin(zeta)
        val c0 = cos(zeta)
        val s = s0 + z[1] * c0
        val c = c0 - z[1] * s0
        val r2 = sqrt(0.5)
        val sinT = (s + c) * r2
        val cosT = (c - s) * r2
        val raiz4 = sqrt(sqrt(t))
        val factor = 1 / (sqrt(PI) * raiz4)
        val factorD = raiz4 / sqrt(PI)
        return doubleArrayOf(
            factor * (sinT * p - cosT * q), factor * (cosT * p + sinT * q),
            -factorD * (cosT * rr + sinT * ss), factorD * (sinT * rr - cosT * ss),
        )
    }

    /** (Σ(−1)ᵏc₂ₖζ^(−2k), Σ(−1)ᵏc₂ₖ₊₁ζ^(−2k−1)) hasta el término más pequeño o hasta ε. */
    private fun pares(c: DoubleArray, zeta: Double): Pair<Double, Double> {
        var p = 0.0
        var q = 0.0
        var potencia = 1.0
        var anterior = Double.MAX_VALUE
        for (k in c.indices) {
            val termino = c[k] * potencia
            if (abs(termino) > anterior) break
            val signo = if ((k / 2) % 2 == 0) 1.0 else -1.0
            if (k % 2 == 0) p += signo * termino else q += signo * termino
            if (abs(termino) <= EPS * 1e-2) break
            anterior = abs(termino)
            potencia /= zeta
        }
        return p to q
    }
}
