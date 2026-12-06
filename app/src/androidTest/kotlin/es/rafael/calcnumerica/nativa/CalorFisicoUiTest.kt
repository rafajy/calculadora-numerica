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

/** El módulo «Calor físico» (fase 24B) en la interfaz real: la barra por omisión se calcula, el reproductor avanza y la barra aislada conserva la energía. */
@RunWith(AndroidJUnit4::class)
class CalorFisicoUiTest {
    private val regla = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val cadena: RuleChain = RuleChain.outerRule(SesionLimpia()).around(regla)

    private val sesion get() = ApplicationProvider.getApplicationContext<CalculadoraApp>().sesion

    private fun existe(etiqueta: String) = regla.onAllNodesWithTag(etiqueta, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun laBarraSeCalculaElReproductorAvanzaYLaAisladaConservaLaEnergia() {
        runBlocking { sesion.cambiarNivel(Nivel.INTERMEDIO) }
        regla.onNodeWithTag("boton_modulos").performClick()
        regla.onNodeWithTag("modulo_calor_fisico").performScrollTo().performClick()
        regla.onNodeWithTag("pantalla_calor_fisico").assertIsDisplayed()
        regla.enFormulario("ca_calcular").performScrollTo().performClick()
        regla.waitUntil(60_000) { existe("ca_grafica_perfil") || existe("ca_error_entrada") }
        regla.enFormulario("ca_grafica_perfil").performScrollTo().assertIsDisplayed()
        // el reproductor: vuelve a empezar desde el principio y avanza
        fun alFinal() = regla.onAllNodesWithText("t = 3600 s", substring = true).fetchSemanticsNodes().isNotEmpty()
        assertTrue(alFinal())
        regla.enFormulario("ca_reproducir").performScrollTo().performClick()
        regla.waitUntil(5_000) { !alFinal() }
        // (60 ms por fotograma; en el emulador API 24 cargado, cada fotograma tarda más y la reproducción entera pasaba a veces de 30 s)
        regla.waitUntil(120_000) { alFinal() }
        regla.onNodeWithTag("seccion_ejemplos").performScrollTo().performClick()
        regla.enFormulario("ca_ej_aislada").performScrollTo().performClick()
        regla.enFormulario("ca_calcular").performScrollTo().performClick()
        regla.waitUntil(60_000) { existe("ca_balance") }
        regla.enFormulario("ca_media_final").performScrollTo()
        assertTrue(regla.onAllNodesWithText("49,7", substring = true).fetchSemanticsNodes().isNotEmpty())
    }
}
