package es.rafael.calcnumerica.core.numtheory

import java.math.BigInteger

/** El veredicto de primalidad de un entero de cualquier tamaño. */
enum class Primalidad {
    PRIMO,
    COMPUESTO,

    /** Supera Miller–Rabin con [MillerRabin.BASES_GRANDES] bases pero n ≥ 2⁶⁴: no es una demostración (la probabilidad de error es < 4⁻²⁴). */
    PROBABLE_PRIMO,
}

/**
 * Primalidad por **Miller–Rabin** (fase 21C; G. L. Miller, 1976; M. O. Rabin, 1980).
 *
 * Para n < 2⁶⁴ es DETERMINISTA con las 7 bases {2, 325, 9375, 28178, 450775, 9780504, 1795265022} de Jim Sinclair (2011, comprobado
 * exhaustivamente hasta 2⁶⁴ por Feitsma y Galway): ningún compuesto menor que 2⁶⁴ es pseudoprimo fuerte a la vez para las siete. Antes se
 * descartan los múltiplos de los primos menores que 100. Para n ≥ 2⁶⁴ se usan como bases los 24 primeros primos y el resultado es «probable».
 */
object MillerRabin {
    private val BASES_64 = longArrayOf(2, 325, 9375, 28178, 450775, 9780504, 1795265022)

    /** Los primos menores que 100 (para la criba previa). */
    internal val PRIMOS_PEQUENOS = longArrayOf(2, 3, 5, 7, 11, 13, 17, 19, 23, 29, 31, 37, 41, 43, 47, 53, 59, 61, 67, 71, 73, 79, 83, 89, 97)

    /** Bases para n ≥ 2⁶⁴: los 24 primeros primos. */
    const val BASES_GRANDES = 24

    fun esPrimo(n: Long): Boolean {
        if (n < 2) return false
        for (p in PRIMOS_PEQUENOS) {
            if (n == p) return true
            if (n % p == 0L) return false
        }
        if (n < 10_000L) return true // sin divisores primos < 100 ≤ √n
        var d = n - 1
        var s = 0
        while (d and 1L == 0L) { d = d shr 1; s++ }
        val mg = Modular.Montgomery(n)
        val uno = mg.uno
        val menosUno = mg.restar(0L, uno)
        bases@ for (b in BASES_64) {
            val a = b % n
            if (a == 0L) continue
            var x = mg.potencia(mg.entrar(a), d)
            if (x == uno || x == menosUno) continue
            for (r in 1 until s) {
                x = mg.mul(x, x)
                if (x == menosUno) continue@bases
                if (x == uno) return false
            }
            return false
        }
        return true
    }

    private val DOS: BigInteger = BigInteger.valueOf(2)
    private val DOS_64: BigInteger = BigInteger.ONE.shiftLeft(64)
    private val MAX_LONG: BigInteger = BigInteger.valueOf(Long.MAX_VALUE)

    /** Primalidad de un entero de cualquier tamaño: demostrada si n < 2⁶⁴, «probable» si no. */
    fun primalidad(n: BigInteger): Primalidad {
        if (n <= MAX_LONG) return if (n.signum() > 0 && esPrimo(n.toLong())) Primalidad.PRIMO else Primalidad.COMPUESTO
        for (p in PRIMOS_PEQUENOS) if (n.mod(BigInteger.valueOf(p)).signum() == 0) return Primalidad.COMPUESTO
        val nMenos1 = n - BigInteger.ONE
        val s = nMenos1.lowestSetBit
        val d = nMenos1.shiftRight(s)
        val bases = if (n < DOS_64) BASES_64.map { BigInteger.valueOf(it) } else PRIMOS_PEQUENOS.take(BASES_GRANDES).map { BigInteger.valueOf(it) }
        bases@ for (b in bases) {
            val a = b.mod(n)
            if (a.signum() == 0) continue
            var x = a.modPow(d, n)
            if (x == BigInteger.ONE || x == nMenos1) continue
            for (r in 1 until s) {
                x = x.multiply(x).mod(n)
                if (x == nMenos1) continue@bases
                if (x == BigInteger.ONE) return Primalidad.COMPUESTO
            }
            return Primalidad.COMPUESTO
        }
        return if (n < DOS_64) Primalidad.PRIMO else Primalidad.PROBABLE_PRIMO
    }

    /** El menor primo > n, o `null` si no cabe en 2⁶³ − 1 (el mayor primo representable es 2⁶³ − 25). */
    fun siguiente(n: Long): Long? {
        if (n < 2) return 2
        var k = if (n and 1L == 0L) n + 1 else n + 2
        while (k > 0) { // k ≤ 0: se ha desbordado
            if (esPrimo(k)) return k
            if (k > Long.MAX_VALUE - 2) return null
            k += 2
        }
        return null
    }

    /** El menor primo > n para enteros de cualquier tamaño (con el veredicto «probable» por encima de 2⁶⁴). */
    fun siguiente(n: BigInteger): Pair<BigInteger, Primalidad> {
        if (n < DOS) return DOS to Primalidad.PRIMO
        var k = if (n.testBit(0)) n + DOS else n + BigInteger.ONE
        while (true) {
            val v = primalidad(k)
            if (v != Primalidad.COMPUESTO) return k to v
            k += DOS
        }
    }
}
