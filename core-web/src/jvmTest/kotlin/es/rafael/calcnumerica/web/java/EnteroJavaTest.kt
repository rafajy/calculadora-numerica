package es.rafael.calcnumerica.web.java

import org.junit.Test
import java.math.BigInteger
import kotlin.random.Random
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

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
    fun `primos como en Java`() {
        // los compuestos que engañan a las pruebas sencillas: Carmichael, pseudoprimos fuertes en base 2, de Lucas, cuadrados de primos
        val trampas = listOf(561L, 1105L, 1729L, 2047L, 3277L, 4033L, 4681L, 8321L, 5459L, 5777L, 10877L, 16109L, 18971L, 3215031751L,
            2152302898747L, 3474749660383L, 341550071728321L, 3825123056546413051L, 9L, 25L, 49L, 1L, 2L, 3L, 0L, -7L, -9L, 999983L * 999983L)
        val azar = kotlin.random.Random(11)
        for (v in trampas + (0L..5000L) + List(3000) { azar.nextLong(1, Long.MAX_VALUE) }) {
            assertEquals(BigInteger.valueOf(v).isProbablePrime(100), EnteroJava.valueOf(v).isProbablePrime(100), "¿$v primo?")
        }
        val r = Random(9)
        repeat(300) {
            val a = BigInteger((1..r.nextInt(1, 60)).map { r.nextInt(10) }.joinToString("").trimStart('0').ifEmpty { "0" })
            assertEquals(a.isProbablePrime(100), e(a).isProbablePrime(100), "¿$a primo?")
            igual(a.nextProbablePrime(), e(a).nextProbablePrime(), "siguiente primo de $a")
        }
        for (bits in listOf(0, 1, 7, 8, 9, 31, 64, 100, 257)) {
            val j = java.util.Random(bits.toLong())
            val pr = RandomJava(bits.toLong())
            repeat(5) { igual(BigInteger(bits, j), EnteroJava(bits, pr), "al azar de $bits bits") }
        }
        val p = EnteroJava.probablePrime(64, RandomJava(3))
        assertEquals(64, p.bitLength())
        assertTrue(BigInteger(p.toString()).isProbablePrime(100))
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
