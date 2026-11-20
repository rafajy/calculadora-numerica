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

/** El módulo «Retardos y EDE» (fase 25F) en la interfaz real: y′ = −y(t − 1) y el browniano geométrico. */
@RunWith(AndroidJUnit4::class)
class RetardosUiTest {
    private val regla = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val cadena: RuleChain = RuleChain.outerRule(SesionLimpia()).around(regla)

    private val sesion get() = ApplicationProvider.getApplicationContext<CalculadoraApp>().sesion

    private fun existe(etiqueta: String) = regla.onAllNodesWithTag(etiqueta, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun elRetardoYElBrownianoGeometrico() {
        runBlocking { sesion.cambiarNivel(Nivel.AVANZADO) }
        regla.onNodeWithTag("boton_modulos").performClick()
        regla.onNodeWithTag("modulo_retardos").performScrollTo().performClick()
        regla.onNodeWithTag("pantalla_retardos").assertIsDisplayed()
        regla.onNodeWithTag("re_calcular").performScrollTo().performClick()
        regla.waitUntil(60_000) { existe("tarjeta_resultado_re") || existe("re_error_entrada") }
        regla.onNodeWithTag("re_grafica").performScrollTo().assertIsDisplayed()
        assertTrue(regla.onAllNodesWithText("discontinuidades propagadas", substring = true).fetchSemanticsNodes().isNotEmpty())
        regla.onNodeWithTag("seccion_ejemplos").performScrollTo().performClick()
        regla.onNodeWithTag("re_ej_browniano").performScrollTo().performClick()
        regla.onNodeWithTag("re_difusion").performScrollTo().assertIsDisplayed()
        regla.onNodeWithTag("re_calcular").performScrollTo().performClick()
        regla.waitUntil(60_000) { regla.onAllNodesWithText("el 90 % de las trayectorias", substring = true).fetchSemanticsNodes().isNotEmpty() }
        regla.onNodeWithTag("re_resumen").performScrollTo().assertIsDisplayed()
    }
}
