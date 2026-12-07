package es.rafael.calcnumerica.web.java

import org.junit.Test
import java.util.PriorityQueue
import kotlin.random.Random
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/**
 * Las piezas de `java.lang` y `java.util` que el motor usa y la web no tiene, frente a las de Java: [MathJava] (redondeos, escalado
 * binario, exponente, grados, aritmética con desbordamiento comprobado), [CharacterJava], [ArraysJava] (igualdad, hash y orden de Java:
 * NaN = NaN, −0 ≠ 0), [ColaPrioridadJava] (el mismo montículo: el mismo orden interno al recorrerla) y [TextoDoubleJava] (el `Double.toString`
 * de Java a partir de los dígitos más cortos que da JavaScript).
 */
class LangJavaTest {
    private fun dobles(n: Int, semilla: Int): List<Double> {
        val r = Random(semilla)
        val especiales = listOf(0.0, -0.0, 0.5, -0.5, 1.5, 2.5, -2.5, 0.49999999999999994, -0.49999999999999994, 4503599627370495.5, 4503599627370496.0,
            9.223372036854776E18, -9.223372036854776E18, 1e300, -1e300, Double.MIN_VALUE, -Double.MIN_VALUE, java.lang.Double.MIN_NORMAL, Double.MAX_VALUE,
            Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY, 180.0, 90.0, Math.PI, 1e-310)
        return especiales + List(n) {
            when (r.nextInt(3)) {
                0 -> Double.fromBits(r.nextLong())
                1 -> r.nextDouble(-1e6, 1e6)
                else -> r.nextLong(-100000, 100000) / 4.0
            }
        }
    }

    private fun bits(x: Double) = x.toRawBits()

    @Test
    fun `MathJava da lo mismo que Math`() {
        for (x in dobles(50_000, 1)) {
            assertEquals(Math.round(x), MathJava.round(x), "round $x")
            assertEquals(Math.round(x.toFloat()), MathJava.round(x.toFloat()), "round f $x")
            assertEquals(bits(Math.rint(x)), bits(MathJava.rint(x)), "rint $x")
            assertEquals(Math.getExponent(x), MathJava.getExponent(x), "exp $x")
            assertEquals(bits(Math.toRadians(x)), bits(MathJava.toRadians(x)), "rad $x")
            assertEquals(bits(Math.toDegrees(x)), bits(MathJava.toDegrees(x)), "grad $x")
            assertEquals(bits(Math.signum(x)), bits(MathJava.signum(x)), "signum $x")
            assertEquals(bits(Math.ulp(x)), bits(MathJava.ulp(x)), "ulp $x")
            assertEquals(bits(Math.nextUp(x)), bits(MathJava.nextUp(x)), "nextUp $x")
            assertEquals(bits(Math.nextDown(x)), bits(MathJava.nextDown(x)), "nextDown $x")
            assertEquals(bits(Math.copySign(1.5, x)), bits(MathJava.copySign(1.5, x)), "copySign $x")
            for (k in listOf(-2100, -1100, -1075, -600, -53, -1, 0, 1, 52, 600, 1100, 2100)) assertEquals(bits(Math.scalb(x, k)), bits(MathJava.scalb(x, k)), "scalb $x $k")
        }
    }

    @Test
    fun `la aritmética exacta desborda como en Java`() {
        val r = Random(2)
        val largos = listOf(0L, 1L, -1L, Long.MAX_VALUE, Long.MIN_VALUE, 3037000499L, 3037000500L, -3037000500L) + List(20_000) { r.nextLong() shr r.nextInt(0, 63) }
        for (a in largos) for (b in largos.shuffled(r).take(3)) {
            for ((n, j, p) in listOf(
                Triple("mul", { Math.multiplyExact(a, b) }, { MathJava.multiplyExact(a, b) }),
                Triple("add", { Math.addExact(a, b) }, { MathJava.addExact(a, b) }),
                Triple("sub", { Math.subtractExact(a, b) }, { MathJava.subtractExact(a, b) }),
            )) {
                val rj = runCatching(j)
                val rp = runCatching(p)
                assertEquals(rj.getOrNull(), rp.getOrNull(), "$n $a $b")
                if (rj.isFailure) assertFailsWith<ArithmeticException>("$n $a $b") { p() }
            }
            val ai = a.toInt()
            val bi = b.toInt()
            assertEquals(runCatching { Math.multiplyExact(ai, bi) }.getOrNull(), runCatching { MathJava.multiplyExact(ai, bi) }.getOrNull(), "mul int")
            assertEquals(runCatching { Math.addExact(ai, bi) }.getOrNull(), runCatching { MathJava.addExact(ai, bi) }.getOrNull(), "add int")
            if (b != 0L) {
                assertEquals(Math.floorMod(a, b), MathJava.floorMod(a, b), "floorMod")
                assertEquals(Math.floorDiv(a, b), MathJava.floorDiv(a, b), "floorDiv")
            }
        }
    }

