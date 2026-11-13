package es.rafael.calcnumerica.nativa

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

/** El módulo Aproximación de funciones en la interfaz real (fase 17E). */
@RunWith(AndroidJUnit4::class)
class AproximacionUiTest {
    private val regla = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val cadena: RuleChain = RuleChain.outerRule(SesionLimpia()).around(regla)

    private val sesion get() = ApplicationProvider.getApplicationContext<CalculadoraApp>().sesion

    private fun existe(etiqueta: String) = regla.onAllNodesWithTag(etiqueta, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun abrir() {
        regla.onNodeWithTag("boton_modulos").performClick()
        regla.onNodeWithTag("modulo_aproximacion").performScrollTo().performClick()
        regla.onNodeWithTag("pantalla_aproximacion").assertIsDisplayed()
    }

    private fun calcular() {
        regla.onNodeWithTag("cabecera_calcular").performClick()
        regla.waitUntil(30_000) { existe("tarjeta_resultado_ap") || existe("ap_error_entrada") }
    }

    @Test
    fun taylorDeExpConSuFormulaSuErrorYGuardadoComoFuncion() {
        abrir()
        regla.onNodeWithTag("ap_ejemplo").performScrollTo().performClick()
        calcular()
        regla.onNodeWithTag("ap_formula").performScrollTo().assertTextContains("T(x) = ", substring = true)
        regla.onNodeWithTag("ap_error_maximo").performScrollTo().assertIsDisplayed()
        regla.onNodeWithTag("ap_grafica_comparacion").performScrollTo().assertIsDisplayed()
        regla.onNodeWithTag("ap_guardar_funcion").performScrollTo().performClick()
        regla.onNodeWithTag("campo_nombre_variable").performTextReplacement("t6")
        regla.onNodeWithTag("boton_guardar_confirmar").performClick()
        regla.waitUntil(10_000) { sesion.interprete.contexto.esDefinidoPublico("t6") }
        val v = ((sesion.interprete.ejecutar("t6(0.1)") as Resultado.Exito).valor as Valor.Escalar).valor
        assertEquals(Math.exp(0.1), v, 1e-9)
    }

    @Test
    fun chebyshevAdaptativoYTaylorRechazaAbs() {
        abrir()
        regla.onNodeWithTag("ap_metodo_chebyshev").performScrollTo().performClick()
        assertTrue("Chebyshev no pide centro", !existe("ap_centro"))
        regla.onNodeWithTag("ap_ejemplo").performScrollTo().performClick()
        calcular()
        regla.onNodeWithTag("ap_formula").performScrollTo().assertTextContains("grado", substring = true)
        // Taylor con abs: error claro
        regla.onNodeWithTag("ap_metodo_taylor").performScrollTo().performClick()
        regla.onNodeWithTag("ap_funcion").performScrollTo().performTextReplacement("abs(x)")
        regla.onNodeWithTag("ap_grado").performScrollTo().performTextReplacement("4") // el ejemplo de Chebyshev lo dejó vacío (automático)
        regla.onNodeWithTag("cabecera_calcular").performClick()
        regla.waitUntil(30_000) { existe("texto_error_ap") } // (la tarjeta anterior podía seguir un instante)
        regla.onNodeWithTag("texto_error_ap").performScrollTo().assertTextContains("analítica", substring = true)
    }
}
