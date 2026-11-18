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
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

/** «Aplicaciones de la integral» en la interfaz real (fase 21G): el volumen del plan con su sólido, que se gira, y Riemann con el deslizador. */
@RunWith(AndroidJUnit4::class)
class AplicacionesUiTest {
    private val regla = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val cadena: RuleChain = RuleChain.outerRule(SesionLimpia()).around(regla)

    private fun existe(etiqueta: String) = regla.onAllNodesWithTag(etiqueta, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun texto(etiqueta: String): String =
        regla.onNodeWithTag(etiqueta, useUnmergedTree = true).fetchSemanticsNode().config.getOrElse(SemanticsProperties.Text) { emptyList() }.joinToString { it.text }

    private fun abrir() {
        regla.onNodeWithTag("boton_modulos").performClick()
        regla.onNodeWithTag("modulo_aplicaciones_integral").performScrollTo().performClick()
        regla.onNodeWithTag("pantalla_aplicaciones").assertIsDisplayed()
    }

    @Test
    fun elVolumenDelPlanConSuSolido() {
        abrir()
        regla.onNodeWithTag("ai_op_volumen").performClick()
        regla.onNodeWithTag("ai_ejemplo").performClick()
        regla.onNodeWithTag("ai_calcular").performScrollTo().performClick()
        regla.waitUntil(30_000) { existe("ai_valor") }
        // π/2 = 1,5707963267948966
        assertTrue(texto("ai_valor"), "1,57079632679" in texto("ai_valor"))
        assertTrue(texto("ai_planteamiento"), texto("ai_planteamiento").startsWith("V = π ∫[0; 1]"))
        regla.onNodeWithTag("ai_solido").performScrollTo().performTouchInput { swipeLeft() }
        assertTrue(existe("ai_solido"))
    }

    @Test
    fun riemannConElDeslizador() {
        abrir()
        regla.onNodeWithTag("ai_op_riemann").performClick()
        regla.onNodeWithTag("ai_ejemplo").performClick()
        regla.onNodeWithTag("ai_calcular").performScrollTo().performClick()
        regla.waitUntil(30_000) { existe("ai_suma") }
        assertTrue(texto("ai_suma"), "n = 10" in texto("ai_suma"))
        // el deslizador al mínimo (como lo mueve TalkBack: la acción SetProgress llama al mismo onValueChange que el dedo)
        regla.onNodeWithTag("ai_n").performScrollTo().performSemanticsAction(SemanticsActions.SetProgress) { it(1f) }
        regla.waitUntil(30_000) { texto("ai_suma").let { "n = 10)" !in it } }
        assertTrue(texto("ai_n_texto"), texto("ai_n_texto").endsWith(" 1"))
        assertTrue(texto("ai_suma"), "n = 1)" in texto("ai_suma"))
    }
}