    @Test
    fun `Character como en Java`() {
        for (c in (0..0x3000).map { it.toChar() } + listOf('﻿', '０', 'Ａ', ' ', ' ', ' ')) {
            assertEquals(Character.isWhitespace(c), CharacterJava.isWhitespace(c), "isWhitespace ${c.code}")
            for (radix in listOf(2, 10, 16, 36)) assertEquals(Character.digit(c, radix), CharacterJava.digit(c, radix), "digit ${c.code} $radix")
        }
        for (d in -1..40) for (radix in listOf(1, 2, 10, 16, 36, 37)) assertEquals(Character.forDigit(d, radix), CharacterJava.forDigit(d, radix), "forDigit $d $radix")
    }

    @Test
    fun `Arrays como en Java`() {
        val r = Random(3)
        repeat(3_000) {
            val a = DoubleArray(r.nextInt(0, 12)) { listOf(0.0, -0.0, Double.NaN, 1.0, r.nextDouble()).random(r) }
            val b = if (r.nextBoolean()) a.copyOf() else DoubleArray(a.size) { listOf(0.0, -0.0, Double.NaN, 1.0).random(r) }
            assertEquals(java.util.Arrays.equals(a, b), ArraysJava.equals(a, b), "equals ${a.toList()} ${b.toList()}")
            assertEquals(java.util.Arrays.hashCode(a), ArraysJava.hashCode(a), "hash ${a.toList()}")
            val ia = IntArray(r.nextInt(0, 9)) { r.nextInt(-5, 5) }
            assertEquals(java.util.Arrays.hashCode(ia), ArraysJava.hashCode(ia), "hash int")
            val la = LongArray(r.nextInt(0, 9)) { r.nextLong() }
            assertEquals(java.util.Arrays.hashCode(la), ArraysJava.hashCode(la), "hash long")
            val s1 = a.copyOf().also { java.util.Arrays.sort(it) }
            val s2 = a.copyOf().also { ArraysJava.sort(it) }
            assertEquals(s1.map { it.toRawBits() }, s2.map { it.toRawBits() }, "sort ${a.toList()}")
            if (a.size >= 2) {
                val desde = r.nextInt(0, a.size)
                val hasta = r.nextInt(desde, a.size + 1)
                val t1 = a.copyOf().also { java.util.Arrays.sort(it, desde, hasta) }
                val t2 = a.copyOf().also { ArraysJava.sort(it, desde, hasta) }
                assertEquals(t1.map { it.toRawBits() }, t2.map { it.toRawBits() }, "sort tramo")
            }
            val clave = listOf(0.0, -0.0, 1.0, Double.NaN, 0.5).random(r)
            if (s1.isNotEmpty()) assertEquals(java.util.Arrays.binarySearch(s1, clave), ArraysJava.binarySearch(s1, clave), "busca $clave en ${s1.toList()}")
        }
    }

    @Test
    fun `la cola de prioridad tiene el mismo montículo que la de Java`() {
        val r = Random(4)
        repeat(500) {
            val cmp = compareBy<Pair<Int, Int>> { it.first }
            val j = PriorityQueue(cmp)
            val p = ColaPrioridadJava(cmp)
            repeat(r.nextInt(1, 200)) { k ->
                if (r.nextInt(3) == 0 && j.isNotEmpty()) {
                    assertEquals(j.poll(), p.poll(), "poll")
                } else {
                    val e = r.nextInt(0, 20) to k
                    j.add(e)
                    p.add(e)
                }
                assertEquals(j.peek(), p.peek(), "peek")
                assertEquals(j.size, p.size, "size")
                assertEquals(j.toList(), p.toList(), "orden interno")
            }
        }
    }

