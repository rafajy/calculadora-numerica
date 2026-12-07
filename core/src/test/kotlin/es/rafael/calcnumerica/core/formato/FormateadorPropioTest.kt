package es.rafael.calcnumerica.core.formato

import es.rafael.calcnumerica.core.plataforma.toDouble
import org.junit.Test
import java.util.Locale
import kotlin.random.Random
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/**
 * El formateador propio (el de la versión web, donde no hay `String.format`) frente al de Java (`java.util.Formatter`), que es la referencia:
 * deben dar EXACTAMENTE el mismo texto. Se comparan todos los formatos que usa la app (`%.3g`, `%.2e`, `%.6f`, `%s`, `%06d`, `%1$s`…) y
 * algunos más, en el idioma raíz (punto decimal) y en español (coma), con cientos de miles de valores: aleatorios en toda la escala de los
 * `Double` (de los subnormales a 1e308), decimales cortos (2,675; 1,005: donde redondear «hacia arriba» los dígitos decimales o el valor
 * binario exacto da distinto), fronteras de redondeo (9,9995; 0,000099995) y los especiales (0, −0, NaN, ±∞).
 */
class FormateadorPropioTest {
    private val es = Locale.forLanguageTag("es-ES")

    private fun java(idioma: IdiomaFormato, patron: String, vararg args: Any?): String =
        String.format(if (idioma == IdiomaFormato.ESPANOL) es else Locale.ROOT, patron, *args)

    private fun comparar(patron: String, valores: Sequence<Any?>, maxFallos: Int = 20) {
        val fallos = mutableListOf<String>()
        var n = 0
        for (v in valores) for (idioma in IdiomaFormato.entries) {
            n++
            val esperado = java(idioma, patron, v)
            val obtenido = runCatching { FormateadorPropio.formatear(idioma, patron, v) }.getOrElse { "¡${it::class.simpleName}: ${it.message}!" }
            if (esperado != obtenido && fallos.size < maxFallos) fallos += "$patron $idioma ${if (v is Double) "${v.toBits().toString(16)} ($v)" else v}: Java «$esperado», propio «$obtenido»"
        }
        assertTrue(fallos.isEmpty(), "${fallos.size}+ diferencias en $n comparaciones:\n" + fallos.joinToString("\n"))
    }

    /** Valores repartidos por toda la escala de los Double, con la semilla fija (la prueba es siempre la misma). */
    private fun aleatorios(n: Int, semilla: Int): Sequence<Double> {
        val r = Random(semilla)
        return generateSequence {
            when (r.nextInt(4)) {
                // mantisa y exponente decimales de -330 a 310
                0 -> (r.nextDouble() * 10.0) * Math.pow(10.0, r.nextInt(-330, 310).toDouble()) * (if (r.nextBoolean()) 1 else -1)
                // bits al azar (cualquier Double finito)
                1 -> Double.fromBits(r.nextLong()).takeIf { it.isFinite() } ?: 1.5
                // decimales cortos: k / 10^m (los «2,675» que se redondean distinto según se mire)
                2 -> r.nextLong(-1_000_000, 1_000_000) / Math.pow(10.0, r.nextInt(0, 9).toDouble())
                // la escala de la app (1e-8 a 1e8)
                else -> r.nextDouble(-1.0, 1.0) * Math.pow(10.0, r.nextInt(-9, 9).toDouble())
            }
        }.take(n)
    }

    /** Fronteras de redondeo para cada número de cifras: …9995, …5, y sus vecinos en binario. */
    private val fronteras: Sequence<Double> = sequence {
        for (e in -12..17) for (m in listOf(9.9995, 9.995, 9.95, 9.5, 1.5, 2.5, 2.675, 1.005, 0.5, 9.99999999999999, 1.0, 4.35, 0.125)) {
            val x = m * Math.pow(10.0, e.toDouble())
            yield(x)
            yield(Math.nextUp(x))
            yield(Math.nextDown(x))
            yield(-x)
        }
        yieldAll(listOf(0.0, -0.0, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY, Double.MIN_VALUE, -Double.MIN_VALUE, Double.MAX_VALUE, java.lang.Double.MIN_NORMAL, 1e-4, 9.9999e-5, 1e15, 1e16, 1e17, 1e21, 1e22, 1e23, 2e23, 8.41e21, 5e-324))
    }

