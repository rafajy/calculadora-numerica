package es.rafael.calcnumerica.nativa

import android.graphics.drawable.GradientDrawable
import android.view.View
import android.widget.FrameLayout
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import es.rafael.calcnumerica.nativa.datos.EstiloInterfaz
import es.rafael.calcnumerica.nativa.dominio.Recorrido
import es.rafael.calcnumerica.nativa.widget.WidgetCalculadora
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

/** Lote 6 de las propuestas de A (A-034 y A-035; A-033 se aplicó antes) en la app real. */
@RunWith(AndroidJUnit4::class)
class PropuestasALote6UiTest {
    private val regla = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val cadena: RuleChain = RuleChain.outerRule(SesionLimpia()).around(regla)

    private val app get() = ApplicationProvider.getApplicationContext<CalculadoraApp>()

    private fun existe(etiqueta: String) = regla.onAllNodesWithTag(etiqueta, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    /** A-034: en cada paso del recorrido, el globo no tapa el elemento que señala, y el recorrido acaba en «¡Listo!» sin perder pasos. */
    @Test
    fun a034ElGloboNoTapaNuncaSuObjetivo() {
        regla.runOnIdle { app.recorrido.empezar() }
        regla.waitUntil(5_000) { existe("recorrido_globo") }
        var vueltas = 0
        var vistos = 0
        while (existe("recorrido") && vueltas++ < 20) {
            regla.waitForIdle()
            val estado = app.recorrido
            val pasos = Recorrido.pasos(estado.objetivos.keys)
            val paso = pasos[estado.paso.coerceAtMost(pasos.lastIndex)]
            val objetivo = paso.objetivo?.let { estado.objetivos[it] }
            val globo = regla.onNodeWithTag("recorrido_globo").fetchSemanticsNode().boundsInRoot
            if (objetivo != null) {
                vistos++
                assertFalse("el globo tapa ${paso.objetivo}: globo $globo, objetivo $objetivo", globo.overlaps(objetivo))
            }
            regla.onNodeWithTag("recorrido_siguiente").performClick()
        }
        assertTrue("el recorrido señaló $vistos elementos", vistos >= 5)
        assertFalse(existe("recorrido"))
    }

    /** El color de fondo de la vista [id] del widget tal como lo pinta [WidgetCalculadora.vistas]. */
    private fun fondo(raiz: View, id: Int): Int = (raiz.findViewById<View>(id).background as GradientDrawable).color!!.defaultColor

    /**
     * A-035: con el estilo Atlas el widget toma sus colores (fondo, teclas, operadores, «=» y favoritos); con Actual, los de siempre. Las teclas y
     * lo que hacen no cambian (12 × 3 = 36).
     */
    @Test
    fun a035ElWidgetTomaLosColoresDelEstilo() {
        val c = regla.activity
        fun pintar(): View {
            val padre = FrameLayout(c)
            return WidgetCalculadora.vistas(c, 7_000).apply(c, padre)
        }
        runBlocking { app.sesion.cambiarAjustes { it.copy(estilo = EstiloInterfaz.ACTUAL) } }
        var v = pintar()
        assertEquals(c.getColor(R.color.widget_fondo), fondo(v, R.id.w_raiz))
        assertEquals(c.getColor(R.color.widget_tecla), fondo(v, R.id.w_d7))
        runBlocking { app.sesion.cambiarAjustes { it.copy(estilo = EstiloInterfaz.ATLAS) } }
        v = pintar()
        assertEquals(c.getColor(R.color.widget_atlas_fondo), fondo(v, R.id.w_raiz))
        assertEquals(c.getColor(R.color.widget_atlas_tecla), fondo(v, R.id.w_d7))
        assertEquals(c.getColor(R.color.widget_atlas_operador), fondo(v, R.id.w_mas))
        assertEquals(c.getColor(R.color.widget_atlas_igual), fondo(v, R.id.w_igual))
        assertEquals(c.getColor(R.color.widget_atlas_favorito), fondo(v, R.id.w_abrir))
        // las cuentas, las mismas
        for (t in listOf("D1", "D2", "POR", "D3", "IGUAL")) WidgetCalculadora.pulsar(c, 7_000, es.rafael.calcnumerica.nativa.widget.TeclaMini.valueOf(t))
        assertEquals("36", WidgetCalculadora.estado(c, 7_000).resultado)
        WidgetCalculadora.pulsar(c, 7_000, es.rafael.calcnumerica.nativa.widget.TeclaMini.LIMPIAR)
    }
}
