package es.rafael.calcnumerica.core.plot

import es.rafael.calcnumerica.core.roots.FuncionEscalar
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Test

/**
 * Fase 30A (usabilidad, decisión 8): la minigráfica de f(x) que se ve mientras se escribe en Raíces. Muestra la función alrededor del intervalo
 * [a, b] (con un 20 % de margen a cada lado) y lo marca con dos líneas; sin intervalo, alrededor de x₀ (± 5) marcado con un punto; sin nada, en
 * [−10, 10]. Nunca falla: una función que no se puede evaluar da una gráfica vacía.
 */
class VistaPreviaRaizTest {
    private val parabola = FuncionEscalar { x -> x * x - 2.0 }

    @Test
    fun `con intervalo lo marca y deja margen`() {
        val e = GraficosRaiz.vistaPrevia(parabola, 0.0, 2.0, null)
        val v = e.vista()
        assertEquals(-0.4, v.xMin, 1e-9)
        assertEquals(2.4, v.xMax, 1e-9)
        val verticales = e.primitivas.filterIsInstance<LineaVertical>().map { it.x }.sorted()
        assertEquals(listOf(0.0, 2.0), verticales)
        assertTrue(e.primitivas.any { it is LineaHorizontal && it.y == 0.0 }, "el eje y = 0")
    }

    @Test
    fun `sin intervalo usa el punto inicial o la ventana de siempre`() {
        val conX0 = GraficosRaiz.vistaPrevia(parabola, null, null, 3.0)
        assertEquals(-2.0, conX0.vista().xMin, 1e-9)
        assertEquals(8.0, conX0.vista().xMax, 1e-9)
        assertTrue(conX0.primitivas.any { it is Puntos && it.xs.contentEquals(doubleArrayOf(3.0)) }, "x₀ marcado")
        val nada = GraficosRaiz.vistaPrevia(parabola, null, null, null)
        assertEquals(-10.0, nada.vista().xMin, 1e-9)
        assertEquals(10.0, nada.vista().xMax, 1e-9)
    }

    @Test
    fun `un intervalo al reves o vacio no se usa`() {
        val e = GraficosRaiz.vistaPrevia(parabola, 2.0, 2.0, null)
        assertEquals(-10.0, e.vista().xMin, 1e-9)
        assertTrue(e.primitivas.none { it is LineaVertical })
    }

    @Test
    fun `una funcion sin valores no rompe la grafica`() {
        val e = GraficosRaiz.vistaPrevia(FuncionEscalar { Double.NaN }, 0.0, 1.0, null)
        assertTrue(e.primitivas.isNotEmpty())
    }
}
