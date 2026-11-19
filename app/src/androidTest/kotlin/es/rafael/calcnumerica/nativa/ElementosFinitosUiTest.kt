package es.rafael.calcnumerica.nativa

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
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

/** El módulo «Elementos finitos» (fases 23G y 23H) en la interfaz real: Poisson con su tabla de convergencia y la malla del ejemplo con su calidad. */
@RunWith(AndroidJUnit4::class)
class ElementosFinitosUiTest {
    private val regla = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val cadena: RuleChain = RuleChain.outerRule(SesionLimpia()).around(regla)

    private val sesion get() = ApplicationProvider.getApplicationContext<CalculadoraApp>().sesion

    private fun existe(etiqueta: String) = regla.onAllNodesWithTag(etiqueta, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun poissonDaSuConvergenciaYLaMallaSuCalidad() {
        runBlocking { sesion.cambiarNivel(Nivel.AVANZADO) }
        regla.onNodeWithTag("boton_modulos").performClick()
        regla.onNodeWithTag("modulo_elementos_finitos").performScrollTo().performClick()
        regla.onNodeWithTag("pantalla_elementos_finitos").assertIsDisplayed()
        regla.onNodeWithTag("ef_calcular").performScrollTo().performClick()
        regla.waitUntil(60_000) { existe("ef_tabla_convergencia") || existe("ef_error_entrada") }
        regla.onNodeWithTag("ef_tabla_convergencia").performScrollTo().assertIsDisplayed()
        regla.onNodeWithTag("ef_grafica").performScrollTo().assertIsDisplayed()
        regla.onNodeWithTag("seccion_ejemplos").performScrollTo().performClick()
        regla.onNodeWithTag("ef_ej_malla").performScrollTo().performClick()
        regla.onNodeWithTag("ef_calcular").performScrollTo().performClick()
        regla.waitUntil(60_000) { existe("ef_grafica_calidad") }
        regla.onNodeWithTag("ef_histograma").performScrollTo().assertIsDisplayed()
    }
}
