package es.rafael.calcnumerica.nativa

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import es.rafael.calcnumerica.core.common.Nivel
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

/** «Álgebra de polinomios» (fase 27A) en la interfaz real: x⁴ − 1 factorizado y las fracciones simples de 1/(x² − 1). */
@RunWith(AndroidJUnit4::class)
class AlgebraPoliUiTest {
    private val regla = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val cadena: RuleChain = RuleChain.outerRule(SesionLimpia()).around(regla)

    private val sesion get() = ApplicationProvider.getApplicationContext<CalculadoraApp>().sesion

    private fun hayTexto(t: String) = regla.onAllNodesWithText(t, substring = true).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun factorizaYDescomponeEnFraccionesSimples() {
        runBlocking { sesion.cambiarNivel(Nivel.INTERMEDIO) }
        regla.onNodeWithTag("boton_modulos").performClick()
        regla.onNodeWithTag("modulo_algebra_poli").performScrollTo().performClick()
        regla.onNodeWithTag("pantalla_algebra_poli").assertIsDisplayed()
        regla.onNodeWithTag("ap_calcular").performScrollTo().performClick()
        regla.waitUntil(30_000) { hayTexto("(x - 1)*(x + 1)*(x^2 + 1)") }
        regla.onNodeWithTag("ap_texto_1").performScrollTo().assertTextEquals("(x - 1)*(x + 1)*(x^2 + 1)")
        regla.onNodeWithTag("seccion_ejemplos").performScrollTo().performClick()
        regla.onNodeWithTag("ap_ej_fraccion").performScrollTo().performClick()
        regla.onNodeWithTag("ap_calcular").performScrollTo().performClick()
        regla.waitUntil(30_000) { hayTexto("(x - 1)^") || hayTexto("/(x - 1)") }
        regla.onNodeWithTag("tarjeta_resultado_ap").performScrollTo().assertIsDisplayed()
    }
}
