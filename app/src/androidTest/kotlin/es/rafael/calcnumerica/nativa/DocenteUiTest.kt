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
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

/** El modo docente (fase 14A) en la interfaz real: buscar una ficha, leerla, ejecutar su ejemplo y recorrer el paso a paso. */
@RunWith(AndroidJUnit4::class)
class DocenteUiTest {
    private val regla = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val cadena: RuleChain = RuleChain.outerRule(SesionLimpia()).around(regla)

    private fun existe(etiqueta: String) = regla.onAllNodesWithTag(etiqueta, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun abrir() {
        regla.onNodeWithTag("boton_modulos").performClick()
        regla.onNodeWithTag("modulo_modo_docente").performScrollTo().performClick()
        regla.onNodeWithTag("pantalla_docente").assertIsDisplayed()
        regla.waitUntil(20_000) { existe("doc_lista") }
    }

    @Test
    fun buscarAbrirEjecutarYRecorrerElPasoAPaso() {
        abrir()
        regla.onNodeWithTag("doc_buscar").performTextReplacement("biseccion")
        regla.waitUntil(5_000) { existe("doc_ficha_biseccion") && !existe("doc_ficha_brent") }
        regla.onNodeWithTag("doc_ficha_biseccion").performClick()
        regla.onNodeWithTag("doc_formula").assertIsDisplayed().assertTextContains("(a + b)/2", substring = true)
        regla.onNodeWithTag("doc_hipotesis").performScrollTo().assertIsDisplayed()
        regla.onNodeWithTag("doc_ejecutar").performScrollTo().performClick()
        regla.waitUntil(30_000) { existe("tarjeta_resultado_doc") }
        regla.onNodeWithTag("texto_valor_doc").performScrollTo().assertTextContains("2,0945514815", substring = true)
        regla.onNodeWithTag("doc_paso_numero").performScrollTo().assertTextContains("Paso 1 de", substring = true)
        regla.onNodeWithTag("doc_paso_siguiente").performScrollTo().performClick()
        regla.onNodeWithTag("doc_paso_numero").assertTextContains("Paso 2 de", substring = true)
        regla.onNodeWithTag("doc_paso_texto").assertTextContains("el encierro va de a = 2 a b = 3", substring = true)
        regla.onNodeWithTag("doc_paso_ultimo").performClick()
        regla.onNodeWithTag("doc_ver_tabla").performScrollTo().performClick()
        regla.onNodeWithTag("rz_tabla_traza").performScrollTo().assertIsDisplayed()
        // el informe PDF también está
        regla.onNodeWithTag("boton_pdf_doc").performScrollTo().assertIsDisplayed()
        // «Volver» cierra la ficha y vuelve a la lista (con la búsqueda)
        regla.onNodeWithTag("boton_volver").performClick()
        regla.onNodeWithTag("doc_ficha_biseccion").assertIsDisplayed()
        assertFalse(existe("doc_detalle"))
    }

    @Test
    fun unaBusquedaSinCoincidenciasLoDice() {
        abrir()
        regla.onNodeWithTag("doc_buscar").performTextReplacement("zzz")
        regla.waitUntil(5_000) { existe("doc_sin_resultados") }
    }

    /** Fase 20D: la lista inicial son los módulos, cerrados; cada uno se abre y se cierra con sus métodos dentro. */
    @Test
    fun losModulosSeAbrenYSeCierran() {
        abrir()
        regla.onNodeWithTag("doc_area_roots").assertIsDisplayed()
        assertFalse("la lista empieza cerrada", existe("doc_ficha_biseccion"))
        regla.onNodeWithTag("doc_area_roots").performClick()
        regla.waitUntil(5_000) { existe("doc_ficha_biseccion") && existe("doc_ficha_brent") }
        assertFalse("solo se abre el módulo pulsado", existe("doc_ficha_integ_simpson_adaptativo"))
        regla.onNodeWithTag("doc_area_roots").performClick()
        regla.waitUntil(5_000) { !existe("doc_ficha_biseccion") }
    }
}
