package es.rafael.calcnumerica.core.formato

import org.junit.Test
import java.util.Locale
import kotlin.test.assertEquals

/**
 * Las tres formas de formatear que usa la app (en lugar de `String.format`, que no existe en la web): en la JVM (Android y ordenador) son
 * EXACTAMENTE `String.format` con el mismo idioma, así que cambiarlas no cambia ningún resultado.
 */
class FormatoTest {
    private val casos = listOf("%.3g" to arrayOf<Any?>(1234.5678), "%.2f" to arrayOf<Any?>(-0.005), "%.1e" to arrayOf<Any?>(6.02e23), "%s = %d" to arrayOf<Any?>("n", 7), "%1\$s %%" to arrayOf<Any?>(50))

    @Test
    fun `formatear es String-format con el idioma del sistema`() {
        for ((p, a) in casos) assertEquals(String.format(p, *a), p.formatear(*a))
    }

    @Test
    fun `formatearRaiz es String-format sin idioma (punto decimal)`() {
        for ((p, a) in casos) assertEquals(String.format(Locale.ROOT, p, *a), p.formatearRaiz(*a))
        assertEquals("1.23e+03", "%.3g".formatearRaiz(1234.5678))
    }

    @Test
    fun `formatearEs es String-format en español (coma decimal)`() {
        for ((p, a) in casos) assertEquals(String.format(Locale.forLanguageTag("es-ES"), p, *a), p.formatearEs(*a))
        assertEquals("1,23e+03", "%.3g".formatearEs(1234.5678))
    }
}
