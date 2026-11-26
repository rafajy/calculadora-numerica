package es.rafael.calcnumerica.nativa

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import es.rafael.calcnumerica.core.common.Valor
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

/** El módulo Polinomios en la interfaz real (fase 17B). */
@RunWith(AndroidJUnit4::class)
class PolinomiosUiTest {
    private val regla = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val cadena: RuleChain = RuleChain.outerRule(SesionLimpia()).around(regla)

    private val sesion get() = ApplicationProvider.getApplicationContext<CalculadoraApp>().sesion

    private fun existe(etiqueta: String) = regla.onAllNodesWithTag(etiqueta, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun abrir() {
        regla.onNodeWithTag("boton_modulos").performClick()
        regla.onNodeWithTag("modulo_polinomios").performScrollTo().performClick()
        regla.onNodeWithTag("pantalla_polinomios").assertIsDisplayed()
    }

    private fun calcular() {
        regla.onNodeWithTag("cabecera_calcular").performClick()
        regla.waitUntil(30_000) { existe("tarjeta_resultado_pl") || existe("pl_error_entrada") }
    }

    @Test
    fun lasRaicesDelEjemploSalenConSuTablaYSusGraficas() {
        abrir()
        regla.enFormulario("pl_ejemplo").performScrollTo().performClick()
        calcular()
        regla.onNodeWithTag("estado_resultado_pl").assertIsDisplayed() // la pantalla baja sola al resultado
        regla.onNodeWithTag("texto_valor_pl").performScrollTo().assertTextContains("3", substring = true)
        regla.enFormulario("rz_tabla_traza").performScrollTo().assertIsDisplayed()
        regla.enFormulario("pl_grafica_funcion").performScrollTo().assertIsDisplayed()
        regla.enFormulario("pl_grafica_plano").performScrollTo().assertIsDisplayed()
        // se guardan en una variable y valen en la calculadora
        regla.guardarSalida("_pl", 0)
        regla.onNodeWithTag("campo_nombre_variable").performTextReplacement("r")
        regla.onNodeWithTag("boton_guardar_confirmar").performClick()
        regla.waitUntil(10_000) { sesion.interprete.contexto.esDefinidoPublico("r") }
        assertTrue(sesion.interprete.valorDe("r") is Valor.Vector)
    }

    @Test
    fun laDivisionPideQYEnsenaElCocienteComoFormula() {
        abrir()
        regla.enFormulario("pl_q").performScrollTo().assertIsNotEnabled()
        regla.enFormulario("pl_op_division").performScrollTo().performClick()
        regla.enFormulario("pl_q").performScrollTo().assertIsEnabled()
        regla.enFormulario("pl_p").performTextReplacement("1, 0, 0, -1")
        regla.enFormulario("pl_q").performTextReplacement("x")
        calcular()
        regla.enFormulario("pl_error_entrada").performScrollTo().assertTextContains("q", substring = true)
        regla.enFormulario("pl_q").performTextReplacement("[1, -1]")
        calcular()
        regla.enFormulario("pl_formula_0").performScrollTo().assertTextContains("cociente(x) = x2 + x + 1") // conIndices dibuja el ² como un 2 elevado (en el texto accesible, «x2»)
        regla.enFormulario("pl_formula_1").assertTextContains("resto(x) = 0")
    }

    @Test
    fun lasFuncionesDePolinomiosEstanEnElTecladoYEnLaCalculadora() {
        regla.onNodeWithTag("familia_polinomios").performClick()
        regla.onNodeWithTag("tecla_0_0").assertTextContains("roots")
        val r = sesion.interprete.ejecutar("polyval([1,-3,2], 4)")
        assertTrue(r is es.rafael.calcnumerica.core.common.Resultado.Exito && (r.valor as Valor.Escalar).valor == 6.0)
    }
}
