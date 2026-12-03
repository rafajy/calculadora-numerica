package es.rafael.calcnumerica.nativa.dominio

import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Test

/**
 * Fase 30A (usabilidad, decisión 10): los términos técnicos de un texto se marcan para que, al tocarlos, se lea su explicación. [Glosario.buscar]
 * los encuentra como palabras enteras, sin importar mayúsculas, prefiriendo el más largo («orden de convergencia» antes que «convergencia») y sin
 * marcar dos veces el mismo término en un texto.
 */
class GlosarioTest {
    private fun terminos(t: String) = Glosario.buscar(t).map { t.substring(it.inicio, it.fin) to it.termino }

    @Test
    fun `encuentra los terminos como palabras enteras`() {
        val t = "f se anula en x = 1,28: el residuo |f(x)| es 0. Cifras correctas según el error estimado: unas 10."
        assertEquals(
            listOf("residuo" to Glosario.Termino.RESIDUO, "Cifras correctas" to Glosario.Termino.CIFRAS, "error estimado" to Glosario.Termino.ERROR_ESTIMADO),
            terminos(t),
        )
        assertTrue(terminos("residuos").isNotEmpty(), "el plural también")
        assertTrue(terminos("prerresiduo").isEmpty(), "dentro de otra palabra, no")
    }

    @Test
    fun `prefiere el termino mas largo y no repite`() {
        assertEquals(listOf("orden de convergencia" to Glosario.Termino.ORDEN), terminos("orden de convergencia"))
        assertEquals(1, terminos("la iteración 3 y la iteración 4").size)
    }

    @Test
    fun `cada termino tiene su explicacion en strings xml`() {
        val xml = File("src/main/res/values/strings.xml").readText()
        for (t in Glosario.Termino.entries) {
            assertTrue("name=\"${t.clave}_titulo\"" in xml, "${t.clave}_titulo")
            assertTrue("name=\"${t.clave}_def\"" in xml, "${t.clave}_def")
        }
    }
}
