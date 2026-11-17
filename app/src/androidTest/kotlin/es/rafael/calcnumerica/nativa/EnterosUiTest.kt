package es.rafael.calcnumerica.nativa

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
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

/** El módulo «Números enteros» en la interfaz real (fase 21C). */
@RunWith(AndroidJUnit4::class)
class EnterosUiTest {
    private val regla = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val cadena: RuleChain = RuleChain.outerRule(SesionLimpia()).around(regla)

    private fun existe(etiqueta: String) = regla.onAllNodesWithTag(etiqueta, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun texto(etiqueta: String): String =
        regla.onNodeWithTag(etiqueta, useUnmergedTree = true).fetchSemanticsNode().config.getOrElse(SemanticsProperties.Text) { emptyList() }.joinToString { it.text }

    private fun abrir() {
        regla.onNodeWithTag("boton_modulos").performClick()
        regla.onNodeWithTag("modulo_enteros").performScrollTo().performClick()
        regla.onNodeWithTag("pantalla_enteros").assertIsDisplayed()
    }

    private fun calcular(espera: String) {
        regla.onNodeWithTag("cabecera_calcular").performClick()
        regla.waitUntil(60_000) { existe(espera) || existe("ne_error_entrada") }
    }

    @Test
    fun factorizaPasoAPasoYGuardaLaMatrizDeFactores() {
        abrir()
        regla.onNodeWithTag("ne_n").performScrollTo().performTextReplacement("2^67 - 1")
        calcular("ne_factores")
        assertEquals("147573952589676412927 = 193707721 · 761838257287", texto("ne_factores"))
        assertTrue(existe("ne_paso_0"))
        regla.onNodeWithTag("ne_guardar").performScrollTo().performClick()
        regla.onNodeWithTag("campo_nombre_variable").performTextReplacement("F67")
        regla.onNodeWithTag("boton_guardar_confirmar").performClick()
        val sesion = ApplicationProvider.getApplicationContext<CalculadoraApp>().sesion
        regla.waitUntil(5_000) { sesion.interprete.valorDe("F67") != null }
        val m = sesion.interprete.valorDe("F67") as Valor.Matriz
        assertEquals(193707721.0, m[0, 0], 0.0)
        assertEquals(761838257287.0, m[1, 0], 0.0)
        // un error se señala en su campo, con el carácter
        regla.onNodeWithTag("ne_n").performScrollTo().performTextReplacement("12 + x")
        calcular("ne_factores_no")
        assertTrue(texto("ne_error_entrada"), "carácter 6" in texto("ne_error_entrada"))
    }

    @Test
    fun euclidesFraccionContinuaYBases() {
        abrir()
        regla.onNodeWithTag("ne_op_euclides").performScrollTo().performClick()
        regla.onNodeWithTag("ne_ejemplo").performScrollTo().performClick()
        calcular("ne_mcd")
        assertEquals("mcd(240, 46) = 2", texto("ne_mcd"))
        assertEquals("240·(-9) + 46·(47) = 2", texto("ne_bezout"))
        regla.onNodeWithTag("ne_op_fraccion").performScrollTo().performClick()
        regla.onNodeWithTag("ne_x").performScrollTo().performTextReplacement("355/113")
        calcular("ne_fraccion")
        assertEquals("[3; 7, 16]", texto("ne_fraccion"))
        assertTrue(existe("ne_completa"))
        regla.onNodeWithTag("ne_op_bases").performScrollTo().performClick()
        regla.onNodeWithTag("ne_numero").performScrollTo().performTextReplacement("ff")
        regla.onNodeWithTag("ne_de_base").performScrollTo().performTextReplacement("16")
        regla.onNodeWithTag("ne_a_base").performScrollTo().performTextReplacement("2")
        calcular("ne_en_base")
        assertEquals("En base 2: 11111111", texto("ne_en_base"))
    }
}
