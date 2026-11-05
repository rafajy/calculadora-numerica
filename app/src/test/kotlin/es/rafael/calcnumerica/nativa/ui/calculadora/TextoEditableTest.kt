package es.rafael.calcnumerica.nativa.ui.calculadora

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class TextoEditableTest {
    @Test
    fun `insertar en el cursor mueve el cursor al final de lo insertado`() {
        val t = TextoEditable("2+3", 1).insertar("sin(")
        assertEquals("2sin(+3", t.texto)
        assertEquals(5, t.cursor)
    }

    @Test
    fun `borrar quita el caracter anterior y no hace nada al principio`() {
        assertEquals(TextoEditable("23", 1), TextoEditable("2+3", 2).borrarAtras())
        assertEquals(TextoEditable("2+3", 0), TextoEditable("2+3", 0).borrarAtras())
    }

    @Test
    fun `el cursor no se sale del texto`() {
        assertEquals(0, TextoEditable("ab", 0).izquierda().cursor)
        assertEquals(2, TextoEditable("ab", 2).derecha().cursor)
        assertEquals(2, TextoEditable("ab", 0).colocar(99).cursor)
        assertEquals(0, TextoEditable("ab", 2).colocar(-5).cursor)
        assertThrows(IllegalArgumentException::class.java) { TextoEditable("ab", 3) }
    }

    @Test
    fun `los simbolos matematicos son un caracter cada uno`() {
        val t = TextoEditable().insertar("2").insertar("×").insertar("π")
        assertEquals("2×π", t.texto)
        assertEquals("2×", t.borrarAtras().texto)
    }
}
