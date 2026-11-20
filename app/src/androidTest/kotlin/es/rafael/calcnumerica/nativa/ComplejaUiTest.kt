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

/** El módulo «Variable compleja» (fase 25C) en la interfaz real: π alrededor de i y el cero de z⁵ + 3z + 1. */
@RunWith(AndroidJUnit4::class)
class ComplejaUiTest {
    private val regla = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val cadena: RuleChain = RuleChain.outerRule(SesionLimpia()).around(regla)

    private val sesion get() = ApplicationProvider.getApplicationContext<CalculadoraApp>().sesion

    private fun existe(etiqueta: String) = regla.onAllNodesWithTag(etiqueta, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun piAlrededorDeIYElCeroDeRouche() {
        runBlocking { sesion.cambiarNivel(Nivel.AVANZADO) }
        regla.onNodeWithTag("boton_modulos").performClick()
        regla.onNodeWithTag("modulo_compleja").performScrollTo().performClick()
        regla.onNodeWithTag("pantalla_compleja").assertIsDisplayed()
        regla.onNodeWithTag("vc_calcular").performScrollTo().performClick()
        regla.waitUntil(60_000) { existe("tarjeta_resultado_vc") || existe("vc_error_entrada") }
        regla.onNodeWithTag("vc_grafica_coloreado").performScrollTo().assertIsDisplayed()
        assertTrue(regla.onAllNodesWithText("3,14159265", substring = true).fetchSemanticsNodes().isNotEmpty())
        regla.onNodeWithTag("seccion_ejemplos").performScrollTo().performClick()
        regla.onNodeWithTag("vc_ej_rouche").performScrollTo().performClick()
        regla.onNodeWithTag("vc_radio").performScrollTo().assertIsDisplayed()
        regla.onNodeWithTag("vc_calcular").performScrollTo().performClick()
        regla.waitUntil(60_000) { regla.onAllNodesWithText("Cero en -0,3319890296", substring = true).fetchSemanticsNodes().isNotEmpty() }
        regla.onNodeWithTag("vc_puntos").performScrollTo().assertIsDisplayed()
        assertTrue(regla.onAllNodesWithText("Cero en -0,3319890296", substring = true).fetchSemanticsNodes().isNotEmpty())
    }
}
