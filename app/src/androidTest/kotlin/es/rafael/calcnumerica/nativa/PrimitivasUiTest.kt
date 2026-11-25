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

/** «Primitivas» (fase 27B) en la interfaz real: ∫x·eˣ con su integral definida y e^(x²) «no encontrada». */
@RunWith(AndroidJUnit4::class)
class PrimitivasUiTest {
    private val regla = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val cadena: RuleChain = RuleChain.outerRule(SesionLimpia()).around(regla)

    private val sesion get() = ApplicationProvider.getApplicationContext<CalculadoraApp>().sesion

    private fun hayTexto(t: String) = regla.onAllNodesWithText(t, substring = true).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun integraXporExpYDiceNoEncontradaConExpDeXcuadrado() {
        runBlocking { sesion.cambiarNivel(Nivel.AVANZADO) }
        regla.onNodeWithTag("boton_modulos").performClick()
        regla.onNodeWithTag("modulo_primitivas").performScrollTo().performClick()
        regla.onNodeWithTag("pantalla_primitivas").assertIsDisplayed()
        regla.onNodeWithTag("pr_calcular").performScrollTo().performClick()
        regla.waitUntil(30_000) { hayTexto("(Barrow") }
        regla.onNodeWithTag("pr_primitiva").performScrollTo().assertIsDisplayed()
        regla.onNodeWithTag("pr_grafica").performScrollTo().assertIsDisplayed()
        regla.onNodeWithTag("seccion_ejemplos").performScrollTo().performClick()
        regla.onNodeWithTag("pr_ej_no_elemental").performScrollTo().performClick()
        regla.onNodeWithTag("pr_calcular").performScrollTo().performClick()
        regla.waitUntil(30_000) { hayTexto("no encontrada") }
        regla.onNodeWithTag("tarjeta_resultado_pr").performScrollTo().assertIsDisplayed()
    }
}
