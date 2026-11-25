package es.rafael.calcnumerica.nativa

import androidx.compose.ui.test.assertIsDisplayed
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

/** «Ecuaciones integrales» (fase 27D) en la interfaz real: Fredholm con u = 3x/2 y los valores característicos del núcleo de Green. */
@RunWith(AndroidJUnit4::class)
class EcIntegralUiTest {
    private val regla = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val cadena: RuleChain = RuleChain.outerRule(SesionLimpia()).around(regla)

    private val sesion get() = ApplicationProvider.getApplicationContext<CalculadoraApp>().sesion

    private fun hayTexto(t: String) = regla.onAllNodesWithText(t, substring = true).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun resuelveFredholmYDaLosValoresDelNucleoDeGreen() {
        runBlocking { sesion.cambiarNivel(Nivel.AVANZADO) }
        regla.onNodeWithTag("boton_modulos").performClick()
        regla.onNodeWithTag("modulo_ec_integral").performScrollTo().performClick()
        regla.onNodeWithTag("pantalla_ec_integral").assertIsDisplayed()
        regla.onNodeWithTag("ei_calcular").performScrollTo().performClick()
        regla.waitUntil(30_000) { hayTexto("1,5") }
        regla.onNodeWithTag("ei_grafica").performScrollTo().assertIsDisplayed()
        regla.onNodeWithTag("seccion_ejemplos").performScrollTo().performClick()
        regla.onNodeWithTag("ei_ej_green").performScrollTo().performClick()
        regla.onNodeWithTag("ei_calcular").performScrollTo().performClick()
        regla.waitUntil(60_000) { hayTexto("λ1 = 9,86") }
        regla.onNodeWithTag("ei_valores").performScrollTo().assertIsDisplayed()
        regla.onNodeWithTag("tarjeta_resultado_ei").performScrollTo().assertIsDisplayed()
    }
}
