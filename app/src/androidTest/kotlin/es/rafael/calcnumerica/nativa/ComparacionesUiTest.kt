package es.rafael.calcnumerica.nativa

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

/** El módulo «Comparaciones y laboratorio» (fase 13B) en la interfaz real. */
@RunWith(AndroidJUnit4::class)
class ComparacionesUiTest {
    private val regla = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val cadena: RuleChain = RuleChain.outerRule(SesionLimpia()).around(regla)

    private fun existe(etiqueta: String) = regla.onAllNodesWithTag(etiqueta, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun abrir() {
        regla.onNodeWithTag("boton_modulos").performClick()
        regla.onNodeWithTag("modulo_comparaciones").performScrollTo().performClick()
        regla.onNodeWithTag("pantalla_comparaciones").assertIsDisplayed()
    }

    private fun calcular() {
        regla.enFormulario("cp_calcular").performScrollTo().performClick()
        regla.waitUntil(60_000) { existe("tarjeta_resultado_cp") || existe("cp_error_entrada") }
    }

    @Test
    fun compararRaicesMuestraLaTablaYSePuedeExportar() {
        abrir()
        calcular() // el ejemplo inicial: x³ − 2x − 5 en [2, 3]
        regla.onNodeWithTag("cmp_fila_brent").performScrollTo().assertIsDisplayed()
        regla.onNodeWithTag("cmp_fila_biseccion").performScrollTo().assertIsDisplayed()
        regla.onNodeWithTag("boton_csv_comparacion").performScrollTo().performClick()
        regla.onNodeWithTag("dialogo_exportar_csv").assertIsDisplayed()
        regla.onNodeWithTag("csvx_cancelar").performClick()
    }

    @Test
    fun elLaboratorioDeIntegralesDaElOrdenDosYLaSensibilidadSuTabla() {
        abrir()
        regla.enFormulario("cp_h_convergencia").performClick()
        regla.enFormulario("cp_area_integrales").performClick()
        calcular()
        regla.enFormulario("cp_grafica").performScrollTo().assertIsDisplayed()
        regla.enFormulario("rz_tabla_traza").performScrollTo().assertIsDisplayed()
        regla.onNodeWithTag("boton_csv_traza").performScrollTo().assertIsDisplayed()
        regla.onNodeWithTag("texto_valor_cp").performScrollTo().assertTextContains("1,9999", substring = true) // fase 29C: el nombre de la salida va aparte
        regla.enFormulario("cp_h_sensibilidad").performScrollTo().performClick()
        regla.enFormulario("cp_area_raices").performClick()
        calcular()
        regla.enFormulario("rz_tabla_traza").performScrollTo().assertIsDisplayed()
        regla.enFormulario("cp_grafica").performScrollTo().assertIsDisplayed()
    }
}
