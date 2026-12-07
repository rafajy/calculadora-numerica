package es.rafael.calcnumerica.web.java

import org.junit.Test
import java.math.BigDecimal
import java.math.BigInteger
import java.math.MathContext
import java.math.RoundingMode
import kotlin.random.Random
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * [DecimalJava] (el `java.math.BigDecimal` de la web) frente al de Java: valor Y escala (Java distingue 2,0 de 2,00), texto (`toString` con
 * su notación científica, `toPlainString`), redondeo en los ocho modos, división con contexto (la escala «preferida» y los ceros que quita),
 * división exacta, conversión a Double y excepciones, con decenas de miles de casos al azar.
 */
class DecimalJavaTest {
    private val modos = RoundingMode.entries

    private fun aleatorio(r: Random): BigDecimal {
        val cifras = r.nextInt(1, if (r.nextInt(4) == 0) 80 else 18)
        var u = BigInteger((1..cifras).map { r.nextInt(10) }.joinToString(""))
        if (r.nextInt(5) == 0) u = u.multiply(BigInteger.TEN.pow(r.nextInt(0, 6)))
        if (r.nextBoolean()) u = u.negate()
        if (r.nextInt(12) == 0) u = BigInteger.ZERO
        return BigDecimal(u, r.nextInt(-12, 40))
    }

    private fun d(x: BigDecimal) = DecimalJava(EnteroJava(x.unscaledValue().toString()), x.scale())

    private fun modo(m: RoundingMode) = RedondeoJava.valueOf(m.name)

    private fun ctx(mc: MathContext) = ContextoJava(mc.precision, modo(mc.roundingMode))

    /** Igual en todo: valor, escala y texto. */
    private fun igual(esperado: BigDecimal, obtenido: DecimalJava, que: String) {
        assertEquals(esperado.toString(), obtenido.toString(), que)
        assertEquals(esperado.scale(), obtenido.scale(), "escala de $que")
    }

    /** El resultado de Java y el propio, o la excepción de los dos (la misma clase). */
    private inline fun mismo(que: String, java: () -> BigDecimal, propio: () -> DecimalJava) {
        val j = runCatching(java)
        val p = runCatching(propio)
        if (j.isFailure) {
            assertTrue(p.isFailure, "$que: Java falla (${j.exceptionOrNull()}) y el propio da ${p.getOrNull()}")
            assertEquals(j.exceptionOrNull()!!::class, p.exceptionOrNull()!!::class, que)
        } else {
            assertTrue(p.isSuccess, "$que: Java da ${j.getOrNull()} y el propio falla: ${p.exceptionOrNull()}")
            igual(j.getOrThrow(), p.getOrThrow(), que)
        }
    }

    @Test
    fun `suma, resta, producto, signo, comparación, texto y Double como en Java`() {
        val r = Random(3)
        repeat(8_000) {
            val a = aleatorio(r)
            val b = aleatorio(r)
            val da = d(a)
            val db = d(b)
            igual(a, da, "construir $a")
            igual(a.add(b), da.add(db), "$a + $b")
            igual(a.subtract(b), da.subtract(db), "$a - $b")
            igual(a.multiply(b), da.multiply(db), "$a * $b")
            igual(a.negate(), da.negate(), "-$a")
            igual(a.abs(), da.abs(), "|$a|")
            igual(a.stripTrailingZeros(), da.stripTrailingZeros(), "sin ceros $a")
            igual(a.ulp(), da.ulp(), "ulp $a")
            igual(a.min(b), da.min(db), "min")
            igual(a.max(b), da.max(db), "max")
            assertEquals(a.signum(), da.signum(), "signo")
            assertEquals(a.precision(), da.precision(), "precisión $a")
            assertEquals(a.compareTo(b), da.compareTo(db), "$a <=> $b")
            assertEquals(a == b, da == db, "$a == $b")
            assertEquals(a.toPlainString(), da.toPlainString(), "plano $a")
            assertEquals(a.toDouble().toBits(), da.toDouble().toBits(), "Double de $a")
            assertEquals(a.toBigInteger().toString(), da.toBigInteger().toString(), "entero de $a")
            assertEquals(a.toLong(), da.toLong(), "Long de $a")
            val n = r.nextInt(-5, 30)
            igual(a.movePointLeft(n), da.movePointLeft(n), "$a ←$n")
            val k = r.nextInt(0, 6)
            igual(a.pow(k), da.pow(k), "$a^$k")
            mismo("entero exacto de $a", { BigDecimal(a.toBigIntegerExact()) }, { DecimalJava(da.toBigIntegerExact()) })
        }
    }

