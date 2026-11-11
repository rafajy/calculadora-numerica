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
import es.rafael.calcnumerica.core.teaching.Dificultad
import es.rafael.calcnumerica.core.teaching.GeneradorPracticas
import es.rafael.calcnumerica.core.teaching.Tema
import es.rafael.calcnumerica.nativa.ui.conIndices
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

/** Prácticas (fase 14B) en la interfaz real: generar, responder, pista, solución y progreso que se recupera al volver. */
@RunWith(AndroidJUnit4::class)
class PracticasUiTest {
    private val regla = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val cadena: RuleChain = RuleChain.outerRule(SesionLimpia()).around(regla)

    private fun existe(etiqueta: String) = regla.onAllNodesWithTag(etiqueta, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun abrirYGenerar() {
        regla.onNodeWithTag("boton_modulos").performClick()
        regla.onNodeWithTag("modulo_practicas").performScrollTo().performClick()
        regla.onNodeWithTag("pantalla_practicas").assertIsDisplayed()
        regla.onNodeWithTag("pr_semilla").performTextReplacement("42")
        regla.onNodeWithTag("pr_ejercicios").performTextReplacement("3")
        regla.onNodeWithTag("pr_generar").performScrollTo().performClick()
        regla.waitUntil(20_000) { existe("pr_ejercicio_0") }
    }

    @Test
    fun responderPedirPistaVerSolucionYRecuperarAlVolver() {
        abrirYGenerar()
        // la misma práctica que genera el motor con esos datos (todas las áreas, fácil, semilla 42, tres ejercicios)
        val p = GeneradorPracticas.generar(42, Dificultad.FACIL, Tema.entries, 3)
        regla.onNodeWithTag("pr_enunciado_0").performScrollTo().assertTextContains(p.ejercicios[0].enunciado.conIndices().text.take(12), substring = true)
        regla.onNodeWithTag("pr_resp_0_0").performScrollTo().performTextReplacement("1e9")
        regla.onNodeWithTag("pr_comprobar_0_0").performClick()
        regla.onNodeWithTag("pr_fb_0_0").assertTextContains("No es correcto", substring = true)
        regla.onNodeWithTag("pr_resp_0_0").performTextReplacement(p.ejercicios[0].preguntas[0].solucion.toString())
        regla.onNodeWithTag("pr_comprobar_0_0").performClick()
        regla.onNodeWithTag("pr_fb_0_0").assertTextContains("Correcto", substring = true)
        regla.onNodeWithTag("pr_resumen").performScrollTo().assertTextContains("Correctas: 1 de ${p.numPreguntas}", substring = true)
        regla.onNodeWithTag("pr_pista_1").performScrollTo().performClick()
        regla.onNodeWithTag("pr_pistas_1").performScrollTo().assertIsDisplayed()
        regla.onNodeWithTag("pr_ver_solucion_2_0").performScrollTo().performClick()
        regla.onNodeWithTag("pr_solucion_2_0").performScrollTo().assertIsDisplayed()
        regla.onNodeWithTag("pr_pdf").performScrollTo().assertIsDisplayed()
        regla.onNodeWithTag("pr_pdf_soluciones").assertIsDisplayed()
        // salir y volver a entrar: la misma práctica recupera lo hecho (está guardado en el proyecto)
        regla.onNodeWithTag("boton_volver").performClick()
        regla.onNodeWithTag("boton_volver").performClick()
        abrirYGenerar()
        regla.onNodeWithTag("pr_fb_0_0").performScrollTo().assertTextContains("Correcto", substring = true)
        regla.onNodeWithTag("pr_solucion_2_0").performScrollTo().assertIsDisplayed()
        regla.onNodeWithTag("pr_pistas_1").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun sinTemasNoSeGenera() {
        regla.onNodeWithTag("boton_modulos").performClick()
        regla.onNodeWithTag("modulo_practicas").performScrollTo().performClick()
        for (t in Tema.entries) regla.onNodeWithTag("pr_tema_${t.name.lowercase()}").performScrollTo().performClick()
        regla.onNodeWithTag("pr_generar").performScrollTo().performClick()
        regla.onNodeWithTag("pr_error_temas").assertIsDisplayed()
    }
}
