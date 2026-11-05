package es.rafael.calcnumerica.nativa.datos

import es.rafael.calcnumerica.core.common.Valor
import org.junit.Assert.assertEquals
import org.junit.Test

class PoliticaRecientesTest {
    private fun r(id: Long, fijado: Boolean = false) = Reciente(id, Valor.Escalar(id.toDouble()), "e$id", fijado)

    private fun ids(l: List<Reciente>) = l.map { it.id }

    @Test
    fun `los cinco ultimos resultados, el mas nuevo primero`() {
        var l = emptyList<Reciente>()
        for (k in 1L..7L) l = PoliticaRecientes.anadir(l, r(k))
        assertEquals(listOf(7L, 6L, 5L, 4L, 3L), ids(l))
    }

    @Test
    fun `un fijado nunca sale solo`() {
        var l = emptyList<Reciente>()
        for (k in 1L..5L) l = PoliticaRecientes.anadir(l, r(k, fijado = k == 2L))
        for (k in 6L..9L) l = PoliticaRecientes.anadir(l, r(k))
        assertEquals(5, l.size)
        assertEquals(setOf(2L, 9L, 8L, 7L, 6L), ids(l).toSet())
    }

    @Test
    fun `con los cinco fijados no entra ninguno hasta desfijar uno`() {
        var l = (1L..5L).map { r(it, fijado = true) }
        assertEquals(l, PoliticaRecientes.anadir(l, r(6)))
        l = l.map { if (it.id == 3L) it.copy(fijado = false) else it }
        assertEquals(setOf(1L, 2L, 4L, 5L, 6L), ids(PoliticaRecientes.anadir(l, r(6))).toSet())
    }

    @Test
    fun `se muestran primero los fijados y despues los demas`() {
        val l = listOf(r(5), r(4, true), r(3), r(2, true), r(1))
        assertEquals(listOf(4L, 2L, 5L, 3L, 1L), ids(PoliticaRecientes.paraMostrar(l)))
    }
}
