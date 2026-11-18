package es.rafael.calcnumerica.nativa

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

/** «Estequiometría» en la interfaz real (fase 21I): el ajuste del propano y el reactivo limitante. */
@RunWith(AndroidJUnit4::class)
class QuimicaUiTest {
    private val regla = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val cadena: RuleChain = RuleChain.outerRule(SesionLimpia()).around(regla)

    private fun existe(etiqueta: String) = regla.onAllNodesWithTag(etiqueta, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun texto(etiqueta: String): String =
        regla.onNodeWithTag(etiqueta, useUnmergedTree = true).fetchSemanticsNode().config.getOrElse(SemanticsProperties.Text) { emptyList() }.joinToString { it.text }

    private fun abrir() {
        regla.onNodeWithTag("boton_modulos").performClick()
        regla.onNodeWithTag("modulo_estequiometria").performScrollTo().performClick()
        regla.onNodeWithTag("pantalla_quimica").assertIsDisplayed()
    }

    @Test
    fun ajusteYReactivoLimitante() {
        abrir()
        regla.onNodeWithTag("qu_reaccion").performScrollTo().performTextReplacement("Fe + O2 = Fe2O3")
        regla.onNodeWithTag("qu_calcular").performScrollTo().performClick()
        regla.waitUntil(30_000) { existe("qu_ecuacion") }
        assertEquals("4 Fe + 3 O2 → 2 Fe2O3", texto("qu_ecuacion"))
        regla.onNodeWithTag("qu_op_cantidades").performScrollTo().performClick()
        regla.onNodeWithTag("qu_ejemplo").performClick()
        regla.onNodeWithTag("qu_calcular").performScrollTo().performClick()
        regla.waitUntil(30_000) { existe("qu_limitante") }
        assertTrue(texto("qu_limitante"), texto("qu_limitante").endsWith("O2"))
    }
}
