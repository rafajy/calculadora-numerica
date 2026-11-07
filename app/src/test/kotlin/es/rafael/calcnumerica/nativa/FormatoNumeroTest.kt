package es.rafael.calcnumerica.nativa

import es.rafael.calcnumerica.core.common.Exacto
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.nativa.ui.comoTexto
import es.rafael.calcnumerica.nativa.ui.comoTextoResumido
import es.rafael.calcnumerica.nativa.ui.exactoComoTexto
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class FormatoNumeroTest {
    @Test
    fun `un complejo se muestra con su signo y coma decimal`() {
        assertEquals("3 + 4i", Valor.Complejo(3.0, 4.0).comoTexto())
        assertEquals("-1,5 − 0,5i", Valor.Complejo(-1.5, -0.5).comoTexto())
    }

    @Test
    fun `un vector complejo omite la parte imaginaria de los elementos reales`() {
        val v = Valor.VectorComplejo(doubleArrayOf(3.0, 1.0, 0.5), doubleArrayOf(0.0, -0.0, -2.0))
        assertEquals("[3, 1, 0,5 − 2i]", v.comoTexto())
        assertEquals("[1 + 1i, 1 − 1i]", Valor.VectorComplejo(doubleArrayOf(1.0, 1.0), doubleArrayOf(1.0, -1.0)).comoTexto())
    }

    @Test
    fun `un vector largo se resume con sus primeros y ultimos elementos y uno corto se muestra entero`() {
        val largo = Valor.Vector(DoubleArray(100) { it + 1.0 })
        assertEquals("[1, 2, 3, 4, 5, 6, …, 95, 96, 97, 98, 99, 100] (100 elementos)", largo.comoTextoResumido())
        assertEquals("[1, 2, 3]", Valor.Vector(doubleArrayOf(1.0, 2.0, 3.0)).comoTextoResumido())
    }

    @Test
    fun `el valor exacto solo se muestra si anade algo`() {
        assertEquals("π/6", Valor.Escalar(0.5235987755982988, Exacto.MultiploDePi(1, 6)).exactoComoTexto())
        assertEquals("3/10", Valor.Escalar(0.30000000000000004, Exacto.Racional(3, 10)).exactoComoTexto())
        assertNull(Valor.Escalar(5.0, Exacto.Racional(5, 1)).exactoComoTexto(), "un 5 exacto es «5»")
        assertNull(Valor.Escalar(5.0).exactoComoTexto())
        assertEquals("0 + 2i", Valor.Complejo(0.0, 2.0, Exacto.CERO, Exacto.Racional(2, 1)).comoTexto())
        assertNull(Valor.Complejo(0.0, 2.0, Exacto.CERO, Exacto.Racional(2, 1)).exactoComoTexto())
        assertEquals("1/2 − π/3i", Valor.Complejo(0.5, -1.0471975511965976, Exacto.Racional(1, 2), Exacto.MultiploDePi(-1, 3)).exactoComoTexto())
    }
}
