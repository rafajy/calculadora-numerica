package es.rafael.calcnumerica.nativa

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.systemBars
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.nativa.ui.calculadora.AccionesCalculadora
import es.rafael.calcnumerica.nativa.ui.calculadora.CalculadoraContenido
import es.rafael.calcnumerica.nativa.ui.calculadora.EstadoCalculadora
import es.rafael.calcnumerica.nativa.ui.calculadora.TextoEditable
import es.rafael.calcnumerica.nativa.ui.diagnostico.SalidaExpresion
import es.rafael.calcnumerica.nativa.ui.teclado.DisposicionTeclado
import es.rafael.calcnumerica.nativa.ui.teclado.FamiliaTeclas
import es.rafael.calcnumerica.nativa.ui.teclado.PerfilTeclado
import es.rafael.calcnumerica.nativa.ui.theme.CalculadoraTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.rules.RuleChain
import org.junit.Test
import org.junit.runner.RunWith

/** La calculadora real: teclado propio, cursor visible sin teclado de Android, deshacer, familias y diseño. */
@RunWith(AndroidJUnit4::class)
class CalculadoraUiTest {
    private val regla = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val cadena: RuleChain = RuleChain.outerRule(SesionLimpia()).around(regla)

    private fun tecla(fila: Int, columna: Int) = regla.onNodeWithTag("tecla_${fila}_$columna")

    /** Pulsa una tecla fija (filas 2 a 6) por su etiqueta. */
    private fun pulsar(etiqueta: String) {
        val filas = DisposicionTeclado.filas(FamiliaTeclas.TRIG)
        for ((i, fila) in filas.withIndex()) for ((j, t) in fila.withIndex()) {
            if (i >= DisposicionTeclado.FILAS_CIENTIFICAS && t.etiqueta == etiqueta) {
                tecla(i, j).performClick()
                return
            }
        }
        throw AssertionError("no hay tecla fija «$etiqueta»")
    }

    private fun teclear(texto: String) = texto.forEach { pulsar(it.toString()) }

    private fun textoDelEditor() = regla.onNodeWithTag("editor_texto")

    private fun tecladoDelSistemaVisible(): Boolean = regla.runOnUiThread {
        ViewCompat.getRootWindowInsets(regla.activity.window.decorView)?.isVisible(WindowInsetsCompat.Type.ime()) ?: false
    }

    @Test
    fun elCursorSeVeYSeMueveSinAbrirElTecladoDeAndroid() {
        regla.onNodeWithTag("cursor_editor").assertIsDisplayed()
        val inicio = regla.onNodeWithTag("cursor_editor").getUnclippedBoundsInRoot().left
        teclear("12345")
        regla.waitForIdle()
        textoDelEditor().assertTextEquals("12345")
        val final = regla.onNodeWithTag("cursor_editor").getUnclippedBoundsInRoot().left
        assertTrue("el cursor debe avanzar con el texto ($inicio → $final)", final > inicio)
        regla.onNodeWithTag("cursor_editor").assertIsDisplayed()
        pulsar("←")
        pulsar("←")
        regla.waitForIdle()
        val medio = regla.onNodeWithTag("cursor_editor").getUnclippedBoundsInRoot().left
        assertTrue("← mueve el cursor a la izquierda ($final → $medio)", medio < final)
        pulsar("9")
        textoDelEditor().assertTextEquals("123945")
        assertFalse("el teclado de Android no debe aparecer con el teclado propio", tecladoDelSistemaVisible())
        assertEquals(0, regla.onAllNodesWithTag("editor_sistema").fetchSemanticsNodes().size)
    }

    @Test
    fun unToqueEnElTextoColocaElCursor() {
        teclear("123456")
        regla.waitForIdle()
        val antes = regla.onNodeWithTag("cursor_editor").getUnclippedBoundsInRoot().left
        regla.onNodeWithTag("editor_texto").performClick() // toque en el centro del texto
        regla.waitForIdle()
        val despues = regla.onNodeWithTag("cursor_editor").getUnclippedBoundsInRoot().left
        assertTrue("el cursor debe haberse movido al centro ($antes → $despues)", despues < antes)
        assertFalse(tecladoDelSistemaVisible())
    }

    private fun esperarSalidaSimple(contiene: String) {
        regla.waitUntil(30_000) {
            try {
                regla.onNodeWithTag("salida_simple").assertTextContains(contiene, substring = true)
                true
            } catch (e: AssertionError) {
                false
            }
        }
    }

    @Test
    fun enModoSimpleLaExpresionDesapareceYQuedaElResultado() {
        teclear("2+3")
        regla.onNodeWithTag("boton_calcular_abajo").performClick()
        esperarSalidaSimple("5")
        regla.onNodeWithTag("editor_ayuda").assertIsDisplayed() // el editor quedó vacío, listo para otra
        pulsar("C")
        teclear("6")
        pulsar("×")
        teclear("7")
        regla.onNodeWithTag("boton_calcular_abajo").performClick()
        esperarSalidaSimple("42")
        assertEquals("el modo simple no muestra historial", 0, regla.onAllNodesWithTag("historial_e1", useUnmergedTree = true).fetchSemanticsNodes().size)
    }

