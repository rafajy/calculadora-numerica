package es.rafael.calcnumerica.nativa

import es.rafael.calcnumerica.nativa.ui.componentes.Loseta
import es.rafael.calcnumerica.nativa.ui.componentes.esAncha
import es.rafael.calcnumerica.nativa.ui.componentes.filasDeLosetas
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Lote 3 de las propuestas de A (`respuestas/A/entrega/cambios_A.md`), lo que se comprueba sin dispositivo. */
class PropuestasALote3Test {
    /** A-014: un valor largo (el x de Sistemas, 2,3,0000000000000004…) o de varias líneas (una matriz) va a lo ancho, nunca en media fila. */
    @Test
    fun `A-014 los valores largos y las matrices van a lo ancho`() {
        assertFalse(Loseta("f(raíz)", "−8,88e-16").esAncha())
        assertTrue(Loseta("x", "[2; 3,0000000000000004; −0,9999999999999999]").esAncha())
        assertTrue(Loseta("A", "1  2\n3  4").esAncha())
        assertTrue(Loseta("n", "1", ancha = true).esAncha())
        // en la rejilla, el largo va solo en su fila y los cortos se emparejan
        val filas = filasDeLosetas(listOf(Loseta("a", "1"), Loseta("x", "[2; 3,0000000000000004; −0,9999999999999999]"), Loseta("b", "2"), Loseta("c", "3")), 2)
        assertEquals(listOf(listOf("a"), listOf("x"), listOf("b", "c")), filas.map { f -> f.map { it.nombre } })
    }
}
