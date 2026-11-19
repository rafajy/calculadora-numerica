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

/** El módulo «Crecimiento poblacional» (fase 24C) en la interfaz real: la simulación y el ajuste de la levadura de Pearl con su mejor modelo. */
@RunWith(AndroidJUnit4::class)
class CrecimientoUiTest {
    private val regla = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val cadena: RuleChain = RuleChain.outerRule(SesionLimpia()).around(regla)

    private val sesion get() = ApplicationProvider.getApplicationContext<CalculadoraApp>().sesion

    private fun existe(etiqueta: String) = regla.onAllNodesWithTag(etiqueta, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun laSimulacionYElAjusteDeLaLevadura() {
        runBlocking { sesion.cambiarNivel(Nivel.INTERMEDIO) }
        regla.onNodeWithTag("boton_modulos").performClick()
        regla.onNodeWithTag("modulo_crecimiento").performScrollTo().performClick()
        regla.onNodeWithTag("pantalla_crecimiento").assertIsDisplayed()
        regla.onNodeWithTag("cr_calcular").performScrollTo().performClick()
        regla.waitUntil(30_000) { existe("cr_tabla_simulacion") || existe("cr_error_entrada") }
        regla.onNodeWithTag("cr_grafica_curvas").performScrollTo().assertIsDisplayed()
        regla.onNodeWithTag("seccion_ejemplos").performScrollTo().performClick()
        regla.onNodeWithTag("cr_ej_levadura").performScrollTo().performClick()
        regla.onNodeWithTag("cr_calcular").performScrollTo().performClick()
        regla.waitUntil(60_000) { existe("cr_mejor") }
        regla.onNodeWithTag("cr_tabla_comparacion").performScrollTo().assertIsDisplayed()
        regla.onNodeWithTag("cr_grafica_ajuste").performScrollTo().assertIsDisplayed()
    }
}
