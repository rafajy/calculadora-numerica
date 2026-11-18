package es.rafael.calcnumerica.nativa

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import es.rafael.calcnumerica.core.common.Valor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

/** El módulo «Finanzas» en la interfaz real (fase 21F): la hipoteca del plan con su cuadro, las dos TIR y guardar el cuadro como tabla. */
@RunWith(AndroidJUnit4::class)
class FinanzasUiTest {
    private val regla = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val cadena: RuleChain = RuleChain.outerRule(SesionLimpia()).around(regla)

    private fun existe(etiqueta: String) = regla.onAllNodesWithTag(etiqueta, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun texto(etiqueta: String): String =
        regla.onNodeWithTag(etiqueta, useUnmergedTree = true).fetchSemanticsNode().config.getOrElse(SemanticsProperties.Text) { emptyList() }.joinToString { it.text }

    private fun abrir() {
        regla.onNodeWithTag("boton_modulos").performClick()
        regla.onNodeWithTag("modulo_finanzas").performScrollTo().performClick()
        regla.onNodeWithTag("pantalla_finanzas").assertIsDisplayed()
    }

    @Test
    fun laHipotecaDelPlanYGuardarElCuadro() {
        abrir()
        regla.onNodeWithTag("fi_ejemplo").performClick()
        regla.onNodeWithTag("fi_calcular").performScrollTo().performClick()
        regla.waitUntil(30_000) { existe("fi_cuota") }
        assertTrue(texto("fi_cuota"), "421,60 €" in texto("fi_cuota"))
        assertTrue(texto("fi_tae"), "3,041596 %" in texto("fi_tae"))
        assertTrue(existe("fi_grafica"))
        regla.onNodeWithTag("fi_guardar").performScrollTo().performClick()
        regla.onNodeWithTag("campo_nombre_variable").performTextReplacement("hipoteca")
        regla.onNodeWithTag("boton_guardar_confirmar").performClick()
        val sesion = ApplicationProvider.getApplicationContext<CalculadoraApp>().sesion
        regla.waitUntil(5_000) { sesion.interprete.valorDe("hipoteca") != null }
        assertEquals(360, (sesion.interprete.valorDe("hipoteca") as Valor.Tabla).numFilas)
    }

    @Test
    fun lasDosTirDeLosFlujosDelPlan() {
        abrir()
        regla.onNodeWithTag("fi_op_van_tir").performClick()
        regla.onNodeWithTag("fi_flujos").performScrollTo().performTextReplacement("-100; 230; -132")
        regla.onNodeWithTag("fi_calcular").performScrollTo().performClick()
        regla.waitUntil(30_000) { existe("fi_tir_1") }
        assertTrue(texto("fi_tir_0"), "10 %" in texto("fi_tir_0"))
        assertTrue(texto("fi_tir_1"), "20 %" in texto("fi_tir_1"))
        assertTrue(existe("fi_varias_tir"))
    }
}
