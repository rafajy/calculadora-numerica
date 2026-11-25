package es.rafael.calcnumerica.nativa

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.doubleClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

/** El módulo «Gráficos 3D» (fase 12B) en la interfaz real: dibujar, girar con el dedo y volver a la vista inicial. */
@RunWith(AndroidJUnit4::class)
class TresDUiTest {
    private val regla = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val cadena: RuleChain = RuleChain.outerRule(SesionLimpia()).around(regla)

    private fun existe(etiqueta: String) = regla.onAllNodesWithTag(etiqueta, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun abrir() {
        regla.onNodeWithTag("boton_modulos").performClick()
        regla.onNodeWithTag("modulo_graficos_3d").performScrollTo().performClick()
        regla.onNodeWithTag("pantalla_3d").assertIsDisplayed()
    }

    private fun dibujar() {
        regla.onNodeWithTag("td_dibujar").performScrollTo().performClick()
        regla.waitUntil(60_000) { existe("td_lienzo") || existe("td_error_entrada") || existe("texto_error_td") }
    }

    private fun vista(): String = regla.onNodeWithTag("td_lienzo").fetchSemanticsNode().config[SemanticsProperties.StateDescription]

    @Test
    fun laSuperficieSeDibujaYGiraConElDedo() {
        abrir()
        regla.elegirEjemplo("td_ej_ondas")
        dibujar()
        regla.onNodeWithTag("td_lienzo").performScrollTo().assertIsDisplayed()
        val antes = vista()
        regla.onNodeWithTag("td_lienzo").performTouchInput { swipeLeft() }
        regla.waitForIdle()
        assertNotEquals(antes, vista())
        regla.onNodeWithTag("td_lienzo").performTouchInput { doubleClick() }
        regla.waitForIdle()
        assertEquals(antes, vista())
        regla.onNodeWithTag("td_acercar").performScrollTo().performClick()
        regla.waitForIdle()
        assertNotEquals(antes, vista())
        regla.onNodeWithTag("tarjeta_resultado_td").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun laHeliceYLaSillaSeDibujan() {
        abrir()
        regla.elegirEjemplo("td_ej_helice")
        dibujar()
        regla.onNodeWithTag("td_lienzo").performScrollTo().assertIsDisplayed()
        regla.elegirEjemplo("td_ej_silla")
        dibujar()
        regla.onNodeWithTag("td_lienzo").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun elToroLaEsferaImplicitaYElCampoSeDibujan() {
        // fase 27G: los tipos nuevos, cada uno con su lienzo y el botón de PNG
        abrir()
        for (ej in listOf("td_ej_toro", "td_ej_esfera", "td_ej_remolino")) {
            regla.elegirEjemplo(ej)
            dibujar()
            regla.onNodeWithTag("td_lienzo").performScrollTo().assertIsDisplayed()
            regla.onNodeWithTag("td_exportar_png").performScrollTo().assertIsDisplayed()
        }
    }
}
