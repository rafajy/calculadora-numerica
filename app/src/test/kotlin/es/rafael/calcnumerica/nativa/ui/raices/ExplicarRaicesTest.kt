package es.rafael.calcnumerica.nativa.ui.raices

import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Traza
import es.rafael.calcnumerica.core.plot.EjeSpec
import es.rafael.calcnumerica.core.plot.LineaVertical
import es.rafael.calcnumerica.core.plot.PlotScene
import es.rafael.calcnumerica.core.plot.Polilinea
import es.rafael.calcnumerica.core.plot.Puntos
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Test

/**
 * Fase 30A (usabilidad, decisión 9): «Paso a paso» (cada iteración contada en palabras, con su dibujo) y «Cómo funciona» (la idea del método con
 * un dibujo fijo) en Raíces. Se construyen con la traza que ya devuelve el motor: no se recalcula nada.
 */
class ExplicarRaicesTest {
    private val newton = Traza(listOf("k", "x", "f(x)", "|Δx|"), listOf(
        doubleArrayOf(0.0, 1.0, -0.25, 0.0), doubleArrayOf(1.0, 1.30, 0.012, 0.30), doubleArrayOf(2.0, 1.288, 1e-5, 0.012),
    ))
    private val biseccion = Traza(listOf("k", "x", "f(x)", "a", "f(a)", "b", "f(b)"), listOf(
        doubleArrayOf(1.0, 1.5, 0.25, 1.0, -1.0, 2.0, 2.0), doubleArrayOf(2.0, 1.25, -0.44, 1.0, -1.0, 1.5, 0.25),
    ))

    @Test
    fun `la familia de cada metodo`() {
        assertEquals(FamiliaRaiz.TANGENTE, FamiliaRaiz.de(MetodoId.NEWTON))
        assertEquals(FamiliaRaiz.TANGENTE, FamiliaRaiz.de(MetodoId.HALLEY))
        assertEquals(FamiliaRaiz.SECANTE, FamiliaRaiz.de(MetodoId.SECANTE))
        assertEquals(FamiliaRaiz.ENCIERRO, FamiliaRaiz.de(MetodoId.BISECCION))
        assertEquals(FamiliaRaiz.ENCIERRO, FamiliaRaiz.de(MetodoId.BRENT))
        assertEquals(FamiliaRaiz.PUNTO_FIJO, FamiliaRaiz.de(MetodoId.PUNTO_FIJO))
        for (m in METODOS_RAICES) FamiliaRaiz.de(m) // todos tienen familia
    }

    @Test
    fun `un paso por fila con el punto de partida y el ultimo marcado`() {
        val p = ExplicarRaices.pasos(MetodoId.NEWTON, newton)
        assertEquals(3, p.size)
        assertEquals(TipoPaso.INICIO, p[0].tipo)
        assertEquals(TipoPaso.TANGENTE, p[1].tipo)
        assertEquals(1.0, p[1].desde, 0.0)
        assertEquals(1.30, p[1].hasta, 0.0)
        assertEquals(-0.25, p[1].fDesde, 0.0)
        assertTrue(p.last().ultimo)
        assertTrue(p.dropLast(1).none { it.ultimo })
    }

    @Test
    fun `en los de encierro cada paso lleva su intervalo`() {
        val p = ExplicarRaices.pasos(MetodoId.BISECCION, biseccion)
        assertEquals(TipoPaso.ENCIERRO, p[0].tipo) // la primera fila ya es un punto probado dentro de [a, b]
        assertEquals(1.0 to 2.0, p[0].intervalo)
        assertEquals(1.0 to 1.5, p[1].intervalo)
    }

    @Test
    fun `el dibujo de un paso marca el punto y su recta o su intervalo`() {
        val base = PlotScene(emptyList(), EjeSpec("x"), EjeSpec("f(x)"))
        val tangente = ExplicarRaices.dibujoPaso(base, ExplicarRaices.pasos(MetodoId.NEWTON, newton)[1])
        assertTrue(tangente.primitivas.any { it is Polilinea }, "el trozo de tangente hasta el eje")
        assertTrue(tangente.primitivas.any { it is Puntos }, "el punto de partida del paso")
        val encierro = ExplicarRaices.dibujoPaso(base, ExplicarRaices.pasos(MetodoId.BISECCION, biseccion)[1])
        assertEquals(listOf(1.0, 1.5), encierro.primitivas.filterIsInstance<LineaVertical>().map { it.x }.sorted())
    }

    @Test
    fun `cada familia tiene su dibujo de como funciona`() {
        for (f in FamiliaRaiz.entries) assertTrue(ExplicarRaices.ilustracion(f).primitivas.isNotEmpty(), "$f")
    }
}
