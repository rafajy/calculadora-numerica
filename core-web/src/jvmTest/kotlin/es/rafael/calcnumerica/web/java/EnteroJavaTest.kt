package es.rafael.calcnumerica.web.java

import org.junit.Test
import java.math.BigInteger
import kotlin.random.Random
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/**
 * [EnteroJava] (el `java.math.BigInteger` de la web, sobre kotlin-multiplatform-bignum) frente al de Java: cada operación que usa el motor,
 * con miles de pares al azar (de 1 a 300 cifras, positivos, negativos, cero, potencias de dos y sus vecinos), debe dar EXACTAMENTE lo mismo,
 * incluidas las reglas de Java que bignum no sigue (desplazar negativos, bitLength y testBit en complemento a dos, mod siempre positivo,
 * conversión a Double redondeada al más cercano) y las excepciones.
 */
class EnteroJavaTest {
    private fun aleatorio(r: Random): BigInteger = when (r.nextInt(6)) {
        0 -> BigInteger.valueOf(r.nextLong(-20, 20))
        1 -> BigInteger.valueOf(r.nextLong())
        2 -> BigInteger.ONE.shiftLeft(r.nextInt(0, 200)).add(BigInteger.valueOf(r.nextLong(-2, 3))).multiply(BigInteger.valueOf(if (r.nextBoolean()) 1 else -1))
        else -> BigInteger((1..r.nextInt(1, 300)).map { r.nextInt(10) }.joinToString("").trimStart('0').ifEmpty { "0" }).let { if (r.nextBoolean()) it.negate() else it }
    }

    private fun e(x: BigInteger) = EnteroJava(x.toString())

    private fun igual(esperado: BigInteger, obtenido: EnteroJava, que: String) = assertEquals(esperado.toString(), obtenido.toString(), que)

    @Test
    fun `aritmética, comparación y conversiones como en Java`() {
        val r = Random(1)
        repeat(3_000) {
            val a = aleatorio(r)
            val b = aleatorio(r)
            val ea = e(a)
            val eb = e(b)
            igual(a.add(b), ea.add(eb), "$a + $b")
            igual(a.subtract(b), ea.subtract(eb), "$a - $b")
            igual(a.multiply(b), ea.multiply(eb), "$a * $b")
            igual(a.negate(), ea.negate(), "-$a")
            igual(a.abs(), ea.abs(), "|$a|")
            igual(a.gcd(b), ea.gcd(eb), "gcd($a, $b)")
            igual(a.min(b), ea.min(eb), "min")
            igual(a.max(b), ea.max(eb), "max")
            assertEquals(a.signum(), ea.signum(), "signo $a")
            assertEquals(a.compareTo(b), ea.compareTo(eb), "$a <=> $b")
            assertEquals(a == b, ea == eb, "$a == $b")
            assertEquals(a.bitLength(), ea.bitLength(), "bitLength $a")
            assertEquals(a.toLong(), ea.toLong(), "toLong $a")
            assertEquals(a.toInt(), ea.toInt(), "toInt $a")
            assertEquals(a.toDouble().toBits(), ea.toDouble().toBits(), "toDouble $a")
            assertEquals(a.toFloat().toBits(), ea.toFloat().toBits(), "toFloat $a")
            for (radix in listOf(2, 10, 16, 36)) assertEquals(a.toString(radix), ea.toString(radix), "$a en base $radix")
            val n = r.nextInt(0, 130)
            igual(a.shiftLeft(n), ea.shiftLeft(n), "$a << $n")
            igual(a.shiftRight(n), ea.shiftRight(n), "$a >> $n")
            assertEquals(a.testBit(n), ea.testBit(n), "bit $n de $a")
            igual(a.pow(n % 7), ea.pow(n % 7), "$a ^ ${n % 7}")
            if (b.signum() != 0) {
                igual(a.divide(b), ea.divide(eb), "$a / $b")
                igual(a.remainder(b), ea.remainder(eb), "$a rem $b")
                val qr = a.divideAndRemainder(b)
                val eqr = ea.divideAndRemainder(eb)
                igual(qr[0], eqr[0], "divRem q")
                igual(qr[1], eqr[1], "divRem r")
            }
            if (b.signum() > 0) {
                igual(a.mod(b), ea.mod(eb), "$a mod $b")
                val ex = BigInteger.valueOf(r.nextLong(0, 1000))
                igual(a.modPow(ex, b), ea.modPow(e(ex), eb), "$a ^ $ex mod $b")
                if (a.gcd(b) == BigInteger.ONE) igual(a.modInverse(b), ea.modInverse(eb), "$a⁻¹ mod $b")
            }
        }
    }

    @Test
    fun `los operadores de Kotlin son los de Java`() {
        val r = Random(2)
        repeat(2_000) {
            val a = aleatorio(r)
            val b = aleatorio(r).let { if (it.signum() == 0) BigInteger.ONE else it }
            val ea = e(a)
            val eb = e(b)
            igual(a + b, ea + eb, "+")
            igual(a - b, ea - eb, "-")
            igual(a * b, ea * eb, "*")
            igual(a / b, ea / eb, "/")
            igual(a % b, ea % eb, "%")
            igual(-a, -ea, "unario")
        }
    }

    @Test
    fun `leer textos como Java, y fallar igual`() {
        for (t in listOf("0", "-0", "+7", "000123", "-98765432109876543210", "12345678901234567890123456789")) igual(BigInteger(t), EnteroJava(t), t)
        for ((t, radix) in listOf("ff" to 16, "-FF" to 16, "zz" to 36, "1010" to 2)) igual(BigInteger(t, radix), EnteroJava(t, radix), "$t/$radix")
        for (t in listOf("", "-", "+", "1e5", "1.0", " 1", "1 ", "--1", "12a")) {
            assertFailsWith<NumberFormatException>("Java «$t»") { BigInteger(t) }
            assertFailsWith<NumberFormatException>("propio «$t»") { EnteroJava(t) }
        }
    }

    @Test
    fun `los casos que fallan fallan como en Java`() {
        assertFailsWith<ArithmeticException> { EnteroJava.ONE.divide(EnteroJava.ZERO) }
        assertFailsWith<ArithmeticException> { EnteroJava.ONE.mod(EnteroJava.valueOf(-3)) }
        assertFailsWith<ArithmeticException> { EnteroJava.valueOf(2).modInverse(EnteroJava.valueOf(4)) }
        assertFailsWith<ArithmeticException> { EnteroJava.ONE.pow(-1) }
        assertEquals(BigInteger.ZERO.gcd(BigInteger.ZERO).toString(), EnteroJava.ZERO.gcd(EnteroJava.ZERO).toString())
    }
}
