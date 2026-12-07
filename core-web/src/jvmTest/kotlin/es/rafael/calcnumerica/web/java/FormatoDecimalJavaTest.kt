package es.rafael.calcnumerica.web.java

import org.junit.Test
import java.math.BigDecimal
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.NumberFormat
import java.util.Locale
import kotlin.random.Random
import kotlin.test.assertEquals

/**
 * [FormatoDecimalJava] (el `DecimalFormat` de la web) frente al de Java, con los patrones que usa la app (Finanzas, Química) y los
 * símbolos del español con el signo menos tipográfico «−»: Double (toda la escala, empates de redondeo, −0) y BigDecimal.
 */
class FormatoDecimalJavaTest {
    private val es = Locale.forLanguageTag("es-ES")
    private val patrones = listOf("#,##0.00", "#,##0.00####", "0.######E0", "0.######", "0.####E0", "#,##0.####", "#,##0", "0.00")

    private fun simbolosJava() = DecimalFormatSymbols(es).apply { minusSign = '−' }
    private fun simbolos() = SimbolosDecimalesJava(IdiomaJava.ESPANOL).apply { minusSign = '−' }

    private fun dobles(n: Int): List<Double> {
        val r = Random(21)
        return listOf(0.0, -0.0, 1.0, -1.0, 0.005, 0.015, 0.125, 2.675, 1234.5, 1234567.891, 1e-5, -1e-7, 1e15, 123456789012345.67, 0.5, 1.5, 2.5, 9.9999995, 0.000099999995) +
            List(n) {
                when (r.nextInt(3)) {
                    0 -> r.nextDouble(-1e7, 1e7)
                    1 -> r.nextLong(-10_000_000, 10_000_000) / 1000.0
                    else -> r.nextDouble() * Math.pow(10.0, r.nextInt(-12, 16).toDouble()) * (if (r.nextBoolean()) 1 else -1)
                }
            }
    }

    @Test
    fun `los patrones de la app con Double dan lo mismo que DecimalFormat`() {
        for (p in patrones) {
            val j = DecimalFormat(p, simbolosJava())
            val w = FormatoDecimalJava(p, simbolos())
            for (x in dobles(20_000)) assertEquals(j.format(x), w.format(x), "$p de ${x.toRawBits().toString(16)} ($x)")
        }
    }

    @Test
    fun `y con BigDecimal`() {
        val r = Random(22)
        for (p in patrones) {
            val j = DecimalFormat(p, simbolosJava())
            val w = FormatoDecimalJava(p, simbolos())
            repeat(5_000) {
                val b = BigDecimal(java.math.BigInteger.valueOf(r.nextLong(-1_000_000_000_000, 1_000_000_000_000)), r.nextInt(-3, 12))
                assertEquals(j.format(b), w.format(DecimalJava(EnteroJava(b.unscaledValue().toString()), b.scale())), "$p de $b")
            }
        }
    }

    @Test
    fun `agrupar enteros como NumberFormat`() {
        val j = NumberFormat.getIntegerInstance(es)
        val w = FormatoDecimalJava.entero(IdiomaJava.ESPANOL)
        for (v in listOf(0L, 7L, -7L, 999L, 1000L, 1234L, -1234L, 12345L, 1234567L, Long.MAX_VALUE, Long.MIN_VALUE) + List(2000) { Random(it).nextLong() }) {
            assertEquals(j.format(v), w.format(v), "$v")
        }
    }
}
