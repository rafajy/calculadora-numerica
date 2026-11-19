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
import es.rafael.calcnumerica.core.common.Nivel
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

/** El módulo «Simplificación» (fase 22B) en la interfaz real: la fracción del fichero con su condición, un supuesto y «Guardar como función». */
@RunWith(AndroidJUnit4::class)
class SimplificacionUiTest {
    private val regla = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val cadena: RuleChain = RuleChain.outerRule(SesionLimpia()).around(regla)

    private val sesion get() = ApplicationProvider.getApplicationContext<CalculadoraApp>().sesion

    private fun existe(etiqueta: String) = regla.onAllNodesWithTag(etiqueta, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun simplificar() {
        regla.onNodeWithTag("sp_calcular").performScrollTo().performClick()
        regla.waitUntil(20_000) { existe("sp_despues") || existe("sp_error_entrada") }
    }

    @Test
    fun laFraccionDelFicheroDaXMas1ConSuCondicionYSeGuardaComoFuncion() {
        runBlocking { sesion.cambiarNivel(Nivel.INTERMEDIO) }
        regla.onNodeWithTag("boton_modulos").performClick()
        regla.onNodeWithTag("modulo_simplificacion").performScrollTo().performClick()
        regla.onNodeWithTag("pantalla_simplificacion").assertIsDisplayed()
        simplificar()
        regla.onNodeWithTag("sp_despues").performScrollTo().assertTextContains("x + 1")
        regla.onNodeWithTag("sp_condiciones").performScrollTo().assertTextContains("x ≠ 1", substring = true)
        // √(x²): |x| sin supuesto y x con x > 0
        regla.onNodeWithTag("sp_expresion").performTextReplacement("sqrt(x^2)")
        simplificar()
        regla.onNodeWithTag("sp_despues").performScrollTo().assertTextContains("abs(x)")
        regla.onNodeWithTag("sp_positivas").performScrollTo().performTextReplacement("x")
        simplificar()
        regla.onNodeWithTag("sp_despues").performScrollTo().assertTextContains("x")
        // guardar como función: q(x) = x
        regla.onNodeWithTag("sp_guardar_funcion").performScrollTo().performClick()
        regla.onNodeWithTag("campo_nombre_variable").performTextReplacement("q")
        regla.onNodeWithTag("boton_guardar_confirmar").performClick()
        regla.waitUntil(5_000) { sesion.interprete.ejecutar("q(3)") is Resultado.Exito }
        assertEquals(3.0, ((sesion.interprete.ejecutar("q(3)") as Resultado.Exito).valor as Valor.Escalar).valor, 0.0)
    }
}
