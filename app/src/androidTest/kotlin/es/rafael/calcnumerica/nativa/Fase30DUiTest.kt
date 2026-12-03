package es.rafael.calcnumerica.nativa

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

/**
 * Fase 30D (usabilidad, formularios de todos los módulos) en la app real: los datos que el método no usa, plegados en «Otros datos de otros
 * métodos» sin que el módulo lo pida; los ejemplos arriba con el formulario vacío; las etiquetas cortas con su explicación debajo; la fórmula en
 * notación matemática bajo el campo; la alternativa explícita de Raíces; y la minigráfica de Integrales y Derivadas (si se activa).
 */
@RunWith(AndroidJUnit4::class)
class Fase30DUiTest {
    private val regla = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val cadena: RuleChain = RuleChain.outerRule(SesionLimpia()).around(regla)

    private val sesion get() = ApplicationProvider.getApplicationContext<CalculadoraApp>().sesion

    private fun existe(etiqueta: String) = regla.onAllNodesWithTag(etiqueta, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun abrir(modulo: String) {
        regla.onNodeWithTag("boton_modulos").performClick()
        regla.onNodeWithTag("modulo_$modulo").performScrollTo().performClick()
    }

    @Test
    fun losDatosSinUsoSePleganYLosEjemplosSubenConElFormularioVacio() {
        abrir("integrales")
        // vacío: «Empieza con un ejemplo» arriba (plegado)
        assertTrue("con el formulario vacío, los ejemplos van arriba", existe("ejemplos_arriba"))
        // el método por omisión no usa la singularidad: no está a la vista, sino en «Otros datos»
        assertFalse(existe("ig_singular"))
        regla.onNodeWithTag("otros_datos").performScrollTo().assertTextContains("Otros datos", substring = true).performClick()
        regla.onNodeWithTag("ig_singular").performScrollTo().assertIsNotEnabled()
        regla.onNodeWithTag("ig_singular_motivo", useUnmergedTree = true).performScrollTo().assertIsDisplayed()
        // al escribir la función, el formulario ya no está vacío: los ejemplos vuelven a su sitio, debajo de Calcular
        regla.onNodeWithTag("ig_funcion").performScrollTo().performTextInput("x^2")
        regla.waitForIdle()
        assertFalse(existe("ejemplos_arriba"))
        assertTrue(existe("seccion_ejemplos"))
    }

    @Test
    fun lasEtiquetasLargasSeAcortanYLaFormulaSeVe() {
        abrir("derivadas")
        // «Variables (con comas)»: la etiqueta es «Variables» y «con comas» va debajo
        regla.onNodeWithTag("dv_variables_apoyo", useUnmergedTree = true).assertTextEquals("con comas")
        // la fórmula en notación matemática, bajo el campo, solo cuando aporta algo
        regla.onNodeWithTag("dv_funcion").performScrollTo().performTextInput("sin(x)")
        regla.waitForIdle()
        assertFalse("sin(x) se lee igual escrito", existe("dv_funcion_formula"))
        regla.onNodeWithTag("dv_funcion").performTextReplacement("1/(1+x^2)")
        regla.waitUntil(5_000) { existe("dv_funcion_formula") }
        // y con el ajuste apagado, no
        regla.runOnIdle { runBlocking { sesion.cambiarAjustes { it.copy(formulaBonita = false) } } }
        regla.waitForIdle()
        assertFalse(existe("dv_funcion_formula"))
    }

    @Test
    fun raicesDiceSiBuscaEntreDosValoresOCercaDeUno() {
        abrir("raices")
        regla.onNodeWithTag("rz_buscar_entre").performScrollTo().assertIsSelected()
        regla.onNodeWithTag("rz_a").performScrollTo().assertIsEnabled()
        assertFalse("x₀ no se usa buscando entre dos valores: va plegado en «Otros datos»", existe("rz_x0"))
        regla.onNodeWithTag("rz_buscar_cerca").performScrollTo().performClick()
        regla.onNodeWithTag("rz_buscar_cerca").assertIsSelected()
        regla.onNodeWithTag("rz_x0").performScrollTo().assertIsEnabled().performTextInput("1")
        regla.onNodeWithTag("rz_funcion").performScrollTo().performTextInput("x^2-2")
        regla.onNodeWithTag("rz_calcular").performScrollTo().performClick()
        regla.waitUntil(30_000) { existe("tarjeta_resultado_rz") }
        regla.onNodeWithTag("interpretacion_rz", useUnmergedTree = true).assertTextContains("1,41421356", substring = true)
    }

    @Test
    fun laMinigraficaLlegaAIntegralesYDerivadas() {
        regla.runOnIdle { runBlocking { sesion.cambiarAjustes { it.copy(minigrafica = true) } } }
        abrir("integrales")
        regla.onNodeWithTag("ig_funcion").performScrollTo().performTextInput("x^2")
        regla.onNodeWithTag("ig_a").performScrollTo().performTextInput("0")
        regla.onNodeWithTag("ig_b").performScrollTo().performTextInput("2")
        regla.waitUntil(5_000) { existe("ig_minigrafica") }
        regla.onNodeWithTag("boton_volver").performClick()
        regla.onNodeWithTag("modulo_derivadas").performScrollTo().performClick()
        regla.onNodeWithTag("dv_funcion").performScrollTo().performTextInput("x^3")
        regla.onNodeWithTag("dv_punto").performScrollTo().performTextInput("1")
        regla.waitUntil(5_000) { existe("dv_minigrafica") }
    }
}
