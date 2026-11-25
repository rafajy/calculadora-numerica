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

/** «Asignación y transporte» (fase 27F) en la interfaz real: el húngaro 4×4 (140) y el transporte de Powerco (1020). */
@RunWith(AndroidJUnit4::class)
class CombinatoriaUiTest {
    private val regla = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val cadena: RuleChain = RuleChain.outerRule(SesionLimpia()).around(regla)

    private val sesion get() = ApplicationProvider.getApplicationContext<CalculadoraApp>().sesion

    private fun hayTexto(t: String) = regla.onAllNodesWithText(t, substring = true).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun asignacionYTransporte() {
        runBlocking { sesion.cambiarNivel(Nivel.AVANZADO) }
        regla.onNodeWithTag("boton_modulos").performClick()
        regla.onNodeWithTag("modulo_combinatoria").performScrollTo().performClick()
        regla.onNodeWithTag("pantalla_combinatoria").assertIsDisplayed()
        regla.onNodeWithTag("cb_calcular").performScrollTo().performClick()
        regla.waitUntil(30_000) { hayTexto("Coste total: 140") }
        regla.onNodeWithTag("cb_asignacion").performScrollTo().assertIsDisplayed()
        regla.onNodeWithTag("seccion_ejemplos").performScrollTo().performClick()
        regla.onNodeWithTag("cb_ej_transporte").performScrollTo().performClick()
        regla.onNodeWithTag("cb_calcular").performScrollTo().performClick()
        regla.waitUntil(30_000) { hayTexto("Coste total: 1020") }
        regla.onNodeWithTag("cb_transporte").performScrollTo().assertIsDisplayed()
        regla.onNodeWithTag("tarjeta_resultado_cb").performScrollTo().assertIsDisplayed()
    }
}
