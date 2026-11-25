package es.rafael.calcnumerica.nativa

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import es.rafael.calcnumerica.core.common.Nivel
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

/** «EDO exactas» (fase 27C) en la interfaz real: y″ + y = 0 con y(0) = 1, y′(0) = 0 da cos(t), y una no lineal falla. */
@RunWith(AndroidJUnit4::class)
class EdoExactaUiTest {
    private val regla = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val cadena: RuleChain = RuleChain.outerRule(SesionLimpia()).around(regla)

    private val sesion get() = ApplicationProvider.getApplicationContext<CalculadoraApp>().sesion

    private fun hayTexto(t: String) = regla.onAllNodesWithText(t, substring = true).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun resuelveElOsciladorYRechazaUnaNoLineal() {
        runBlocking { sesion.cambiarNivel(Nivel.AVANZADO) }
        regla.onNodeWithTag("boton_modulos").performClick()
        regla.onNodeWithTag("modulo_edo_exacta").performScrollTo().performClick()
        regla.onNodeWithTag("pantalla_edo_exacta").assertIsDisplayed()
        regla.onNodeWithTag("ee_calcular").performScrollTo().performClick()
        regla.waitUntil(30_000) { hayTexto("= cos(t)") }
        regla.onNodeWithTag("ee_particular").performScrollTo().assertIsDisplayed()
        regla.onNodeWithTag("ee_grafica").performScrollTo().assertIsDisplayed()
        regla.onNodeWithTag("ee_ecuacion").performScrollTo().performTextReplacement("y' = y^2")
        regla.onNodeWithTag("ee_valores").performScrollTo().performTextReplacement("1")
        regla.onNodeWithTag("ee_calcular").performScrollTo().performClick()
        regla.waitUntil(30_000) { hayTexto("no es lineal") }
        regla.onNodeWithTag("tarjeta_resultado_ee").performScrollTo().assertIsDisplayed()
    }
}
