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

/** El módulo «Caos y fractales» (fase 25G) en la interfaz real: Lorenz y Mandelbrot. */
@RunWith(AndroidJUnit4::class)
class CaosUiTest {
    private val regla = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val cadena: RuleChain = RuleChain.outerRule(SesionLimpia()).around(regla)

    private val sesion get() = ApplicationProvider.getApplicationContext<CalculadoraApp>().sesion

    private fun existe(etiqueta: String) = regla.onAllNodesWithTag(etiqueta, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun lorenzYMandelbrot() {
        runBlocking { sesion.cambiarNivel(Nivel.AVANZADO) }
        regla.onNodeWithTag("boton_modulos").performClick()
        regla.onNodeWithTag("modulo_caos").performScrollTo().performClick()
        regla.onNodeWithTag("pantalla_caos").assertIsDisplayed()
        regla.onNodeWithTag("ca2_calcular").performScrollTo().performClick()
        regla.waitUntil(60_000) { existe("tarjeta_resultado_ca2") || existe("ca2_error_entrada") }
        regla.onNodeWithTag("ca2_grafica").performScrollTo().assertIsDisplayed()
        assertTrue(regla.onAllNodesWithText("Caótico", substring = true).fetchSemanticsNodes().isNotEmpty())
        regla.onNodeWithTag("seccion_ejemplos").performScrollTo().performClick()
        regla.onNodeWithTag("ca2_ej_mandelbrot").performScrollTo().performClick()
        regla.onNodeWithTag("ca2_max_iter").performScrollTo().assertIsDisplayed()
        regla.onNodeWithTag("ca2_calcular").performScrollTo().performClick()
        regla.waitUntil(60_000) { regla.onAllNodesWithText("de los puntos no escapa", substring = true).fetchSemanticsNodes().isNotEmpty() }
        regla.onNodeWithTag("ca2_resumen").performScrollTo().assertIsDisplayed()
    }
}