    @Test
    fun `Random da la misma secuencia que el de Java`() {
        for (semilla in listOf(0L, 1L, 42L, -7L, Long.MAX_VALUE, 123456789L)) {
            val j = java.util.Random(semilla)
            val p = RandomJava(semilla)
            repeat(2_000) { k ->
                when (k % 7) {
                    0 -> assertEquals(j.nextInt(), p.nextInt())
                    1 -> assertEquals(j.nextInt(1 + k % 50), p.nextInt(1 + k % 50))
                    2 -> assertEquals(j.nextInt(1 shl (k % 30)), p.nextInt(1 shl (k % 30)))
                    3 -> assertEquals(j.nextLong(), p.nextLong())
                    4 -> assertEquals(j.nextDouble().toRawBits(), p.nextDouble().toRawBits())
                    5 -> assertEquals(j.nextBoolean(), p.nextBoolean())
                    else -> assertEquals(j.nextGaussian(), p.nextGaussian(), 1e-15)
                }
            }
        }
    }

    @Test
    fun `leer un Double como Java`() {
        val r = Random(7)
        val textos = mutableListOf("0", "-0", "1", "1.5", ".5", "5.", "1e5", "1E-5", "+3", "  2.5  ", "1d", "2.5f", "NaN", "-Infinity", "Infinity",
            "1e400", "-1e-400", "4.9e-324", "2.4703282292062327e-324", "2.4703282292062328e-324", "1.7976931348623157e308", "1.7976931348623158e308",
            "9007199254740993", "0.1", "0.30000000000000004", "123456789012345678901234567890", "1e", "e5", "1.2.3", "", " ", "abc", "--1", "1e+",
            "0.000000000000000000000000000000000000001", "5.495214066163182e-21", "2.2250738585072011e-308", "2.2250738585072012e-308")
        repeat(100_000) {
            textos += when (r.nextInt(4)) {
                0 -> Double.fromBits(r.nextLong()).let { if (it.isFinite()) it.toString() else "1" }
                1 -> (1..r.nextInt(1, 25)).map { r.nextInt(10) }.joinToString("") + "e" + r.nextInt(-340, 320)
                2 -> (1..r.nextInt(1, 18)).map { r.nextInt(10) }.joinToString("") + "." + (1..r.nextInt(1, 18)).map { r.nextInt(10) }.joinToString("")
                else -> String.format(java.util.Locale.ROOT, "%.${r.nextInt(1, 20)}e", r.nextDouble(-1e10, 1e10))
            }
        }
        for (t in textos) {
            val j = runCatching { java.lang.Double.parseDouble(t) }.getOrNull()
            assertEquals(j?.toRawBits(), LecturaDouble.leerONulo(t)?.toRawBits(), "«$t»")
        }
    }

    @Test
    fun `Double toString de Java a partir del texto de JavaScript`() {
        val r = Random(5)
        val xs = dobles(200_000, 6) + listOf(1e7, 9999999.0, 1e-3, 9.99e-4, 1e21, 1e22, 2e23, 8.41e21, 5e-324, 1e-323, 2.5e-323, 1.5e-323, 123456789012345680.0, 100.0, 1.0)
        for (x in xs) {
            assertEquals(x.toString(), TextoDoubleJava.desdeJs(x, comoJs(x)), "texto de ${x.toRawBits().toString(16)}")
        }
    }

    /** Lo que escribiría JavaScript (`String(x)`): los dígitos más cortos, sin «.0», con «e+21» y en decimal hasta 1e21. */
    private fun comoJs(x: Double): String {
        if (x.isNaN()) return "NaN"
        if (x.isInfinite()) return if (x > 0) "Infinity" else "-Infinity"
        if (x == 0.0) return "0"
        val bd = java.math.BigDecimal(jsCortos(x))
        val a = kotlin.math.abs(x)
        return if (a >= 1e21 || a < 1e-6) {
            val s = bd.stripTrailingZeros()
            val digitos = s.unscaledValue().abs().toString()
            val e = digitos.length - 1 - s.scale()
            (if (x < 0) "-" else "") + digitos[0] + (if (digitos.length > 1) "." + digitos.substring(1) else "") + "e" + (if (e >= 0) "+" else "") + e
        } else {
            bd.stripTrailingZeros().toPlainString()
        }
    }

    /** Los dígitos más cortos que identifican x (los de JavaScript; para los de 2 o más cifras, los mismos que Java). */
    private fun jsCortos(x: Double): String {
        // el decimal de p cifras más cercano (empate al par, como JavaScript y Java), con la menor p que se lea como x
        for (p in 1..17) {
            val t = java.math.BigDecimal(x).round(java.math.MathContext(p, java.math.RoundingMode.HALF_EVEN)).toString()
            if (t.toDouble() == x) return t
        }
        error("sin texto corto para $x")
    }
}
