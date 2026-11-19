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

/** El módulo «Ecología» (fase 24E) en la interfaz real: Lotka–Volterra con su equilibrio (3, 2) y la exclusión competitiva. */
@RunWith(AndroidJUnit4::class)
class EcologiaUiTest {
    private val regla = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val cadena: RuleChain = RuleChain.outerRule(SesionLimpia()).around(regla)

    private val sesion get() = ApplicationProvider.getApplicationContext<CalculadoraApp>().sesion

    private fun existe(etiqueta: String) = regla.onAllNodesWithTag(etiqueta, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun lotkaVolterraYExclusion() {
        runBlocking { sesion.cambiarNivel(Nivel.INTERMEDIO) }
        regla.onNodeWithTag("boton_modulos").performClick()
        regla.onNodeWithTag("modulo_ecologia").performScrollTo().performClick()
        regla.onNodeWithTag("pantalla_ecologia").assertIsDisplayed()
        regla.onNodeWithTag("ec_calcular").performScrollTo().performClick()
        regla.waitUntil(60_000) { existe("ec_grafica_fases") || existe("ec_error_entrada") }
        regla.onNodeWithTag("ec_grafica_fases").performScrollTo().assertIsDisplayed()
        assertTrue(regla.onAllNodesWithText("(3, 2)", substring = true).fetchSemanticsNodes().isNotEmpty())
        regla.onNodeWithTag("seccion_ejemplos").performScrollTo().performClick()
        regla.onNodeWithTag("ec_ej_exclusion").performScrollTo().performClick()
        regla.onNodeWithTag("ec_calcular").performScrollTo().performClick()
        regla.waitUntil(60_000) { existe("ec_final") }
        regla.onNodeWithTag("ec_final").performScrollTo().assertIsDisplayed()
    }
}