    @Test
    fun `redondear y cambiar de escala en los ocho modos`() {
        val r = Random(4)
        repeat(6_000) {
            val a = aleatorio(r)
            val m = modos[r.nextInt(modos.size)]
            val s = r.nextInt(-5, 45)
            mismo("$a a escala $s $m", { a.setScale(s, m) }, { d(a).setScale(s, modo(m)) })
            val mc = MathContext(r.nextInt(1, 40), m)
            mismo("$a con $mc", { a.round(mc) }, { d(a).round(ctx(mc)) })
            val b = aleatorio(r)
            mismo("$a + $b con $mc", { a.add(b, mc) }, { d(a).add(d(b), ctx(mc)) })
            mismo("$a - $b con $mc", { a.subtract(b, mc) }, { d(a).subtract(d(b), ctx(mc)) })
            mismo("$a * $b con $mc", { a.multiply(b, mc) }, { d(a).multiply(d(b), ctx(mc)) })
            val k = r.nextInt(-12, 13)
            mismo("$a ^ $k con $mc", { a.pow(k, mc) }, { d(a).pow(k, ctx(mc)) })
        }
    }

    @Test
    fun `dividir con contexto, con escala, exacto y entero como en Java`() {
        val r = Random(5)
        repeat(6_000) {
            val a = aleatorio(r)
            val b = aleatorio(r)
            val m = modos[r.nextInt(modos.size)]
            val mc = listOf(MathContext.DECIMAL64, MathContext.DECIMAL128, MathContext(r.nextInt(1, 70), m)).random(r)
            mismo("$a / $b con $mc", { a.divide(b, mc) }, { d(a).divide(d(b), ctx(mc)) })
            val s = r.nextInt(-3, 30)
            mismo("$a / $b a escala $s $m", { a.divide(b, s, m) }, { d(a).divide(d(b), s, modo(m)) })
            mismo("$a / $b exacto", { a.divide(b) }, { d(a).divide(d(b)) })
            mismo("$a ÷ $b entero", { a.divideToIntegralValue(b) }, { d(a).divideToIntegralValue(d(b)) })
        }
    }

    @Test
    fun `leer textos y Double como Java`() {
        for (t in listOf("0", "-0", "0.00", "1.50", "-1.5E+3", "1e-7", "123.456e2", ".5", "5.", "+7", "1E400", "-0.000", "9.99E-11")) {
            igual(BigDecimal(t), DecimalJava(t), "«$t»")
        }
        for (t in listOf("", "-", "1e", "1.2.3", "abc", "1 ", "e5", "--1")) {
            mismo("«$t»", { BigDecimal(t) }, { DecimalJava(t) })
        }
        val r = Random(6)
        repeat(5_000) {
            val x = when (r.nextInt(3)) {
                0 -> Double.fromBits(r.nextLong()).takeIf { it.isFinite() } ?: 0.5
                1 -> r.nextDouble(-1e6, 1e6)
                else -> r.nextLong(-100000, 100000) / 1000.0
            }
            igual(BigDecimal(x), DecimalJava(x), "exacto de $x")
            igual(BigDecimal.valueOf(x), DecimalJava.valueOf(x), "valueOf $x")
        }
        for (v in listOf(0L, -1L, 42L, Long.MAX_VALUE, Long.MIN_VALUE)) igual(BigDecimal.valueOf(v), DecimalJava.valueOf(v), "valueOf $v")
        igual(BigDecimal(7), DecimalJava(7), "Int")
        igual(BigDecimal(-7L), DecimalJava(-7L), "Long")
    }
}
