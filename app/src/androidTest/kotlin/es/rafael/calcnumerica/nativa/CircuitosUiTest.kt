package es.rafael.calcnumerica.nativa

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import es.rafael.calcnumerica.core.common.Nivel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

/** El módulo «Circuitos» (fase 24A) en la interfaz real: el divisor da 7,5 V y la resonancia del RLC, f₀ = 503,29 Hz con Q = 3,1623. */
@RunWith(AndroidJUnit4::class)
class CircuitosUiTest {
    private val regla = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val cadena: RuleChain = RuleChain.outerRule(SesionLimpia()).around(regla)

    private val sesion get() = ApplicationProvider.getApplicationContext<CalculadoraApp>().sesion

    private fun existe(etiqueta: String) = regla.onAllNodesWithTag(etiqueta, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun elDivisorDaSieteYMedioYLaResonanciaSuFrecuenciaYSuQ() {
        runBlocking { sesion.cambiarNivel(Nivel.INTERMEDIO) }
        regla.onNodeWithTag("boton_modulos").performClick()
        regla.onNodeWithTag("modulo_circuitos").performScrollTo().performClick()
        regla.onNodeWithTag("pantalla_circuitos").assertIsDisplayed()
        regla.onNodeWithTag("ci_calcular").performScrollTo().performClick()
        regla.waitUntil(30_000) { existe("ci_tabla_nodos") || existe("ci_error_entrada") }
        regla.onNodeWithTag("ci_tabla_nodos").performScrollTo()
        assertTrue(regla.onAllNodesWithText("7,5", substring = true).fetchSemanticsNodes().isNotEmpty())
        regla.onNodeWithTag("seccion_ejemplos").performScrollTo().performClick()
        regla.onNodeWithTag("ci_ej_resonancia").performScrollTo().performClick()
        regla.onNodeWithTag("ci_calcular").performScrollTo().performClick()
        regla.waitUntil(30_000) { existe("ci_pico") }
        regla.onNodeWithTag("ci_pico").performScrollTo().assertIsDisplayed()
        assertTrue(regla.onAllNodesWithText("503,2921", substring = true).fetchSemanticsNodes().isNotEmpty())
        assertTrue(regla.onAllNodesWithText("3,1623", substring = true).fetchSemanticsNodes().isNotEmpty())
        regla.onNodeWithTag("ci_grafica_magnitud").performScrollTo().assertIsDisplayed()
    }
}
