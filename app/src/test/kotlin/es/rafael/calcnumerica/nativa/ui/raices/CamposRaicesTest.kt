package es.rafael.calcnumerica.nativa.ui.raices

import es.rafael.calcnumerica.core.common.MetodoId
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Test

/**
 * Fase 30A (usabilidad, decisión 6): el formulario de Raíces muestra solo los datos que usa el método elegido; los demás van plegados en «Otros
 * datos de otros métodos (N)». [camposOpcionalesRaices] dice cuáles se usan y cuáles no.
 */
class CamposRaicesTest {
    private val opcionales = setOf(CampoRaices.A, CampoRaices.B, CampoRaices.X0, CampoRaices.X1, CampoRaices.DERIVADA, CampoRaices.SEGUNDA, CampoRaices.MULTIPLICIDAD)

    @Test
    fun `cada metodo reparte los siete datos opcionales entre usados y no usados`() {
        for (m in METODOS_RAICES) {
            val (usados, otros) = camposOpcionalesRaices(m)
            assertEquals(opcionales, usados + otros, "$m")
            assertTrue((usados intersect otros).isEmpty(), "$m")
        }
    }

    @Test
    fun `lo que usa cada metodo`() {
        assertEquals(setOf(CampoRaices.A, CampoRaices.B), camposOpcionalesRaices(MetodoId.BISECCION).first)
        assertEquals(setOf(CampoRaices.X0, CampoRaices.DERIVADA), camposOpcionalesRaices(MetodoId.NEWTON).first)
        assertEquals(setOf(CampoRaices.X0, CampoRaices.X1), camposOpcionalesRaices(MetodoId.SECANTE).first)
        // el automático admite un intervalo o un punto inicial
        assertEquals(setOf(CampoRaices.A, CampoRaices.B, CampoRaices.X0), camposOpcionalesRaices(MetodoId.RAICES_AUTOMATICO).first)
    }
}

/** Fase 30A (decisión 8): la minigráfica de f(x) se prepara con la función y los datos escritos; sin función válida no hay minigráfica. */
class VistaPreviaRaicesTest {
    private val ctx = es.rafael.calcnumerica.core.expr.Contexto()

    @Test
    fun `con funcion e intervalo marca el intervalo`() {
        val dibujo = InterpreteRaices.preparaVista(EntradaRaices().copy(funcion = "x^2-2", a = "0", b = "2"), ctx)
        val escena = assertNotNullYDibuja(dibujo)
        assertEquals(listOf(0.0, 2.0), escena.primitivas.filterIsInstance<es.rafael.calcnumerica.core.plot.LineaVertical>().map { it.x }.sorted())
    }

    @Test
    fun `un dato que no es numero se ignora y una funcion vacia o mal escrita no se dibuja`() {
        val escena = assertNotNullYDibuja(InterpreteRaices.preparaVista(EntradaRaices().copy(funcion = "cos(x)-x", a = "abc", b = "2", x0 = "1"), ctx))
        assertTrue(escena.primitivas.none { it is es.rafael.calcnumerica.core.plot.LineaVertical }, "sin intervalo válido no hay líneas")
        assertEquals(null, InterpreteRaices.preparaVista(EntradaRaices().copy(funcion = ""), ctx))
        assertEquals(null, InterpreteRaices.preparaVista(EntradaRaices().copy(funcion = "x+"), ctx))
    }

    private fun assertNotNullYDibuja(d: (() -> es.rafael.calcnumerica.core.plot.PlotScene)?): es.rafael.calcnumerica.core.plot.PlotScene {
        if (d == null) throw AssertionError("debería haber minigráfica")
        return d()
    }
}
