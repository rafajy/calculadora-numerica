package es.rafael.calcnumerica.nativa

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import es.rafael.calcnumerica.nativa.dominio.Autoverificacion
import es.rafael.calcnumerica.nativa.dominio.Fichas
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

/**
 * «Comprobar este móvil» en la interfaz real (fase 21E): desde Ajustes empieza sola y da «N de N» con el MISMO N que la batería que corre
 * `CoreEnDispositivoTest`; repetirla y cancelarla deja un informe «Cancelada».
 */
@RunWith(AndroidJUnit4::class)
class AutoverificacionUiTest {
    private val regla = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val cadena: RuleChain = RuleChain.outerRule(SesionLimpia()).around(regla)

    private fun existe(etiqueta: String) = regla.onAllNodesWithTag(etiqueta, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun texto(etiqueta: String): String =
        regla.onNodeWithTag(etiqueta, useUnmergedTree = true).fetchSemanticsNode().config.getOrElse(SemanticsProperties.Text) { emptyList() }.joinToString { it.text }

    @Test
    fun desdeAjustesDaTodasCorrectasConElMismoRecuentoYSeCancela() {
        val n = Autoverificacion.casos(Fichas.cargar(InstrumentationRegistry.getInstrumentation().targetContext.resources).values).size
        regla.onNodeWithTag("boton_modulos").performClick()
        regla.onNodeWithTag("boton_ajustes").performScrollTo().performClick()
        regla.onNodeWithTag("aj_comprobar_movil").performScrollTo().performClick()
        regla.waitUntil(10_000) { existe("pantalla_autoverificacion") }
        regla.waitUntil(240_000) { existe("av_resumen") }
        // si alguna no cuadra, el mensaje dice cuál (la tarjeta de su discrepancia)
        val malas = regla.onAllNodesWithTag("av_discrepancia_0").fetchSemanticsNodes().joinToString { nodo ->
            nodo.children.joinToString(" · ") { hijo -> hijo.config.getOrElse(SemanticsProperties.Text) { emptyList() }.joinToString { it.text } }
        }
        assertEquals(malas, "Correctas en este móvil: $n de $n", texto("av_resumen"))
        assertTrue(existe("av_todo_bien"))
        assertTrue(existe("av_area_fichas") && existe("av_area_funciones"))
        // repetir y cancelar
        regla.onNodeWithTag("av_comprobar").performScrollTo().performClick()
        regla.waitUntil(10_000) { existe("av_cancelar") }
        regla.onNodeWithTag("av_cancelar").performClick()
        regla.waitUntil(5_000) { existe("av_resumen") }
        assertTrue(texto("av_resumen"), texto("av_resumen").startsWith("Cancelada"))
    }
}
