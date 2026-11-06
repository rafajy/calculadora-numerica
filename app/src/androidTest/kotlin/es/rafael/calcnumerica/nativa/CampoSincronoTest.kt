package es.rafael.calcnumerica.nativa

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import es.rafael.calcnumerica.nativa.ui.componentes.CampoTexto
import es.rafael.calcnumerica.nativa.ui.theme.CalculadoraTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Los campos de los módulos (`CampoTexto`) toman su texto de un ViewModel que contesta con retraso (un `StateFlow`): el eco atrasado de una
 * pulsación no debe pisar a las siguientes, y un cambio de fuera («Ejemplo», cargar una variable) sí debe entrar.
 */
@RunWith(AndroidJUnit4::class)
class CampoSincronoTest {
    @get:Rule
    val regla = createComposeRule()

    private val texto = mutableStateOf("")
    private val enviados = ArrayList<String>()

    private fun montar() {
        regla.setContent { CalculadoraTheme { CampoTexto("Función", texto.value, "campo") { enviados.add(it) } } }
    }

    private fun campo() = regla.onNodeWithTag("campo")

    @Test
    fun elEcoAtrasadoDeUnaPulsacionNoPisaLasSiguientes() {
        montar()
        for (c in "exp(x)") campo().performTextInput(c.toString())
        campo().assertTextEquals("Función", "exp(x)", includeEditableText = true)
        assertEquals(listOf("e", "ex", "exp", "exp(", "exp(x", "exp(x)"), enviados)
        for (t in enviados.toList()) {
            texto.value = t
            regla.waitForIdle()
            campo().assertTextEquals("Función", "exp(x)", includeEditableText = true)
        }
        campo().performTextInput("^2")
        campo().assertTextEquals("Función", "exp(x)^2", includeEditableText = true)
    }

    @Test
    fun unCambioDeFueraEntraEnElCampoYSeguirEscribiendoFunciona() {
        montar()
        campo().performTextInput("a")
        regla.waitForIdle()
        texto.value = "a"
        regla.waitForIdle()
        texto.value = "sin(x)" // «Ejemplo» o cargar una variable
        regla.waitForIdle()
        campo().assertTextEquals("Función", "sin(x)", includeEditableText = true)
        campo().performTextInput("+1")
        campo().assertTextEquals("Función", "sin(x)+1", includeEditableText = true)
        // reemplazar todo el texto (lo que hacen las pruebas de interfaz de los módulos) sigue funcionando
        campo().performTextReplacement("x^2")
        campo().assertTextEquals("Función", "x^2", includeEditableText = true)
        assertEquals("x^2", enviados.last())
    }
}
