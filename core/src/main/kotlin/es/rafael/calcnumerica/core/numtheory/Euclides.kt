package es.rafael.calcnumerica.core.numtheory

import java.lang.Math
import java.math.BigInteger
import kotlin.math.abs

/** Una fila del algoritmo de Euclides extendido: rₖ₋₁ = qₖ·rₖ + rₖ₊₁, con sₖ·a + tₖ·b = rₖ. */
data class FilaEuclides(val k: Int, val dividendo: BigInteger, val divisor: BigInteger, val cociente: BigInteger, val resto: BigInteger, val s: BigInteger, val t: BigInteger)

/** El máximo común divisor g y los coeficientes de Bézout s, t con a·s + b·t = g. */
data class Bezout(val g: Long, val s: Long, val t: Long)

/**
 * Máximo común divisor, mínimo común múltiplo y el algoritmo de Euclides extendido (fase 21C; Knuth, *TAOCP* vol. 2, §4.5.2, algoritmos A y X).
 * mcd(0, 0) = 0 por convenio; el resultado es siempre ≥ 0. Los enteros de la calculadora caben en [−(2⁶³ − 1), 2⁶³ − 1] (nunca `Long.MIN_VALUE`).
 */
object Euclides {
    fun mcd(a: Long, b: Long): Long {
        var x = abs(a)
        var y = abs(b)
        while (y != 0L) {
            val r = x % y
            x = y
            y = r
        }
        return x
    }

    /** mcm(a, b) = |a·b|/mcd ≥ 0 (mcm(a, 0) = 0), o `null` si supera 2⁶³ − 1. */
    fun mcm(a: Long, b: Long): Long? {
        if (a == 0L || b == 0L) return 0L
        val g = mcd(a, b)
        return try {
            Math.multiplyExact(abs(a) / g, abs(b))
        } catch (e: ArithmeticException) {
            null
        }
    }

    /**
     * Euclides extendido: g = mcd(a, b) ≥ 0 y s, t con a·s + b·t = g. Los coeficientes cumplen |s| ≤ |b|/(2g) y |t| ≤ |a|/(2g) (salvo casos
     * triviales), así que caben en un `Long` y los productos intermedios no desbordan.
     */
    fun extendido(a: Long, b: Long): Bezout {
        var r0 = a
        var r1 = b
        var s0 = 1L
        var s1 = 0L
        var t0 = 0L
        var t1 = 1L
        while (r1 != 0L) {
            val q = r0 / r1
            var tmp = r0 - q * r1; r0 = r1; r1 = tmp
            tmp = s0 - q * s1; s0 = s1; s1 = tmp
            tmp = t0 - q * t1; t0 = t1; t1 = tmp
        }
        return if (r0 < 0) Bezout(-r0, -s0, -t0) else Bezout(r0, s0, t0)
    }

    /**
     * Las filas del algoritmo extendido para enteros de cualquier tamaño (el módulo «Números enteros»): de (|a|, |b|) hasta el resto 0. La
     * fila k guarda rₖ₋₁ = qₖ·rₖ + rₖ₊₁ y los coeficientes de rₖ; la última fila con resto 0 tiene el mcd como divisor.
     */
    fun filas(a: BigInteger, b: BigInteger): List<FilaEuclides> {
        val filas = ArrayList<FilaEuclides>()
        var r0 = a.abs()
        var r1 = b.abs()
        var s0 = BigInteger.ONE
        var s1 = BigInteger.ZERO
        var t0 = BigInteger.ZERO
        var t1 = BigInteger.ONE
        // signos: s y t se refieren a |a| y |b|; se corrigen al final para a y b
        val sa = if (a.signum() < 0) BigInteger.ONE.negate() else BigInteger.ONE
        val sb = if (b.signum() < 0) BigInteger.ONE.negate() else BigInteger.ONE
        var k = 1
        while (r1.signum() != 0) {
            val (q, r) = r0.divideAndRemainder(r1).let { it[0] to it[1] }
            val s2 = s0 - q * s1
            val t2 = t0 - q * t1
            filas.add(FilaEuclides(k++, r0, r1, q, r, s1 * sa, t1 * sb))
            r0 = r1; r1 = r
            s0 = s1; s1 = s2
            t0 = t1; t1 = t2
        }
        return filas
    }
}
