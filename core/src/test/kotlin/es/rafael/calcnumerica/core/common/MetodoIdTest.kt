package es.rafael.calcnumerica.core.common

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class MetodoIdTest {
    @Test
    fun `los niveles estan ordenados de menor a mayor complejidad`() {
        assertTrue(Nivel.SIMPLE < Nivel.INTERMEDIO)
        assertTrue(Nivel.INTERMEDIO < Nivel.AVANZADO)
    }

    @Test
    fun `la clave de recurso de cada metodo es metodo_ mas el nombre en minusculas`() {
        assertEquals("metodo_suma_compensada", MetodoId.SUMA_COMPENSADA.claveRecurso)
        for (m in MetodoId.entries) assertEquals("metodo_" + m.name.lowercase(), m.claveRecurso)
    }

    @Test
    fun `el metodo de ejemplo no se muestra a quien no es avanzado`() {
        assertEquals(Nivel.AVANZADO, MetodoId.SUMA_COMPENSADA.nivelMinimo)
    }

    @Test
    fun `evaluar una expresion es un metodo de nivel simple en el area de expresiones`() {
        assertEquals(Area.EXPR, MetodoId.EVALUAR_EXPRESION.area)
        assertEquals(Nivel.SIMPLE, MetodoId.EVALUAR_EXPRESION.nivelMinimo)
    }
}
