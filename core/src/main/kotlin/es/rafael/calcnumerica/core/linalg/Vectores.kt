package es.rafael.calcnumerica.core.linalg

import es.rafael.calcnumerica.core.plataforma.toDouble
import java.lang.Math
import es.rafael.calcnumerica.core.common.AcumuladorNeumaier
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.sqrt

/**
 * Operaciones con vectores reales para la calculadora (fase 19E). Todas devuelven el resultado IEEE crudo (un desbordamiento da ±∞ y lo trata quien
 * llama); las sumas son compensadas y los productos exactos donde la cancelación lo pide.
 *
 * - Producto escalar: algoritmo Dot2 de Ogita, Rump y Oishi (2005), con TwoProduct de Dekker (1971) y TwoSum de Knuth: tan preciso como si se
 *   calculara con el doble de precisión y luego se redondeara. Sin `Math.fma` (no existe en API 24).
 * - Producto vectorial: cada componente a·d − b·c con los dos productos exactos (Dekker), así que no se pierde nada por cancelación.
 * - Norma 2 sin desbordamiento ni subdesbordamiento: se escala por una potencia de 2 (exacto) antes de elevar al cuadrado, como `hypot`/LAPACK `dnrm2`.
 * - Ángulo: la fórmula de Kahan θ = 2·atan2(‖û − v̂‖, ‖û + v̂‖), precisa también para ángulos diminutos o casi llanos (acos(u·v/(‖u‖‖v‖)) pierde la
 *   mitad de las cifras cerca de 0 y de π). W. Kahan, «How futile are mindless assessments of roundoff in floating-point computation?» (2006), §12.
 * - Sumas acumuladas y trapecio con la suma compensada de Neumaier (1974).
 */
object Vectores {
    private const val DIVISOR = 134217729.0 // 2²⁷ + 1 (Veltkamp)
    private const val GRANDE = 6.696928794914171E299 // 2⁹⁹⁶: por encima, el divisor de Veltkamp desbordaría

    /** a·b = alto + bajo exacto (Dekker, 1971), salvo desbordamiento o subdesbordamiento. */
    private fun dosProducto(a: Double, b: Double, salida: DoubleArray) {
        val p = a * b
        salida[0] = p
        if (!p.isFinite() || p == 0.0) { salida[1] = 0.0; return }
        val (ah, al) = partir(a)
        val (bh, bl) = partir(b)
        salida[1] = ((ah * bh - p) + ah * bl + al * bh) + al * bl
    }

    /** Partición de Veltkamp: a = alto + bajo con 26 bits cada uno (escalando por 2⁻²⁸, exacto, si a es enorme). */
    private fun partir(a: Double): Pair<Double, Double> {
        if (abs(a) > GRANDE) {
            val (h, l) = partir(a * 3.725290298461914E-9) // 2⁻²⁸
            return h * 268435456.0 to l * 268435456.0
        }
        val c = DIVISOR * a
        val h = c - (c - a)
        return h to (a - h)
    }

    /** u·v con la precisión de Dot2 (Ogita, Rump y Oishi, 2005). Los tamaños deben coincidir. */
    fun productoEscalar(u: DoubleArray, v: DoubleArray): Double {
        require(u.size == v.size)
        if (u.isEmpty()) return 0.0
        val t = DoubleArray(2)
        dosProducto(u[0], v[0], t)
        var p = t[0]
        var s = t[1]
        for (i in 1 until u.size) {
            dosProducto(u[i], v[i], t)
            val h = t[0]
            val x = p + h
            val z = x - p
            val q = (p - (x - z)) + (h - z) // TwoSum
            p = x
            s += q + t[1]
        }
        return if (p.isInfinite()) p else p + s
    }

    /** a·b − c·d con los dos productos exactos: el único redondeo es el final (salvo productos fuera de rango). */
    private fun diferenciaDeProductos(a: Double, b: Double, c: Double, d: Double): Double {
        val t = DoubleArray(2)
        dosProducto(a, b, t)
        val p0 = t[0]
        val p1 = t[1]
        dosProducto(c, d, t)
        return (p0 - t[0]) + (p1 - t[1])
    }

    /** ¿a·b = c·d exactamente? (las parejas de Dekker son únicas). */
    private fun productosIguales(a: Double, b: Double, c: Double, d: Double): Boolean {
        val t = DoubleArray(2)
        val s = DoubleArray(2)
        dosProducto(a, b, t)
        dosProducto(c, d, s)
        return t[0] == s[0] && t[1] == s[1]
    }

    /** u × v (tres componentes). */
    fun productoVectorial(u: DoubleArray, v: DoubleArray): DoubleArray {
        require(u.size == 3 && v.size == 3)
        return doubleArrayOf(
            diferenciaDeProductos(u[1], v[2], u[2], v[1]),
            diferenciaDeProductos(u[2], v[0], u[0], v[2]),
            diferenciaDeProductos(u[0], v[1], u[1], v[0]),
        )
    }

    /** El exponente e con máx|vᵢ| ∈ [2ᵉ, 2ᵉ⁺¹), también si es subnormal; `null` si el vector es nulo. */
    private fun exponente(v: DoubleArray): Int? {
        var m = 0.0
        for (x in v) m = maxOf(m, abs(x))
        if (m == 0.0) return null
        if (m.isInfinite()) return Int.MAX_VALUE
        val e = Math.getExponent(m)
        return if (e >= java.lang.Double.MIN_EXPONENT) e else Math.getExponent(m * 1.8014398509481984E16) - 54 // 2⁵⁴
    }

