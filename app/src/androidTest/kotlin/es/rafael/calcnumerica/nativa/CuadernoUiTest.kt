package es.rafael.calcnumerica.nativa

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

/** El cuaderno (fase 13A) en la interfaz real: escribir, recálculo reactivo, errores y persistencia al salir y volver. */
@RunWith(AndroidJUnit4::class)
class CuadernoUiTest {
    private val regla = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val cadena: RuleChain = RuleChain.outerRule(SesionLimpia()).around(regla)

    private fun existe(etiqueta: String) = regla.onAllNodesWithTag(etiqueta, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun abrir() {
        regla.onNodeWithTag("boton_modulos").performClick()
        regla.onNodeWithTag("modulo_cuaderno").performScrollTo().performClick()
        regla.onNodeWithTag("pantalla_cuaderno").assertIsDisplayed()
    }

    private fun ver(tag: String) = regla.onNodeWithTag("cu_lista").performScrollToNode(hasTestTag(tag))

    /** Añade una celda de expresión con [texto] y la aplica. */
    private fun escribir(texto: String) {
        ver("cu_anadir_expresion")
        regla.onNodeWithTag("cu_anadir_expresion").performClick()
        ver("cu_editor")
        regla.onNodeWithTag("cu_editor").performTextReplacement(texto)
        ver("cu_aplicar")
        regla.onNodeWithTag("cu_aplicar").performClick()
    }

    private fun esperar(tag: String) = regla.waitUntil(20_000) { existe(tag) }

    @Test
    fun lasCeldasSeRecalculanAlCambiarUnaDeLaQueDependen() {
        abrir()
        escribir("total = precio * 3")
        escribir("precio = 2")
        esperar("cu_resultado_1")
        ver("cu_resultado_1")
        regla.onNodeWithTag("cu_resultado_1").assertTextContains("total = 6")
        // cambiar «precio» recalcula «total», que está más arriba
        ver("cu_texto_2")
        regla.onNodeWithTag("cu_texto_2").performClick()
        regla.onNodeWithTag("cu_editor").performTextReplacement("precio = 5")
        regla.onNodeWithTag("cu_aplicar").performClick()
        regla.waitUntil(20_000) { runCatching { regla.onNodeWithTag("cu_resultado_1").assertTextContains("total = 15"); true }.getOrDefault(false) }
        regla.onNodeWithTag("cu_estado").assertTextContains("último recálculo: 2", substring = true)
        // un ciclo es un error de las celdas que lo forman
        escribir("x = y")
        escribir("y = x")
        esperar("cu_error_4")
        ver("cu_error_4")
        regla.onNodeWithTag("cu_error_4").assertTextContains("circular", substring = true)
    }

    @Test
    fun elCuadernoSeGuardaConElProyectoAlSalirYVolver() {
        abrir()
        escribir("r = 2^10")
        esperar("cu_resultado_1")
        // volver lleva al catálogo; al entrar otra vez, el cuaderno se carga de lo guardado
        regla.onNodeWithTag("boton_volver").performClick()
        regla.onNodeWithTag("modulo_cuaderno").performScrollTo().performClick()
        esperar("cu_resultado_1")
        ver("cu_resultado_1")
        regla.onNodeWithTag("cu_resultado_1").assertTextContains("r = 1024")
        regla.onNodeWithTag("cu_guardar_1").performClick()
        regla.onNodeWithTag("dialogo_guardar").assertIsDisplayed()
        regla.onNodeWithTag("boton_guardar_confirmar").performClick()
    }

    @Test
    fun unaCeldaDeGraficaYUnaDeMetodoSeCalculanYHayPdf() {
        // fase 27I
        abrir()
        escribir("a = 2")
        ver("cu_anadir_grafica")
        regla.onNodeWithTag("cu_anadir_grafica").performClick()
        ver("cu_editor")
        regla.onNodeWithTag("cu_editor").performTextReplacement("a*sin(x); [0, 6]")
        ver("cu_aplicar")
        regla.onNodeWithTag("cu_aplicar").performClick()
        ver("cu_anadir_metodo")
        regla.onNodeWithTag("cu_anadir_metodo").performClick()
        ver("cu_editor")
        regla.onNodeWithTag("cu_editor").performTextReplacement("r = raiz(x^2 - a, 0, 2)")
        ver("cu_aplicar")
        regla.onNodeWithTag("cu_aplicar").performClick()
        esperar("cu_grafica_2")
        esperar("cu_resultado_3")
        ver("cu_resultado_3")
        regla.onNodeWithTag("cu_resultado_3").assertTextContains("r = 1,41421356", substring = true)
        ver("cu_pdf")
        regla.onNodeWithTag("cu_pdf").assertIsDisplayed()
    }
}
