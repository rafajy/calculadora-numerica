package es.rafael.calcnumerica.nativa

import es.rafael.calcnumerica.nativa.ui.componentes.Loseta
import es.rafael.calcnumerica.nativa.ui.componentes.filasDeLosetas
import org.junit.Assert.assertEquals
import org.junit.Test

/** Lo que pidió el dueño tras probar las propuestas de A (`rft.txt`, 2026-12-05) y se comprueba sin dispositivo. */
class RevisionRftTest {
    private fun l(n: String, ancha: Boolean = false) = Loseta(n, "1", ancha = ancha)

    /** rft 2: las losetas, en filas de hasta 2 (o 3); la ancha va sola en la suya y la última de un número impar va sola (y se estira). */
    @Test
    fun `las filas de losetas respetan el orden y las anchas`() {
        val nombres = { filas: List<List<Loseta>> -> filas.map { f -> f.map { it.nombre } } }
        assertEquals(listOf(listOf("a", "b"), listOf("c")), nombres(filasDeLosetas(listOf(l("a"), l("b"), l("c")), 2)))
        assertEquals(listOf(listOf("a"), listOf("B"), listOf("c", "d")), nombres(filasDeLosetas(listOf(l("a"), l("B", true), l("c"), l("d")), 2)))
        assertEquals(listOf(listOf("a", "b", "c"), listOf("d", "e")), nombres(filasDeLosetas(listOf("a", "b", "c", "d", "e").map { l(it) }, 3)))
        assertEquals(emptyList<List<String>>(), nombres(filasDeLosetas(emptyList(), 2)))
    }
}
