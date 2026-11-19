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

/** El módulo «Schrödinger 1D» (fase 23C) en la interfaz real: el oscilador por omisión da 0,5 y 1,5, y la gráfica cambia a |ψ|². */
@RunWith(AndroidJUnit4::class)
class SchrodingerUiTest {
    private val regla = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val cadena: RuleChain = RuleChain.outerRule(SesionLimpia()).around(regla)

    private val sesion get() = ApplicationProvider.getApplicationContext<CalculadoraApp>().sesion

    private fun existe(etiqueta: String) = regla.onAllNodesWithTag(etiqueta, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun elOsciladorDaMedioYTresMediosYLaGraficaPasaADensidad() {
        runBlocking { sesion.cambiarNivel(Nivel.AVANZADO) }
        regla.onNodeWithTag("boton_modulos").performClick()
        regla.onNodeWithTag("modulo_schrodinger").performScrollTo().performClick()
        regla.onNodeWithTag("pantalla_schrodinger").assertIsDisplayed()
        regla.onNodeWithTag("sch_calcular").performScrollTo().performClick()
        regla.waitUntil(30_000) { existe("esp_tabla") || existe("sch_error_entrada") }
        regla.onNodeWithTag("esp_fila_2").performScrollTo()
        // E₀ = 0,5 y E₁ = 1,5 con un error de malla de ~1e-5 (N = 800 en [−8, 8]): 0,49999… o 0,50000…
        fun hay(t: String) = regla.onAllNodesWithText(t, substring = true).fetchSemanticsNodes().isNotEmpty()
        assertTrue(hay("0,4999") || hay("0,5000"))
        assertTrue(hay("1,499") || hay("1,500"))
        regla.onNodeWithTag("sch_ver_densidad").performScrollTo().performClick()
        regla.onNodeWithTag("sch_grafica").performScrollTo().assertIsDisplayed()
    }
}
