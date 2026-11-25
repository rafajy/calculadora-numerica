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

/** «Multivariante» (fase 27E) en la interfaz real: PCA con su biplot y la superficie de Delaunay en 3D. */
@RunWith(AndroidJUnit4::class)
class MultivarianteUiTest {
    private val regla = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val cadena: RuleChain = RuleChain.outerRule(SesionLimpia()).around(regla)

    private val sesion get() = ApplicationProvider.getApplicationContext<CalculadoraApp>().sesion

    private fun hayTexto(t: String) = regla.onAllNodesWithText(t, substring = true).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun pcaConBiplotYSuperficieDeDelaunay() {
        runBlocking { sesion.cambiarNivel(Nivel.AVANZADO) }
        regla.onNodeWithTag("boton_modulos").performClick()
        regla.onNodeWithTag("modulo_multivariante").performScrollTo().performClick()
        regla.onNodeWithTag("pantalla_multivariante").assertIsDisplayed()
        regla.onNodeWithTag("mv_calcular").performScrollTo().performClick()
        regla.waitUntil(30_000) { hayTexto("CP1:") }
        regla.onNodeWithTag("mv_grafica").performScrollTo().assertIsDisplayed()
        regla.onNodeWithTag("seccion_ejemplos").performScrollTo().performClick()
        regla.onNodeWithTag("mv_ej_delaunay").performScrollTo().performClick()
        regla.onNodeWithTag("mv_calcular").performScrollTo().performClick()
        regla.waitUntil(30_000) { hayTexto("triángulos") }
        regla.onNodeWithTag("mv_superficie").performScrollTo().assertIsDisplayed()
        regla.onNodeWithTag("tarjeta_resultado_mv").performScrollTo().assertIsDisplayed()
    }
}
