package es.rafael.calcnumerica.nativa

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

/**
 * Fase 29E en la app real: el color del campo en la cabecera de un módulo, los últimos cálculos de cada módulo (y volver a uno), los errores con
 * propuesta y los tamaños de toque.
 */
@RunWith(AndroidJUnit4::class)
class Fase29EUiTest {
    private val regla = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val cadena: RuleChain = RuleChain.outerRule(SesionLimpia()).around(regla)

    private fun existe(etiqueta: String) = regla.onAllNodesWithTag(etiqueta, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun abrirRaices() {
        regla.onNodeWithTag("boton_modulos").performClick()
        regla.onNodeWithTag("modulo_raices").performScrollTo().performClick()
        regla.waitUntil(5_000) { existe("pantalla_raices") }
    }

    private fun calcular() {
        regla.onNodeWithTag("cabecera_calcular").performClick()
        regla.waitUntil(30_000) { existe("formulario_resumen") }
    }

    @Test
    fun laCabeceraDeUnModuloLlevaElColorDeSuCampoYLaCalculadoraNo() {
        assertFalse(existe("franja_campo"))
        abrirRaices()
        assertTrue(existe("franja_campo"))
    }

    @Test
    fun losUltimosCalculosSeGuardanYSeVuelveAUno() {
        abrirRaices()
        assertFalse(existe("historial_calculos"))
        regla.tocarEjemplo("rz_ejemplo")
        calcular()
        regla.tocarEjemplo("rz_ej_kepler")
        calcular()
        regla.onNodeWithTag("historial_calculos").performScrollTo().assertTextContains("(2)", substring = true).performClick()
        // el más antiguo (el segundo): la cúbica
        regla.onNodeWithTag("historial_1").performScrollTo().assertTextContains("x^3-2*x-5", substring = true).performClick()
        regla.enFormulario("rz_funcion").performScrollTo().assertTextContains("x^3-2*x-5", substring = true)
    }

    @Test
    fun unErrorConArregloEvidenteLoPropone() {
        abrirRaices()
        regla.tocarEjemplo("rz_ejemplo")
        regla.enFormulario("rz_funcion").performTextReplacement("x^2 - xpi")
        regla.onNodeWithTag("cabecera_calcular").performClick()
        regla.waitUntil(10_000) { existe("rz_error_entrada_propuesta") }
        regla.onNodeWithTag("rz_error_entrada_propuesta").performScrollTo().performClick()
        regla.onNodeWithTag("rz_funcion").assertTextContains("x^2 - x*pi", substring = true)
    }

    /** Todo lo que se toca en Raíces (formulario, ejemplos desplegados, resultado y barra) mide al menos 48 dp de alto. */
    @Test
    fun todoLoQueSeTocaMideAlMenos48dp() {
        abrirRaices()
        regla.onNodeWithTag("seccion_ejemplos").performScrollTo().performClick()
        regla.onNodeWithTag("rz_ej_kepler").performScrollTo().performClick()
        calcular()
        val pulsables = SemanticsMatcher("pulsable") { it.config.getOrNull(SemanticsActions.OnClick) != null }
        // fase 30A: los términos del glosario son enlaces dentro de una frase; como los enlaces de un texto (WCAG 2.5.8, «en línea»), miden lo que la línea
        fun enlaceEnTexto(n: androidx.compose.ui.semantics.SemanticsNode) =
            n.parent?.config?.getOrNull(SemanticsProperties.Text)?.any { it.getLinkAnnotations(0, it.length).isNotEmpty() } == true
        val mal = regla.onAllNodes(pulsables).fetchSemanticsNodes().filterNot { enlaceEnTexto(it) }.filter { n ->
            // el tamaño del nodo, no lo que se ve de él (uno cortado por el borde de la pantalla mide lo mismo)
            val alto = with(regla.density) { n.size.height.toDp() }
            alto < 47.5.dp && n.size.height > 0
        }.map { (it.config.getOrNull(SemanticsProperties.TestTag) ?: it.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString() ?: it.config.getOrNull(SemanticsProperties.Text)?.joinToString()) + " " + with(regla.density) { it.size.height.toDp() } }
        assertTrue("demasiado pequeños para el dedo: $mal", mal.isEmpty())
    }
}
