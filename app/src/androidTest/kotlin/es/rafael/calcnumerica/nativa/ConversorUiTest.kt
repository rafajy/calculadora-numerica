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
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

/** El conversor de unidades (fase 13A) en la interfaz real. */
@RunWith(AndroidJUnit4::class)
class ConversorUiTest {
    private val regla = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val cadena: RuleChain = RuleChain.outerRule(SesionLimpia()).around(regla)

    private fun existe(etiqueta: String) = regla.onAllNodesWithTag(etiqueta, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun abrir() {
        regla.onNodeWithTag("boton_modulos").performClick()
        regla.onNodeWithTag("modulo_conversor").performScrollTo().performClick()
        regla.onNodeWithTag("pantalla_conversor").assertIsDisplayed()
    }

    private fun elegir(selector: String, opcion: String) {
        regla.waitForIdle()
        regla.onNodeWithTag(selector).performScrollTo().performClick()
        // el menú se abre en una ventana aparte: se espera a que esté (en Android 7 tarda un fotograma más)
        regla.waitUntil(10_000) { existe(opcion) }
        regla.onNodeWithTag(opcion).performScrollTo().performClick()
        regla.waitUntil(10_000) { !existe(opcion) }
    }

    @Test
    fun veinticincoGradosCelsiusSonSetentaYSieteFahrenheitConUnaExpresion() {
        abrir()
        elegir("cv_magnitud", "cv_mag_temperatura")
        elegir("cv_de", "cv_de_C")
        elegir("cv_a", "cv_a_F")
        regla.onNodeWithTag("cv_valor").performTextReplacement("20 + 5")
        regla.onNodeWithTag("cv_convertir").performScrollTo().performClick()
        regla.waitUntil(10_000) { existe("cv_resultado") }
        regla.onNodeWithTag("cv_resultado").assertTextContains("= 77 °F", substring = true)
        regla.onNodeWithTag("cv_todas_valor_K").performScrollTo().assertTextContains("298,15")
        regla.onNodeWithTag("boton_guardar_cv_0").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun pordebajoDelCeroAbsolutoEsUnErrorYUnaExpresionMalEscritaTambien() {
        abrir()
        elegir("cv_magnitud", "cv_mag_temperatura")
        elegir("cv_de", "cv_de_C")
        regla.onNodeWithTag("cv_valor").performTextReplacement("-300")
        regla.onNodeWithTag("cv_convertir").performScrollTo().performClick()
        regla.waitUntil(10_000) { existe("texto_error_cv") }
        regla.onNodeWithTag("texto_error_cv").assertTextContains("cero absoluto", substring = true)
        regla.onNodeWithTag("cv_valor").performTextReplacement("2 +")
        regla.onNodeWithTag("cv_convertir").performScrollTo().performClick()
        regla.waitUntil(10_000) { existe("cv_error_entrada") }
        // y la información: 1 KiB = 1024 B
        elegir("cv_magnitud", "cv_mag_informacion")
        elegir("cv_de", "cv_de_KiB")
        elegir("cv_a", "cv_a_B")
        regla.onNodeWithTag("cv_valor").performTextReplacement("1")
        regla.onNodeWithTag("cv_convertir").performScrollTo().performClick()
        regla.waitUntil(10_000) { existe("cv_resultado") }
        regla.onNodeWithTag("cv_resultado").assertTextContains("1 KiB = 1024 B")
    }
}
