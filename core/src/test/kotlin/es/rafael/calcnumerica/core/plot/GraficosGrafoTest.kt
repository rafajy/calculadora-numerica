package es.rafael.calcnumerica.core.plot

import es.rafael.calcnumerica.core.graph.Arista
import es.rafael.calcnumerica.core.graph.Grafo
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Fase 25E: el dibujo de un grafo: nodos en la circunferencia, aristas resaltadas encima y los nombres con sus valores. */
class GraficosGrafoTest {
    @Test
    fun `nodos, aristas resaltadas y etiquetas`() {
        val g = Grafo(4, listOf(Arista(0, 1, 2.0), Arista(1, 2, 3.0), Arista(2, 3, 1.0), Arista(3, 3, 1.0)), dirigido = true)
        val e = GraficosGrafo.dibujo(g, listOf("A", "B", "C", "D"), resaltadas = setOf(1), valores = doubleArrayOf(0.0, 2.0, 5.0, Double.POSITIVE_INFINITY))
        val lineas = e.primitivas.filterIsInstance<Polilinea>()
        assertEquals(4, lineas.size)
        assertEquals(GraficosGrafo.COLOR_RESALTADA, lineas.last().color) // la resaltada, la última
        val textos = e.primitivas.filterIsInstance<Texto>().map { it.texto }
        assertTrue("C (5)" in textos && "D (∞)" in textos, "$textos")
        assertTrue("3" in textos) // el peso de la arista resaltada
        val (x, y) = GraficosGrafo.posicion(0, 4)
        assertEquals(0.0, x, 1e-15); assertEquals(1.0, y, 1e-15)
    }
}
