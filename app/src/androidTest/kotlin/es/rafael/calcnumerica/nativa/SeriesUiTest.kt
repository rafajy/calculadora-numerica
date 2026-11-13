package es.rafael.calcnumerica.nativa

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

/** El módulo Series y límites en la interfaz real (fase 17D). */
@RunWith(AndroidJUnit4::class)
class SeriesUiTest {
    private val regla = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val cadena: RuleChain = RuleChain.outerRule(SesionLimpia()).around(regla)

    private fun existe(etiqueta: String) = regla.onAllNodesWithTag(etiqueta, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun abrir() {
        regla.onNodeWithTag("boton_modulos").performClick()
        regla.onNodeWithTag("modulo_series").performScrollTo().performClick()
        regla.onNodeWithTag("pantalla_series").assertIsDisplayed()
    }

    private fun calcular() {
        regla.onNodeWithTag("cabecera_calcular").performClick()
        regla.waitUntil(30_000) { existe("tarjeta_resultado_sr") || existe("sr_error_entrada") }
    }

    @Test
    fun basileaEnAutomaticoDaPiCuadradoSextos() {
        abrir()
        regla.onNodeWithTag("sr_ejemplo").performScrollTo().performClick()
        calcular()
        regla.onNodeWithTag("texto_valor_sr").performScrollTo().assertTextContains("1,64493406", substring = true)
        regla.onNodeWithTag("sr_grafica_parciales").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun laArmonicaNoSeDaComoUnNumero() {
        abrir()
        regla.onNodeWithTag("sr_termino").performTextReplacement("1/k")
        calcular()
        regla.onNodeWithTag("estado_resultado_sr").assertTextContains("Sin resultado", substring = true)
    }

    @Test
    fun limitesYSusErrores() {
        abrir()
        regla.onNodeWithTag("sr_op_limite").performScrollTo().performClick()
        regla.onNodeWithTag("sr_ejemplo").performScrollTo().performClick()
        calcular()
        regla.onNodeWithTag("texto_valor_sr").performScrollTo().assertTextContains("1", substring = true)
        regla.onNodeWithTag("sr_grafica_limite").performScrollTo().assertIsDisplayed()
        // laterales distintos
        regla.onNodeWithTag("sr_funcion").performScrollTo().performTextReplacement("abs(x)/x")
        calcular()
        regla.onNodeWithTag("texto_error_sr").performScrollTo().assertTextContains("laterales", substring = true)
        // sumas finitas: solo pide sus campos
        regla.onNodeWithTag("sr_op_suma").performScrollTo().performClick()
        assertTrue(existe("sr_hasta") && !existe("sr_funcion"))
    }
}
