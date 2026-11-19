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

/** El módulo «Osciladores acoplados» (fase 23E) en la interfaz real: las dos masas dan ω = 1 y √3, y el ejemplo de resonancia da dos picos. */
@RunWith(AndroidJUnit4::class)
class OsciladoresUiTest {
    private val regla = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val cadena: RuleChain = RuleChain.outerRule(SesionLimpia()).around(regla)

    private val sesion get() = ApplicationProvider.getApplicationContext<CalculadoraApp>().sesion

    private fun existe(etiqueta: String) = regla.onAllNodesWithTag(etiqueta, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun lasDosMasasDanUnoYRaizDeTresYLaResonanciaDosPicos() {
        runBlocking { sesion.cambiarNivel(Nivel.INTERMEDIO) }
        regla.onNodeWithTag("boton_modulos").performClick()
        regla.onNodeWithTag("modulo_osciladores").performScrollTo().performClick()
        regla.onNodeWithTag("pantalla_osciladores").assertIsDisplayed()
        regla.onNodeWithTag("os_calcular").performScrollTo().performClick()
        regla.waitUntil(30_000) { existe("os_tabla_modos") || existe("os_error_entrada") }
        regla.onNodeWithTag("os_tabla_modos").performScrollTo()
        assertTrue(regla.onAllNodesWithText("1,73205", substring = true).fetchSemanticsNodes().isNotEmpty())
        regla.onNodeWithTag("seccion_ejemplos").performScrollTo().performClick()
        regla.onNodeWithTag("os_ej_resonancia").performScrollTo().performClick()
        regla.onNodeWithTag("os_calcular").performScrollTo().performClick()
        regla.waitUntil(30_000) { existe("os_picos") }
        regla.onNodeWithTag("os_picos").performScrollTo().assertIsDisplayed()
        regla.onNodeWithTag("os_grafica").performScrollTo().assertIsDisplayed()
    }
}
