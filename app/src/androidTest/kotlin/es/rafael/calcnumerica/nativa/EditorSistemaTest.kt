package es.rafael.calcnumerica.nativa

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import es.rafael.calcnumerica.nativa.ui.calculadora.EditorExpresion
import es.rafael.calcnumerica.nativa.ui.calculadora.TextoEditable
import es.rafael.calcnumerica.nativa.ui.theme.CalculadoraTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * El campo del teclado de Android del editor (fase 2A) frente a un ViewModel que contesta CON RETRASO (un `StateFlow` llega a la composición
 * un instante después): antes, una pulsación rápida se perdía porque el eco atrasado de la anterior pisaba el texto del campo.
 */
@RunWith(AndroidJUnit4::class)
class EditorSistemaTest {
    @get:Rule
    val regla = createComposeRule()

    private val editor = mutableStateOf(TextoEditable("", 0))
    private val enviados = ArrayList<Pair<String, Int>>()

    private fun montar() {
        regla.setContent {
            CalculadoraTheme {
                EditorExpresion(editor.value, tecladoSistema = true, onCursor = {}, onTexto = { t, c -> enviados.add(t to c) }, onCalcular = {})
            }
        }
    }

    private fun campo() = regla.onNodeWithTag("editor_sistema")

    @Test
    fun unaPulsacionRapidaNoSePierdeAunqueElEcoLlegueTarde() {
        montar()
        campo().performTextInput("s")
        campo().performTextInput("i")
        campo().performTextInput("n")
        campo().assertTextEquals("sin")
        assertEquals(listOf("s", "si", "sin"), enviados.map { it.first })
        // llegan los ecos del ViewModel, ATRASADOS y en orden: ninguno debe pisar el texto del campo
        for ((t, c) in enviados.toList()) {
            editor.value = TextoEditable(t, c)
            regla.waitForIdle()
            campo().assertTextEquals("sin")
        }
        // y se sigue escribiendo con normalidad
        campo().performTextInput("(")
        campo().assertTextEquals("sin(")
    }

    @Test
    fun unCambioDeFueraComoUnaTeclaPropiaOUnDeshacerSiEntraEnElCampo() {
        montar()
        campo().performTextInput("ab")
        regla.waitForIdle()
        editor.value = TextoEditable("ab", 2)
        regla.waitForIdle()
        // el usuario pulsa una tecla de la calculadora (otro origen) y el ViewModel cambia el texto
        editor.value = TextoEditable("ab7", 3)
        regla.waitForIdle()
        campo().assertTextEquals("ab7")
        // un deshacer devuelve un texto que antes se había escrito con el teclado del sistema: también entra
        editor.value = TextoEditable("ab", 2)
        regla.waitForIdle()
        campo().assertTextEquals("ab")
        editor.value = TextoEditable("", 0)
        regla.waitForIdle()
        campo().assertTextEquals("")
    }

    @Test
    fun soloSeEnvianLosCambiosRealesAlViewModel() {
        montar()
        campo().performTextInput("x")
        regla.waitForIdle()
        assertEquals(1, enviados.size)
        // un eco idéntico no genera un envío nuevo
        editor.value = TextoEditable("x", 1)
        regla.waitForIdle()
        assertEquals(1, enviados.size)
    }
}
