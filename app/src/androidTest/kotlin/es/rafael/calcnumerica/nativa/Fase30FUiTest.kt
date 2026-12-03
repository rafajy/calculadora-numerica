package es.rafael.calcnumerica.nativa

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

/**
 * Fase 30F (usabilidad, explicar los métodos) en la app real: «Paso a paso» en el resultado de un método iterativo (cada paso en palabras, con sus
 * valores y la gráfica de cómo avanza) y «Cómo funciona» junto a «Ficha del método» en cualquier módulo: el dibujo si lo hay, la idea en llano y
 * la fórmula, con el paso a la ficha completa. Raíces sigue con los suyos de la 30A, sin repetirlos.
 */
@RunWith(AndroidJUnit4::class)
class Fase30FUiTest {
    private val regla = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val cadena: RuleChain = RuleChain.outerRule(SesionLimpia()).around(regla)

    private fun existe(etiqueta: String) = regla.onAllNodesWithTag(etiqueta, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun texto(etiqueta: String): String =
        regla.onNodeWithTag(etiqueta, useUnmergedTree = true).fetchSemanticsNode().config[SemanticsProperties.Text].joinToString("") { it.text }

    private fun abrir(modulo: String) {
        regla.onNodeWithTag("boton_modulos").performClick()
        regla.onNodeWithTag("modulo_$modulo").performScrollTo().performClick()
    }

    @Test
    fun elPasoAPasoCuentaCadaPasoConSusValoresYSuGrafica() {
        abrir("optimizacion")
        regla.enFormulario("ot_calcular").performScrollTo().performClick()
        regla.waitUntil(60_000) { existe("tarjeta_resultado_ot") }
        // plegado, como en Raíces: quien no lo quiere no lo ve
        assertFalse(existe("paso_texto_ot"))
        regla.onNodeWithTag("seccion_pasos_ot").performScrollTo().performClick()
        regla.waitUntil(5_000) { existe("paso_numero_ot") }
        assertTrue(texto("paso_numero_ot"), texto("paso_numero_ot").startsWith("Paso 1 de "))
        val total = texto("paso_numero_ot").substringAfterLast(' ').toInt()
        assertTrue("BFGS en Rosenbrock da varios pasos: $total", total > 3)
        regla.onNodeWithTag("paso_anterior_ot").assertIsNotEnabled()
        // la frase de la ficha con los valores de este paso, los valores y la gráfica con su pie
        regla.onNodeWithTag("paso_texto_ot", useUnmergedTree = true).performScrollTo().assertIsDisplayed()
        regla.onNodeWithTag("paso_valores_ot", useUnmergedTree = true).assertTextContains("f(x)", substring = true)
        regla.onNodeWithTag("paso_grafica_ot").performScrollTo().assertIsDisplayed()
        regla.onNodeWithTag("paso_pie_ot", useUnmergedTree = true).assertTextContains("este paso", substring = true)
        regla.onNodeWithTag("paso_siguiente_ot").performScrollTo().performClick()
        assertTrue(texto("paso_numero_ot").startsWith("Paso 2 de "))
        // el último dice por qué se para
        regla.onNodeWithTag("paso_ultimo_ot").performScrollTo().performClick()
        assertTrue(texto("paso_numero_ot").startsWith("Paso $total de "))
        regla.onNodeWithTag("paso_texto_ot", useUnmergedTree = true).assertTextContains("Aquí se para", substring = true)
        regla.onNodeWithTag("paso_siguiente_ot").assertIsNotEnabled()
    }

    @Test
    fun comoFuncionaConDibujoIdeaYFormulaYLlevaALaFicha() {
        abrir("optimizacion")
        regla.enFormulario("como_funciona").performScrollTo().performClick()
        regla.onNodeWithTag("como_funciona_dialogo").assertIsDisplayed()
        // la ficha se lee fuera del hilo principal
        regla.waitUntil(10_000) { existe("como_funciona_idea") }
        regla.onNodeWithTag("como_funciona_dibujo").assertExists()
        regla.onNodeWithTag("como_funciona_pie", useUnmergedTree = true).assertExists()
        regla.onNodeWithTag("como_funciona_idea", useUnmergedTree = true).assertExists()
        regla.onNodeWithTag("como_funciona_formula", useUnmergedTree = true).assertExists()
        regla.onNodeWithTag("como_funciona_ficha").performClick()
        regla.waitUntil(10_000) { existe("pantalla_docente") }
    }

    @Test
    fun sinDibujoFielSoloElTextoYRaicesNoLoRepite() {
        // el determinante no tiene un dibujo que lo explique de verdad: la idea y la fórmula
        abrir("matrices")
        regla.enFormulario("como_funciona").performScrollTo().performClick()
        regla.waitUntil(10_000) { existe("como_funciona_idea") }
        assertFalse(existe("como_funciona_dibujo"))
        regla.onNodeWithTag("como_funciona_cerrar").performClick()
        regla.onNodeWithTag("boton_volver").performClick()
        // Raíces conserva su «Cómo funciona» y su «Paso a paso» de la 30A, sin los genéricos
        abrir("raices")
        assertTrue(existe("rz_como_funciona"))
        assertFalse(existe("como_funciona"))
        regla.tocarEjemplo("rz_ejemplo")
        regla.onNodeWithTag("rz_calcular").performScrollTo().performClick()
        regla.waitUntil(30_000) { existe("tarjeta_resultado_rz") }
        assertTrue(existe("rz_seccion_pasos"))
        assertFalse(existe("seccion_pasos_rz"))
    }
}