    // los formatos que usa la app (código y strings.xml), y algunos más para cubrir las reglas
    private val decimales = listOf(
        "%.3g", "%.2e", "%.6g", "%.1e", "%.4g", "%.2f", "%.1f", "%.3e", "%.15g", "%.10g", "%.2g", "%.10f", "%.8g", "%.12g", "%.0f", "%.5f",
        "%g", "%e", "%f", "%.0e", "%.1g", "%.0g", "%.17g", "%.16e", "%.20f", "%10.3f", "%-12.2e|", "%+.3g", "%08.2f", "% .2f", "%12.4g|", "%-9.1f|", "%010.3e",
    )

    @Test
    fun `los formatos de decimales coinciden con Java en toda la escala`() {
        for (p in decimales) comparar(p, aleatorios(12_000, p.hashCode()))
    }

    @Test
    fun `los formatos más usados coinciden con Java en cien mil valores`() {
        for (p in listOf("%.3g", "%.6g", "%.2e", "%.15g", "%.2f")) comparar(p, aleatorios(100_000, 7 * p.hashCode()))
    }

    @Test
    fun `las fronteras de redondeo y los especiales coinciden con Java`() {
        for (p in decimales) comparar(p, fronteras)
    }

    @Test
    fun `los Float también`() {
        for (p in listOf("%.3g", "%.2f", "%e")) comparar(p, aleatorios(5_000, 3).map { it.toFloat() })
    }

    @Test
    fun `los enteros coinciden con Java`() {
        val enteros = sequenceOf<Any?>(0, 1, -1, 42, -42, 7, 123456, -123456, Int.MAX_VALUE, Int.MIN_VALUE, 0L, Long.MAX_VALUE, Long.MIN_VALUE, -5L, 99_999_999_999L, 3.toShort(), (-8).toByte()) +
            Random(11).let { r -> List(3_000) { r.nextLong() shr r.nextInt(0, 63) }.asSequence() }
        for (p in listOf("%d", "%06d", "%013d", "%5d", "%-5d|", "%+d", "% d", "%,d", "%,12d", "%(d")) comparar(p, enteros)
    }

    @Test
    fun `los textos, los posicionales y el tanto por ciento coinciden con Java`() {
        val casos = listOf(
            "%s" to arrayOf<Any?>("hola"),
            "%s" to arrayOf<Any?>(null),
            "%s" to arrayOf<Any?>(true),
            "%s y %s" to arrayOf<Any?>("a", 3),
            "%1\$s · %2\$d · %1\$s" to arrayOf<Any?>("x", 5),
            "%2\$s antes que %1\$s" to arrayOf<Any?>("uno", "dos"),
            "Página %1\$d de %2\$d" to arrayOf<Any?>(3, 10),
            "al %1\$d %%" to arrayOf<Any?>(90),
            "100 %%" to arrayOf<Any?>(),
            "%10s|%-6s|" to arrayOf<Any?>("ab", "cd"),
            "%.3s" to arrayOf<Any?>("abcdef"),
            "%1\$.3f ± %2\$.1e" to arrayOf<Any?>(1.23456, 0.00042),
            "%n" to arrayOf<Any?>(),
            "%s" to arrayOf<Any?>(1.0e-5),
            "%s" to arrayOf<Any?>(123456789.0),
            "%s" to arrayOf<Any?>(0.1f),
        )
        for ((p, a) in casos) for (idioma in IdiomaFormato.entries) {
            // %n es el salto de línea del sistema en Java: en la web, «\n»
            val esperado = java(idioma, p, *a).replace(System.lineSeparator(), "\n")
            assertEquals(esperado, FormateadorPropio.formatear(idioma, p, *a), "$p $idioma ${a.toList()}")
        }
    }

    @Test
    fun `un formato mal escrito falla como en Java`() {
        // la app nunca debería llegar aquí, pero si llega, que se note igual que en Android
        for ((p, a) in listOf("%d" to arrayOf<Any?>(1.5), "%f" to arrayOf<Any?>("x"), "%q" to arrayOf<Any?>(1), "%2\$s" to arrayOf<Any?>("solo uno"), "%s %s" to arrayOf<Any?>("uno"), "50 % y" to arrayOf<Any?>(1))) {
            assertFailsWith<Exception>("Java: $p") { java(IdiomaFormato.RAIZ, p, *a) }
            assertFailsWith<IllegalArgumentException>("propio: $p") { FormateadorPropio.formatear(IdiomaFormato.RAIZ, p, *a) }
        }
    }
}
