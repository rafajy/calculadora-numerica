package es.rafael.calcnumerica.nativa

import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import es.rafael.calcnumerica.nativa.ui.Formularios
import es.rafael.calcnumerica.nativa.ui.RecordarFormulario
import es.rafael.calcnumerica.nativa.ui.raices.EntradaRaices
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Restaurar tras un cierre (PLAN 15B): lo escrito vuelve cuando el ViewModel es NUEVO (Android mató el proceso), y no pisa nada cuando el ViewModel
 * es el mismo (volver a la pantalla, girar el móvil). Un fallo real hallado con las pruebas de caja negra: al volver de la Ayuda, el editor de la
 * calculadora se restauraba vacío y borraba el ejemplo recién insertado.
 */
@RunWith(AndroidJUnit4::class)
class RecordarFormularioTest {
    @get:Rule
    val regla = createComposeRule()

    /** Hace de ViewModel: guarda la entrada del formulario. */
    private class ViewModelFalso {
        var entrada by mutableStateOf(EntradaRaices())
    }

    @Test
    fun conElMismoViewModelNoSePisaNada() {
        val probador = StateRestorationTester(regla)
        val vm = ViewModelFalso() // sobrevive al giro, como un ViewModel
        probador.setContent { RecordarFormulario(vm.entrada, Formularios.RAICES, vm) { vm.entrada = it } }
        vm.entrada = vm.entrada.copy(funcion = "x^2 - 7")
        regla.waitForIdle()
        // otra pantalla escribe algo nuevo (la Ayuda en el editor) y se vuelve: no se restaura lo viejo encima
        vm.entrada = vm.entrada.copy(funcion = "insertado")
        probador.emulateSavedInstanceStateRestore()
        regla.waitForIdle()
        assertEquals("insertado", vm.entrada.funcion)
    }

    @Test
    fun conUnViewModelNuevoVuelveLoEscrito() {
        val probador = StateRestorationTester(regla)
        var vm: ViewModelFalso? = null
        probador.setContent {
            // un ViewModel que NO sobrevive (como tras matar el proceso): uno nuevo, vacío, en cada composición desde cero
            val propio = remember { ViewModelFalso() }.also { vm = it }
            RecordarFormulario(propio.entrada, Formularios.RAICES, propio) { propio.entrada = it }
        }
        val primero = vm!!
        primero.entrada = primero.entrada.copy(funcion = "x^2 - 7", a = "1")
        regla.waitForIdle()
        probador.emulateSavedInstanceStateRestore()
        regla.waitForIdle()
        assertTrue("debería ser otro ViewModel", vm !== primero)
        assertEquals(EntradaRaices(funcion = "x^2 - 7", a = "1"), vm.entrada)
    }
}