    /** ‖v‖₂ sin desbordar ni perder los subnormales: v·2⁻ᵉ (exacto) tiene componentes ≤ 2 y la suma de cuadrados no se sale de rango. */
    fun norma2(v: DoubleArray): Double {
        val e = exponente(v) ?: return 0.0
        if (e == Int.MAX_VALUE) return Double.POSITIVE_INFINITY
        val w = DoubleArray(v.size) { Math.scalb(v[it], -e) }
        return Math.scalb(sqrt(productoEscalar(w, w)), e)
    }

    /** ‖v‖₁ con suma compensada. */
    fun norma1(v: DoubleArray): Double = sumaNeumaier(DoubleArray(v.size) { abs(v[it]) })

    /** ‖v‖∞ = máx|vᵢ|. */
    fun normaInfinito(v: DoubleArray): Double = v.fold(0.0) { m, x -> maxOf(m, abs(x)) }

    /** v/‖v‖₂ (v no nulo). */
    private fun unitario(v: DoubleArray): DoubleArray {
        val e = exponente(v)!!
        val w = DoubleArray(v.size) { Math.scalb(v[it], -e) }
        val n = sqrt(productoEscalar(w, w))
        return DoubleArray(v.size) { w[it] / n }
    }

    /** ¿u y v son exactamente proporcionales? (uₖvⱼ = uⱼvₖ para la mayor componente k de u). */
    private fun paralelos(u: DoubleArray, v: DoubleArray): Boolean {
        var k = 0
        for (i in u.indices) if (abs(u[i]) > abs(u[k])) k = i
        return u.indices.all { j -> productosIguales(u[k], v[j], u[j], v[k]) }
    }

    /** Ángulo entre u y v en radianes, en [0, π]; [mediosDePi] = 0, 1 o 2 si es exactamente 0, π/2 o π (paralelos u ortogonales), si no `null`. */
    class Angulo(val radianes: Double, val mediosDePi: Int?)

    /** El ángulo entre dos vectores no nulos del mismo tamaño (fórmula de Kahan); exacto si son ortogonales o paralelos. */
    fun angulo(u: DoubleArray, v: DoubleArray): Angulo {
        val d = productoEscalar(u, v)
        if (d == 0.0) return Angulo(Math.PI / 2, 1)
        if (paralelos(u, v)) return if (d > 0) Angulo(0.0, 0) else Angulo(Math.PI, 2)
        val a = unitario(u)
        val b = unitario(v)
        val resta = norma2(DoubleArray(a.size) { a[it] - b[it] })
        val suma = norma2(DoubleArray(a.size) { a[it] + b[it] })
        return Angulo(2 * atan2(resta, suma), null)
    }

    /** Proyección de u sobre la recta de v (no nulo): (u·v̂)·v̂. */
    fun proyeccion(u: DoubleArray, v: DoubleArray): DoubleArray {
        val w = unitario(v)
        val c = productoEscalar(u, w)
        return DoubleArray(v.size) { c * w[it] }
    }

    /**
     * n puntos equiespaciados de a a b con los dos extremos EXACTOS: la primera mitad se cuenta desde a y la segunda desde b (así es simétrica:
     * linspace(−1, 1, 5) tiene el 0 exacto). Si b − a desborda, a·(1 − t) + b·t.
     */
    fun linspace(a: Double, b: Double, n: Int): DoubleArray {
        require(n >= 2)
        val ancho = b - a
        val m = n - 1
        return DoubleArray(n) { k ->
            when {
                k == 0 -> a
                k == m -> b
                !ancho.isFinite() -> { val t = k.toDouble() / m; a * (1 - t) + b * t }
                2 * k <= m -> a + ancho * (k.toDouble() / m)
                else -> b - ancho * ((m - k).toDouble() / m)
            }
        }
    }

    /** Suma compensada de Neumaier ([AcumuladorNeumaier]); un desbordamiento da ±∞ (sin la guarda, la compensación ∞ − ∞ daría NaN). */
    fun sumaNeumaier(x: DoubleArray): Double {
        val a = AcumuladorNeumaier()
        var ingenua = 0.0
        for (v in x) {
            ingenua += v
            if (ingenua.isInfinite()) return ingenua
            a.sumar(v)
        }
        return a.total()
    }

    /** Sumas parciales v₁, v₁ + v₂, … con la suma compensada de Neumaier (cada una redondeada una sola vez); ±∞ desde que se desborde. */
    fun sumaAcumulada(v: DoubleArray): DoubleArray {
        val a = AcumuladorNeumaier()
        var ingenua = 0.0
        return DoubleArray(v.size) { i ->
            ingenua += v[i]
            if (ingenua.isInfinite()) return@DoubleArray ingenua
            a.sumar(v[i])
            a.total()
        }
    }

    /** Diferencias v₂ − v₁, v₃ − v₂, … (n − 1 elementos). */
    fun diferencias(v: DoubleArray): DoubleArray = DoubleArray(v.size - 1) { v[it + 1] - v[it] }

    /** Regla del trapecio sobre los datos (x, y), o con paso 1 si [x] es `null`: ½·Σ (xᵢ₊₁ − xᵢ)(yᵢ + yᵢ₊₁), con suma compensada. */
    fun trapecio(x: DoubleArray?, y: DoubleArray): Double {
        require(y.size >= 2 && (x == null || x.size == y.size))
        val tramos = DoubleArray(y.size - 1) { i ->
            val h = if (x == null) 1.0 else x[i + 1] - x[i]
            h * (0.5 * y[i] + 0.5 * y[i + 1])
        }
        return sumaNeumaier(tramos)
    }
}
