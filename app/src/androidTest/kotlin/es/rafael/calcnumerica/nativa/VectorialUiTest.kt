package es.rafael.calcnumerica.nativa

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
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

/** El módulo «Cálculo vectorial» (fase 25B) en la interfaz real: el trabajo de (−y, x) en la circunferencia y Gauss en la bola. */
@RunWith(AndroidJUnit4::class)
class VectorialUiTest {
    private val regla = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val cadena: RuleChain = RuleChain.outerRule(SesionLimpia()).around(regla)

    private val sesion get() = ApplicationProvider.getApplicationContext<CalculadoraApp>().sesion

    private fun existe(etiqueta: String) = regla.onAllNodesWithTag(etiqueta, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    /**
     * Gauss en la bola (integral triple) tarda en el emulador entre 15 y más de 30 s: con el límite de siempre (30 s) a veces se cortaba
     * y la prueba fallaba sin que nada estuviera mal. La prueba comprueba la interfaz y el valor, no la rapidez: se le dan 120 s.
     */
    @Test
    fun elTrabajoEnLaCircunferenciaYGaussEnLaBola() {
        runBlocking { sesion.cambiarNivel(Nivel.INTERMEDIO) }
        runBlocking { sesion.cambiarAjustes { it.copy(tiempoMaximoS = 120) } }
        regla.onNodeWithTag("boton_modulos").performClick()
        regla.onNodeWithTag("modulo_vectorial").performScrollTo().performClick()
        regla.onNodeWithTag("pantalla_vectorial").assertIsDisplayed()
        regla.enFormulario("cv_calcular").performScrollTo().performClick()
        regla.waitUntil(60_000) { existe("tarjeta_resultado_cv") || existe("cv_error_entrada") }
        regla.enFormulario("cv_grafica").performScrollTo().assertIsDisplayed()
        assertTrue(regla.onAllNodesWithText("6,28318530", substring = true).fetchSemanticsNodes().isNotEmpty())
        // fase 25I: copiar el resultado como LaTeX y como Markdown
        regla.onNodeWithTag("boton_copiar_cv").performScrollTo().performClick()
        regla.onNodeWithTag("boton_latex_cv").performClick()
        regla.onNodeWithTag("copiado_cv").performScrollTo().assertIsDisplayed()
        regla.onNodeWithTag("boton_copiar_cv").performScrollTo().performClick()
        regla.onNodeWithTag("boton_markdown_cv").performClick()
        regla.onNodeWithTag("copiado_cv").assertTextEquals("Copiado como Markdown (con todas las cifras)")
        regla.onNodeWithTag("seccion_ejemplos").performScrollTo().performClick()
        regla.enFormulario("cv_ej_gauss").performScrollTo().performClick()
        regla.enFormulario("cv_lim3_b").performScrollTo().assertIsDisplayed()
        regla.enFormulario("cv_calcular").performScrollTo().performClick()
        regla.waitUntil(150_000) { regla.onAllNodesWithText("Gauss: frontera = 12,5663706", substring = true).fetchSemanticsNodes().isNotEmpty() }
        regla.enFormulario("cv_teorema").performScrollTo().assertIsDisplayed()
        assertTrue(regla.onAllNodesWithText("Gauss: frontera = 12,5663706", substring = true).fetchSemanticsNodes().isNotEmpty())
    }
}
