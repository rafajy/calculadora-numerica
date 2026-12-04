package es.rafael.calcnumerica.nativa

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Propuestas de interfaz del agente A («Atlas», `respuestas/A/entrega/cambios_A.md`), lo que se comprueba sin dispositivo. Cada prueba lleva el
 * identificador de su ficha; lo que se ve en pantalla lo prueba `PropuestasAUiTest`.
 */
class PropuestasATest {
    private val xml = File("src/main/res/values/strings.xml").readText()

    private fun texto(nombre: String): String =
        Regex("""<string name="$nombre">(.*?)</string>""", RegexOption.DOT_MATCHES_ALL).find(xml)?.groupValues?.get(1) ?: error("falta $nombre")

    /** A-033: la ayuda de la Calculadora dice lo que hay en pantalla: el botón es «Calcular» (sin «=») y el historial hay que activarlo. */
    @Test
    fun `A-033 la ayuda de la calculadora describe los botones reales`() {
        val paso2 = texto("qh_calc_2")
        assertFalse(paso2, "«= Calcular»" in paso2)
        assertTrue(paso2, "«Calcular»" in paso2)
        val paso3 = texto("qh_calc_3")
        assertTrue(paso3, "Activa «Historial»" in paso3)
    }
}
