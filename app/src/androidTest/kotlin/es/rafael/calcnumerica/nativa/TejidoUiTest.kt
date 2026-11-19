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

/** El módulo «Autómatas y tejidos» (fases 24G y 24H) en la interfaz real: el tejido por omisión con su animación, y el planeador. */
@RunWith(AndroidJUnit4::class)
class TejidoUiTest {
    private val regla = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val cadena: RuleChain = RuleChain.outerRule(SesionLimpia()).around(regla)

    private val sesion get() = ApplicationProvider.getApplicationContext<CalculadoraApp>().sesion

    private fun existe(etiqueta: String) = regla.onAllNodesWithTag(etiqueta, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun elTejidoSeAnimaYElPlaneadorConservaSusCelulas() {
        runBlocking { sesion.cambiarNivel(Nivel.AVANZADO) }
        regla.onNodeWithTag("boton_modulos").performClick()
        regla.onNodeWithTag("modulo_tejido").performScrollTo().performClick()
        regla.onNodeWithTag("pantalla_tejido").assertIsDisplayed()
        regla.onNodeWithTag("te_calcular").performScrollTo().performClick()
        regla.waitUntil(60_000) { existe("te_grafica_rejilla") || existe("te_error_entrada") }
        regla.onNodeWithTag("te_grafica_rejilla").performScrollTo().assertIsDisplayed()
        regla.onNodeWithTag("te_paso").assertExists()
        regla.onNodeWithTag("seccion_ejemplos").performScrollTo().performClick()
        regla.onNodeWithTag("te_ej_planeador").performScrollTo().performClick()
        regla.onNodeWithTag("te_calcular").performScrollTo().performClick()
        regla.waitUntil(60_000) { regla.onAllNodesWithText("Generación 80", substring = true).fetchSemanticsNodes().isNotEmpty() }
        assertTrue(regla.onAllNodesWithText("vivas: 5", substring = true).fetchSemanticsNodes().isNotEmpty())
    }
}
