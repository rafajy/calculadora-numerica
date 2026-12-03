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
import androidx.test.ext.junit.runners.AndroidJUnit4
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.nativa.ui.raices.ModoLab
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

/** El laboratorio de raíces en la interfaz real (fase 3B). */
@RunWith(AndroidJUnit4::class)
class LaboratorioUiTest {
    private val regla = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val cadena: RuleChain = RuleChain.outerRule(SesionLimpia()).around(regla)

    private fun existe(etiqueta: String) = regla.onAllNodesWithTag(etiqueta, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun abrirLaboratorio() {
        regla.onNodeWithTag("boton_modulos").performClick()
        regla.onNodeWithTag("modulo_laboratorios").performScrollTo().performClick()
        regla.onNodeWithTag("pantalla_laboratorio").assertIsDisplayed()
    }

    private fun modo(m: ModoLab) {
        regla.enFormulario("lab_modo").performScrollTo().performClick()
        regla.enFormulario("lab_modo_${m.name.lowercase()}").performClick()
    }

    private fun calcular() {
        regla.enFormulario("lab_calcular").performScrollTo().performClick()
        regla.waitUntil(60_000) { existe("tarjeta_resultado_lab") || existe("lab_error_entrada") }
    }

    private fun ejemplo() {
        regla.tocarEjemplo("lab_ejemplo")
    }

    @Test
    fun compararMetodosMuestraLaTablaConLosNueveMetodosYLaGrafica() {
        abrirLaboratorio()
        ejemplo()
        calcular()
        regla.onNodeWithTag("cmp_tabla").performScrollTo().assertIsDisplayed()
        for (m in listOf(MetodoId.BISECCION, MetodoId.ILLINOIS, MetodoId.BRENT, MetodoId.TOMS748, MetodoId.SECANTE, MetodoId.NEWTON_NUMERICO, MetodoId.HALLEY, MetodoId.NEWTON_MODIFICADO, MetodoId.RAICES_AUTOMATICO)) {
            regla.onNodeWithTag("cmp_fila_${m.name.lowercase()}", useUnmergedTree = true).assertExists()
        }
        regla.onNodeWithTag("cmp_leyenda").performScrollTo().assertIsDisplayed()
        regla.enFormulario("lab_grafica_convergencia").performScrollTo().assertIsDisplayed()
        regla.onNodeWithTag("texto_valor_lab").performScrollTo().assertTextContains("2,0945514815", substring = true)
    }

    @Test
    fun regionesDeAtraccionMuestraLasTresRaicesYSuGrafica() {
        abrirLaboratorio()
        modo(ModoLab.REGIONES)
        ejemplo()
        calcular()
        regla.enFormulario("lab_tabla_regiones").performScrollTo().assertIsDisplayed()
        for (k in 0..2) regla.onNodeWithTag("lab_region_$k", useUnmergedTree = true).assertExists()
        regla.enFormulario("lab_grafica_regiones").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun sensibilidadMuestraLaTablaYLasDosGraficas() {
        abrirLaboratorio()
        modo(ModoLab.SENSIBILIDAD)
        ejemplo()
        calcular()
        regla.enFormulario("rz_tabla_traza").performScrollTo().assertIsDisplayed()
        regla.enFormulario("lab_grafica_raiz").performScrollTo().assertIsDisplayed()
        regla.enFormulario("lab_grafica_condicion").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun cadaModoMuestraSusCamposYLaDerivadaSoloSeUsaConNewton() {
        abrirLaboratorio()
        regla.enFormulario("lab_a").assertExists()
        assertEquals(false, existe("lab_puntos"))
        modo(ModoLab.REGIONES)
        regla.enFormulario("lab_puntos").performScrollTo().assertIsDisplayed()
        regla.enFormulario("lab_derivada").performScrollTo().assertIsNotEnabled()
        regla.enFormulario("lab_derivada_motivo").performScrollTo().assertIsDisplayed()
        regla.enFormulario("lab_metodo").performScrollTo().performClick()
        regla.enFormulario("lab_metodo_newton").performClick()
        regla.enFormulario("lab_derivada").performScrollTo().assertIsEnabled()
        modo(ModoLab.SENSIBILIDAD)
        regla.enFormulario("lab_parametro").performScrollTo().assertIsDisplayed()
        regla.enFormulario("lab_desde").assertExists()
        regla.enFormulario("lab_pasos").assertExists()
    }

    @Test
    fun unCampoQueFaltaSeSenalaSinCalcular() {
        abrirLaboratorio()
        calcular()
        regla.enFormulario("lab_error_entrada").performScrollTo().assertTextContains("sin escribir", substring = true) // auditoría BUG-009
        assertEquals(false, existe("tarjeta_resultado_lab"))
    }

    @Test
    fun siNingunMetodoEncuentraRaizSeDiceYNoSeInventaNada() {
        abrirLaboratorio()
        regla.enFormulario("lab_funcion").performTextReplacement("x^2+1")
        regla.enFormulario("lab_a").performTextReplacement("-1")
        regla.enFormulario("lab_b").performTextReplacement("1")
        calcular()
        regla.onNodeWithTag("texto_error_lab").performScrollTo().assertTextContains("ningún método", substring = true)
        assertEquals(false, existe("cmp_tabla"))
    }

    @Test
    fun trasCalcularElFormularioSigueVisibleNoLoTapaElGrafico() {
        assumeTrue(PUEDE_CAPTURAR)
        abrirLaboratorio()
        ejemplo()
        calcular()
        regla.enFormulario("lab_funcion").performScrollTo()
        assertTrue("el campo f(x) quedó tapado", regla.onNodeWithTag("lab_funcion").coloresVisibles() > 2)
    }
}
