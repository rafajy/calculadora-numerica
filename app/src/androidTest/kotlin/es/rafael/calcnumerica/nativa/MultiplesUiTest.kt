package es.rafael.calcnumerica.nativa

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

/** El módulo «Integrales múltiples» (fase 12A) en la interfaz real. */
@RunWith(AndroidJUnit4::class)
class MultiplesUiTest {
    private val regla = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val cadena: RuleChain = RuleChain.outerRule(SesionLimpia()).around(regla)

    private fun existe(etiqueta: String) = regla.onAllNodesWithTag(etiqueta, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun abrir() {
        regla.onNodeWithTag("boton_modulos").performClick()
        regla.onNodeWithTag("modulo_integrales_multiples").performScrollTo().performClick()
        regla.onNodeWithTag("pantalla_multiples").assertIsDisplayed()
    }

    private fun integrar(): Double {
        regla.onNodeWithTag("mu_calcular").performScrollTo().performClick()
        regla.waitUntil(60_000) { existe("tarjeta_resultado_mu") || existe("mu_error_entrada") }
        regla.onNodeWithTag("texto_valor_mu", useUnmergedTree = true).performScrollTo()
        val t = regla.onNodeWithTag("texto_valor_mu", useUnmergedTree = true).fetchSemanticsNode().config[SemanticsProperties.Text].joinToString("") { it.text }
        return t.substringAfterLast(": ").replace(',', '.').toDouble()
    }

    @Test
    fun laBolaEnEsfericasYLaTripleConLimitesVariables() {
        abrir()
        regla.onNodeWithTag("mu_ej_bola").performScrollTo().performClick()
        assertTrue(existe("mu_inf_2") && existe("mu_jacobiano"))
        assertEquals(4 * Math.PI / 3, integrar(), 1e-9)
        regla.onNodeWithTag("mu_mallas").performScrollTo().assertIsDisplayed()
        regla.onNodeWithTag("mu_ej_piramide").performScrollTo().performClick()
        assertEquals(1.0 / 6, integrar(), 1e-12)
    }

    @Test
    fun elDiscoEnPolaresConUnIntegrandoEnXYYLaDobleEnCartesianas() {
        abrir()
        regla.onNodeWithTag("mu_ej_disco").performScrollTo().performClick()
        assertTrue(!existe("mu_inf_2"))
        regla.onNodeWithTag("mu_integrando").performScrollTo().performTextReplacement("x^2 + y^2")
        assertEquals(Math.PI / 2, integrar(), 1e-9)
        regla.onNodeWithTag("mu_ej_xy").performScrollTo().performClick()
        assertEquals(0.25, integrar(), 1e-14)
    }

    @Test
    fun laBolaPorMonteCarloYPorHalton() {
        // fase 19F: el método «Monte Carlo» con su N, su semilla y los puntos de Halton
        abrir()
        regla.onNodeWithTag("mu_ej_bola").performScrollTo().performClick()
        regla.onNodeWithTag("mu_metodo_monte_carlo").performScrollTo().performClick()
        assertTrue(existe("mu_muestras") && existe("mu_semilla") && !existe("mu_puntos_5"))
        regla.onNodeWithTag("mu_muestras").performScrollTo().performTextReplacement("20000")
        assertEquals(4 * Math.PI / 3, integrar(), 0.05)
        regla.onNodeWithTag("mu_mallas").performScrollTo().assertIsDisplayed()
        regla.onNodeWithTag("mu_mc_halton").performScrollTo().performClick()
        assertTrue(existe("mu_semilla_motivo"))
        assertEquals(4 * Math.PI / 3, integrar(), 5e-3)
        // vuelta a Gauss-Legendre
        regla.onNodeWithTag("mu_metodo_gauss").performScrollTo().performClick()
        assertEquals(4 * Math.PI / 3, integrar(), 1e-9)
    }
}
