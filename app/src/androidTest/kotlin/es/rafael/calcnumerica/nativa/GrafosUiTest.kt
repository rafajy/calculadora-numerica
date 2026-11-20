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

/** El módulo «Grafos y Markov» (fase 25E) en la interfaz real: el camino mínimo y la ruina del jugador. */
@RunWith(AndroidJUnit4::class)
class GrafosUiTest {
    private val regla = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val cadena: RuleChain = RuleChain.outerRule(SesionLimpia()).around(regla)

    private val sesion get() = ApplicationProvider.getApplicationContext<CalculadoraApp>().sesion

    private fun existe(etiqueta: String) = regla.onAllNodesWithTag(etiqueta, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun elCaminoMinimoYLaRuinaDelJugador() {
        runBlocking { sesion.cambiarNivel(Nivel.INTERMEDIO) }
        regla.onNodeWithTag("boton_modulos").performClick()
        regla.onNodeWithTag("modulo_grafos").performScrollTo().performClick()
        regla.onNodeWithTag("pantalla_grafos").assertIsDisplayed()
        regla.onNodeWithTag("gr_calcular").performScrollTo().performClick()
        regla.waitUntil(60_000) { existe("tarjeta_resultado_gr") || existe("gr_error_entrada") }
        regla.onNodeWithTag("gr_grafica").performScrollTo().assertIsDisplayed()
        assertTrue(regla.onAllNodesWithText("Camino: s → y → t → x (longitud 9)", substring = true).fetchSemanticsNodes().isNotEmpty())
        regla.onNodeWithTag("seccion_ejemplos").performScrollTo().performClick()
        regla.onNodeWithTag("gr_ej_ruina").performScrollTo().performClick()
        regla.onNodeWithTag("gr_matriz").performScrollTo().assertIsDisplayed()
        regla.onNodeWithTag("gr_calcular").performScrollTo().performClick()
        regla.waitUntil(60_000) { regla.onAllNodesWithText("Estados absorbentes: 1, 6", substring = true).fetchSemanticsNodes().isNotEmpty() }
        regla.onNodeWithTag("gr_resumen").performScrollTo().assertIsDisplayed()
    }
}
