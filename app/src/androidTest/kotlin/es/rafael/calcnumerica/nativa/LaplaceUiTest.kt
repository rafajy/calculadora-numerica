package es.rafael.calcnumerica.nativa

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import es.rafael.calcnumerica.core.common.Valor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

/** El módulo Transformada de Laplace en la interfaz real (fase 19L). */
@RunWith(AndroidJUnit4::class)
class LaplaceUiTest {
    private val regla = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val cadena: RuleChain = RuleChain.outerRule(SesionLimpia()).around(regla)

    private fun existe(etiqueta: String) = regla.onAllNodesWithTag(etiqueta, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun texto(etiqueta: String): String =
        regla.onNodeWithTag(etiqueta, useUnmergedTree = true).fetchSemanticsNode().config.getOrElse(SemanticsProperties.Text) { emptyList() }.joinToString { it.text }

    private fun abrir() {
        regla.onNodeWithTag("boton_modulos").performClick()
        regla.onNodeWithTag("modulo_laplace").performScrollTo().performClick()
        regla.onNodeWithTag("pantalla_laplace").assertIsDisplayed()
    }

    private fun calcular() {
        regla.onNodeWithTag("cabecera_calcular").performClick()
        regla.waitUntil(60_000) { existe("tarjeta_resultado_lp") || existe("lp_error_entrada") }
    }

    @Test
    fun laInversaDeTalbotEnUnPuntoSeGuardaYElEjemploDaTablaYGrafica() {
        abrir()
        regla.enFormulario("lp_funcion").performScrollTo().performTextReplacement("1/(s^2+1)")
        regla.enFormulario("lp_punto").performScrollTo().performTextReplacement("1")
        calcular()
        regla.guardarSalida("_lp", 0)
        regla.onNodeWithTag("campo_nombre_variable").performTextReplacement("f1")
        regla.onNodeWithTag("boton_guardar_confirmar").performClick()
        val sesion = ApplicationProvider.getApplicationContext<CalculadoraApp>().sesion
        regla.waitUntil(5_000) { sesion.interprete.valorDe("f1") != null }
        assertEquals(Math.sin(1.0), (sesion.interprete.valorDe("f1") as Valor.Escalar).valor, 1e-10)
        // el ejemplo de Talbot: sin t en una tabla con su gráfica
        regla.enFormulario("lp_ejemplo").performScrollTo().performClick()
        calcular()
        regla.enFormulario("lp_grafica").performScrollTo().assertIsDisplayed()
        assertTrue(existe("tarjeta_resultado_lp"))
        // t ≤ 0 se señala en el campo
        regla.enFormulario("lp_modo_punto").performScrollTo().performClick()
        regla.enFormulario("lp_punto").performScrollTo().performTextReplacement("0")
        calcular()
        assertTrue(texto("lp_error_entrada"), "mayor que 0" in texto("lp_error_entrada"))
    }

    @Test
    fun elEscalonRetardadoAvisaYLaDirectaDaSuTabla() {
        abrir()
        regla.enFormulario("lp_funcion").performScrollTo().performTextReplacement("exp(-s)/s")
        regla.enFormulario("lp_modo_tabla").performScrollTo().performClick()
        regla.enFormulario("lp_desde").performScrollTo().performTextReplacement("0.25")
        regla.enFormulario("lp_hasta").performScrollTo().performTextReplacement("3")
        regla.enFormulario("lp_puntos").performScrollTo().performTextReplacement("12")
        calcular()
        regla.onNode(hasText("salto", substring = true) and hasAnyAncestor(hasTestTag("aviso_lp_0")), useUnmergedTree = true).assertExists()
        regla.enFormulario("lp_grafica").performScrollTo().assertIsDisplayed()
        // la directa con su ejemplo
        regla.enFormulario("lp_op_directa").performScrollTo().performClick()
        regla.enFormulario("lp_ejemplo").performScrollTo().performClick()
        calcular()
        regla.enFormulario("lp_grafica").performScrollTo().assertIsDisplayed()
        assertTrue(existe("tarjeta_resultado_lp"))
    }
}
