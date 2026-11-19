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

/** El módulo «Epidemias» (fase 24F) en la interfaz real: el SIR con R₀ = 3 y su pico, y la versión estocástica. */
@RunWith(AndroidJUnit4::class)
class EpidemiasUiTest {
    private val regla = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val cadena: RuleChain = RuleChain.outerRule(SesionLimpia()).around(regla)

    private val sesion get() = ApplicationProvider.getApplicationContext<CalculadoraApp>().sesion

    private fun existe(etiqueta: String) = regla.onAllNodesWithTag(etiqueta, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun elSirYSuVersionEstocastica() {
        runBlocking { sesion.cambiarNivel(Nivel.INTERMEDIO) }
        regla.onNodeWithTag("boton_modulos").performClick()
        regla.onNodeWithTag("modulo_epidemias").performScrollTo().performClick()
        regla.onNodeWithTag("pantalla_epidemias").assertIsDisplayed()
        regla.onNodeWithTag("ep_aviso").assertIsDisplayed()
        regla.onNodeWithTag("ep_calcular").performScrollTo().performClick()
        regla.waitUntil(60_000) { existe("ep_pico") || existe("ep_error_entrada") }
        regla.onNodeWithTag("ep_r0").performScrollTo()
        assertTrue(regla.onAllNodesWithText("= 3 (", substring = true).fetchSemanticsNodes().isNotEmpty())
        regla.onNodeWithTag("seccion_ejemplos").performScrollTo().performClick()
        regla.onNodeWithTag("ep_ej_brote_menor").performScrollTo().performClick()
        regla.onNodeWithTag("ep_calcular").performScrollTo().performClick()
        regla.waitUntil(60_000) { existe("ep_sin_brote") }
        regla.onNodeWithTag("ep_grafica_principal").performScrollTo().assertIsDisplayed()
    }
}
