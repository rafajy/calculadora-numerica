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

/** El módulo «Mecánica orbital» (fase 23F) en la interfaz real: Kepler circular da periodo 2π y la colisión frontal se detecta. */
@RunWith(AndroidJUnit4::class)
class OrbitalUiTest {
    private val regla = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val cadena: RuleChain = RuleChain.outerRule(SesionLimpia()).around(regla)

    private val sesion get() = ApplicationProvider.getApplicationContext<CalculadoraApp>().sesion

    private fun existe(etiqueta: String) = regla.onAllNodesWithTag(etiqueta, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun keplerDaPeriodoDosPiYLaColisionSeDetecta() {
        runBlocking { sesion.cambiarNivel(Nivel.INTERMEDIO) }
        regla.onNodeWithTag("boton_modulos").performClick()
        regla.onNodeWithTag("modulo_orbital").performScrollTo().performClick()
        regla.onNodeWithTag("pantalla_orbital").assertIsDisplayed()
        regla.onNodeWithTag("ob_calcular").performScrollTo().performClick()
        regla.waitUntil(30_000) { existe("ob_elementos") || existe("ob_error_entrada") }
        regla.onNodeWithTag("ob_elementos").performScrollTo()
        assertTrue(regla.onAllNodesWithText("6,2831", substring = true).fetchSemanticsNodes().isNotEmpty()) // T ≈ 2π (6,28317 con la masa del planeta)
        regla.onNodeWithTag("seccion_ejemplos").performScrollTo().performClick()
        regla.onNodeWithTag("ob_ej_colision").performScrollTo().performClick()
        regla.onNodeWithTag("ob_calcular").performScrollTo().performClick()
        regla.waitUntil(30_000) { existe("ob_eventos") }
        regla.onNodeWithTag("ob_eventos").performScrollTo().assertIsDisplayed()
    }
}
