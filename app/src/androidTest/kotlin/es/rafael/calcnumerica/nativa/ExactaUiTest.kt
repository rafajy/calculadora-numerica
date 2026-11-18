package es.rafael.calcnumerica.nativa

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

/** «Álgebra exacta» en la interfaz real (fase 21H): la escalonada del ejemplo, los pasos navegables y el núcleo de 1…9. */
@RunWith(AndroidJUnit4::class)
class ExactaUiTest {
    private val regla = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val cadena: RuleChain = RuleChain.outerRule(SesionLimpia()).around(regla)

    private fun existe(etiqueta: String) = regla.onAllNodesWithTag(etiqueta, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun texto(etiqueta: String): String =
        regla.onNodeWithTag(etiqueta, useUnmergedTree = true).fetchSemanticsNode().config.getOrElse(SemanticsProperties.Text) { emptyList() }.joinToString { it.text }

    private fun abrir() {
        regla.onNodeWithTag("boton_modulos").performClick()
        regla.onNodeWithTag("modulo_algebra_exacta").performScrollTo().performClick()
        regla.onNodeWithTag("pantalla_exacta").assertIsDisplayed()
    }

    @Test
    fun losPasosSeNavegan() {
        abrir()
        regla.onNodeWithTag("ex_ejemplo").performClick()
        regla.onNodeWithTag("ex_calcular").performScrollTo().performClick()
        regla.waitUntil(30_000) { existe("ex_paso_actual") }
        regla.onNodeWithTag("ex_primero").performScrollTo().performClick()
        assertTrue(texto("ex_paso_actual"), texto("ex_paso_actual").startsWith("0 /"))
        regla.onNodeWithTag("ex_siguiente").performClick()
        assertEquals("F1 ↔ F2", texto("ex_operacion"))
        regla.onNodeWithTag("ex_ultimo").performClick()
        assertTrue(texto("ex_resumen_0"), texto("ex_resumen_0").endsWith("2"))
    }

    @Test
    fun elNucleoDeUnoANueve() {
        abrir()
        regla.onNodeWithTag("ex_op_espacios").performClick()
        regla.onNodeWithTag("ex_ejemplo").performClick()
        regla.onNodeWithTag("ex_calcular").performScrollTo().performClick()
        regla.waitUntil(30_000) { existe("ex_resumen_1") }
        assertTrue(texto("ex_resumen_1"), "(1; −2; 1)" in texto("ex_resumen_1"))
    }
}