    @Test
    fun laTeclaEEscribeLaConstanteLosResultadosYLaNotacionCientifica() {
        pulsar("e")
        regla.onNodeWithTag("boton_calcular_abajo").performClick()
        esperarSalidaSimple("2,718281828")
        teclear("1")
        pulsar("e")
        pulsar("−")
        teclear("1")
        textoDelEditor().assertTextEquals("1e−1")
        regla.onNodeWithTag("boton_calcular_abajo").performClick()
        esperarSalidaSimple("0,1")
    }

    @Test
    fun noHayAvisosMientrasSeEscribeYElErrorSenalaElCaracterAlCalcular() {
        teclear("2+")
        pulsar("×")
        assertEquals(0, regla.onAllNodesWithTag("tarjeta_error_expresion").fetchSemanticsNodes().size)
        regla.onNodeWithTag("boton_calcular_abajo").performClick()
        regla.waitUntil(30_000) { regla.onAllNodesWithTag("tarjeta_error_expresion").fetchSemanticsNodes().isNotEmpty() }
        regla.onNodeWithTag("texto_error_expr").assertTextContains("carácter 3", substring = true)
    }

    @Test
    fun ansFuncionaEnModoSimpleYLosEnModoHistorial() {
        teclear("2+3")
        regla.onNodeWithTag("boton_calcular_abajo").performClick()
        esperarSalidaSimple("5")
        pulsar("Ans")
        pulsar("×")
        teclear("2")
        regla.onNodeWithTag("boton_calcular_abajo").performClick()
        esperarSalidaSimple("10")
        // al pasar al historial, el último resultado simple es el siguiente e libre (e1), sin expresión
        regla.onNodeWithTag("boton_modo").performClick()
        regla.onNodeWithTag("historial_e1", useUnmergedTree = true).assertTextContains("e1 = 10")
        teclear("3")
        pulsar("+")
        pulsar("e")
        teclear("1")
        regla.onNodeWithTag("boton_calcular_abajo").performClick()
        regla.waitUntil(30_000) { regla.onAllNodesWithTag("historial_e2", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        regla.onNodeWithTag("historial_expresion_2", useUnmergedTree = true).assert(hasText("3+e1", substring = true) or hasContentDescription("3+e1", substring = true)) // fase 30A: en notación matemática, con lo escrito como descripción
        regla.onNodeWithTag("historial_e2", useUnmergedTree = true).assertTextContains("e2 = 13")
        // tocar un resultado inserta su eN en el editor
        regla.onNodeWithTag("historial_e1", useUnmergedTree = true).performClick()
        textoDelEditor().assertTextEquals("e1")
        // de vuelta al modo simple: la última salida del historial, sin «e»
        regla.onNodeWithTag("boton_modo").performClick()
        esperarSalidaSimple("13")
        assertEquals(0, regla.onAllNodesWithTag("historial_e2", useUnmergedTree = true).fetchSemanticsNodes().size)
    }

    @Test
    fun enModoHistorialLaExpresionPasaALaListaYElEditorQuedaVacio() {
        regla.onNodeWithTag("boton_modo").performClick()
        teclear("4")
        pulsar("×")
        teclear("5")
        regla.onNodeWithTag("boton_calcular_abajo").performClick()
        regla.waitUntil(30_000) { regla.onAllNodesWithTag("historial_e1", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        regla.onNodeWithTag("historial_expresion_1", useUnmergedTree = true).assert(hasText("4×5", substring = true) or hasContentDescription("4×5", substring = true)) // fase 30A: en notación matemática, con lo escrito como descripción
        regla.onNodeWithTag("historial_e1", useUnmergedTree = true).assertTextContains("e1 = 20")
        regla.onNodeWithTag("editor_ayuda").assertIsDisplayed()
    }

    @Test
    fun noHayLineaDeResultadosEYLasFamiliasSeVenTodasAlaVez() {
        teclear("2+3")
        regla.onNodeWithTag("boton_calcular_abajo").performClick()
        esperarSalidaSimple("5")
        assertEquals("no hay línea de salidas e", 0, regla.onAllNodesWithTag("sesion").fetchSemanticsNodes().size)
        for (f in PerfilTeclado.GENERAL.orden) regla.onNodeWithTag("familia_${f.clave}").assertIsDisplayed()
    }

    @Test
    fun deshacerYRehacerRecuperanElTexto() {
        regla.onNodeWithTag("boton_deshacer").assertIsNotEnabled()
        teclear("123")
        regla.onNodeWithTag("boton_deshacer").assertIsEnabled().performClick()
        textoDelEditor().assertTextEquals("12")
        regla.onNodeWithTag("boton_rehacer").assertIsEnabled().performClick()
        textoDelEditor().assertTextEquals("123")
        regla.onNodeWithTag("boton_rehacer").assertIsNotEnabled()
    }

    @Test
    fun lasOchoFamiliasCambianLasTeclasCientificas() {
        for (f in PerfilTeclado.GENERAL.orden) {
            regla.onNodeWithTag("familia_${f.clave}").performClick()
            regla.waitForIdle()
            val filas = DisposicionTeclado.filas(f)
            for (i in 0 until 2) for (j in 0 until 5) {
                // fase 18A: la etiqueta principal (la tecla también lleva en pequeño su alternativa)
                regla.onNodeWithTag("tecla_${i}_${j}_texto", useUnmergedTree = true).assertTextEquals(filas[i][j].etiqueta)
            }
        }
    }

    @Test
    fun unaTeclaDeFuncionInsertaSuNombreConParentesis() {
        regla.onNodeWithTag("familia_trig").performClick()
        tecla(0, 0).performClick() // sin
        teclear("30")
        pulsar(")")
        textoDelEditor().assertTextEquals("sin(30)")
    }

    @Test
    fun elTecladoDelSistemaSoloSale_aPeticionYEditaElMismoTexto() {
        teclear("12")
        regla.onNodeWithTag("boton_teclado_sistema").performClick()
        regla.waitUntil(10_000) { regla.onAllNodesWithTag("editor_sistema").fetchSemanticsNodes().isNotEmpty() }
        regla.onNodeWithTag("editor_sistema").performTextInput("3")
        regla.waitForIdle()
        regla.onNodeWithTag("boton_teclado_sistema").performClick()
        regla.waitUntil(10_000) { regla.onAllNodesWithTag("editor_texto").fetchSemanticsNodes().isNotEmpty() }
        textoDelEditor().assertTextContains("3", substring = true)
    }

    /** Escribe [texto] con el teclado del sistema (para el ± y las letras) y vuelve al teclado propio. */
    private fun escribirConElSistema(texto: String) {
        regla.onNodeWithTag("boton_teclado_sistema").performClick()
        regla.waitUntil(10_000) { regla.onAllNodesWithTag("editor_sistema").fetchSemanticsNodes().isNotEmpty() }
        regla.onNodeWithTag("editor_sistema").performTextInput(texto)
        regla.waitForIdle()
        regla.onNodeWithTag("boton_teclado_sistema").performClick()
        regla.waitUntil(10_000) { regla.onAllNodesWithTag("editor_texto").fetchSemanticsNodes().isNotEmpty() }
    }

    private fun esperarEtiqueta(etiqueta: String, ms: Long = 60_000) =
        regla.waitUntil(ms) { regla.onAllNodesWithTag(etiqueta, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }

    @Test
    fun unValorConIncertidumbreMuestraLaContribucionDeCadaEntradaYSuMonteCarlo() {
        // fase 19G: P = V²/R con V = 5 ± 0,01 y R = 10 ± 0,05
        escribirConElSistema("V = 5±0.01; R = 10±0.05; V^2/R")
        regla.onNodeWithTag("boton_calcular_abajo").performClick()
        esperarSalidaSimple("2,500 ± 0,016")
        regla.onNodeWithTag("contribucion_0", useUnmergedTree = true).assertTextContains("R: ", substring = true).assertTextContains("61 %", substring = true)
        regla.onNodeWithTag("contribucion_1", useUnmergedTree = true).assertTextContains("V: ", substring = true).assertTextContains("39 %", substring = true)
        regla.onNodeWithTag("boton_monte_carlo").performScrollTo().performClick()
        esperarEtiqueta("mc_resumen")
        regla.onNodeWithTag("mc_resumen", useUnmergedTree = true).assertTextContains("100.000 muestras", substring = true)
        regla.onNodeWithTag("mc_coincide", useUnmergedTree = true).assertExists()
        // 1/z con z = 0,1 ± 0,05: la aproximación lineal no vale
        escribirConElSistema("z = 0.1±0.05; 1/z")
        regla.onNodeWithTag("boton_calcular_abajo").performClick()
        esperarSalidaSimple("10,0 ± 5,0")
        assertEquals("con una sola entrada no hay contribuciones", 0, regla.onAllNodesWithTag("contribucion_0", useUnmergedTree = true).fetchSemanticsNodes().size)
        regla.onNodeWithTag("boton_monte_carlo").performScrollTo().performClick()
        esperarEtiqueta("mc_aparta")
        regla.onNodeWithTag("mc_intervalo", useUnmergedTree = true).assertExists()
    }

    @Test
    fun elCatalogoSeAbreYAtrasVuelveALaCalculadora() {
        regla.onNodeWithTag("boton_modulos").performClick()
        regla.onNodeWithTag("pantalla_catalogo").assertIsDisplayed()
        regla.onNodeWithTag("modulo_raices").assertIsDisplayed()
        regla.runOnUiThread { regla.activity.onBackPressedDispatcher.onBackPressed() }
        regla.waitForIdle()
        regla.onNodeWithTag("editor_propio").assertIsDisplayed()
    }
}
