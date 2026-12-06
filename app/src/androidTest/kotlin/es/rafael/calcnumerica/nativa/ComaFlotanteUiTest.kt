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

/** El laboratorio de coma flotante en la interfaz real (fase 21D): las cuatro demostraciones y guardar en una variable. */
@RunWith(AndroidJUnit4::class)
class ComaFlotanteUiTest {
    private val regla = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val cadena: RuleChain = RuleChain.outerRule(SesionLimpia()).around(regla)

    private fun existe(etiqueta: String) = regla.onAllNodesWithTag(etiqueta, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun texto(etiqueta: String): String =
        regla.onNodeWithTag(etiqueta, useUnmergedTree = true).fetchSemanticsNode().config.getOrElse(SemanticsProperties.Text) { emptyList() }.joinToString { it.text }

    private fun abrir() {
        regla.onNodeWithTag("boton_modulos").performClick()
        regla.onNodeWithTag("modulo_coma_flotante").performScrollTo().performClick()
        regla.onNodeWithTag("pantalla_coma_flotante").assertIsDisplayed()
    }

    /** Una demostración, que ahora es un ejemplo de la línea común: lo rellena y se calcula. */
    private fun demo(nombre: String, espera: String) {
        regla.tocarEjemplo("cf_demo_$nombre")
        regla.enFormulario("cf_calcular").performScrollTo().performClick()
        regla.waitUntil(60_000) { existe(espera) }
    }

    @Test
    fun lasCuatroDemostraciones() {
        abrir()
        demo("decimal", "cf_distancia")
        assertEquals("0x3FD3333333333334", texto("cf_x_hex"))
        assertTrue(texto("cf_distancia"), texto("cf_distancia").endsWith("1"))
        demo("subnormales", "cf_x_clase")
        assertTrue(texto("cf_x_clase"), texto("cf_x_clase").startsWith("Subnormal"))
        demo("cancelacion", "cf_kappa")
        assertTrue(existe("cf_grafica"))
        assertTrue(texto("cf_f1_valor"), texto("cf_f1_valor").startsWith("f1 = 0.0"))
        demo("suma", "cf_sumas")
        assertTrue(texto("cf_ingenua"), "100000.00000133288" in texto("cf_ingenua"))
        assertTrue(texto("cf_neumaier"), "100000.0 " in texto("cf_neumaier"))
    }

    @Test
    fun losBitsEnHexadecimalYGuardarElNumero() {
        abrir()
        regla.enFormulario("cf_x").performScrollTo().performTextReplacement("0x3FB999999999999A")
        regla.enFormulario("cf_y").performScrollTo().performTextReplacement("")
        regla.onNodeWithTag("cabecera_calcular").performClick()
        regla.waitUntil(30_000) { existe("cf_x_decimal") }
        assertEquals("0.1000000000000000055511151231257827021181583404541015625", texto("cf_x_decimal"))
        regla.enFormulario("boton_guardar_cf").performScrollTo().performClick()
        regla.onNodeWithTag("campo_nombre_variable").performTextReplacement("decima")
        regla.onNodeWithTag("boton_guardar_confirmar").performClick()
        val sesion = ApplicationProvider.getApplicationContext<CalculadoraApp>().sesion
        regla.waitUntil(5_000) { sesion.interprete.valorDe("decima") != null }
        assertEquals(0.1, (sesion.interprete.valorDe("decima") as Valor.Escalar).valor, 0.0)
    }
}
