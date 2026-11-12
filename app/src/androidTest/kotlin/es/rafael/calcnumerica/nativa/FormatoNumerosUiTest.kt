package es.rafael.calcnumerica.nativa

import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.nativa.dominio.FormatoActual
import es.rafael.calcnumerica.nativa.dominio.FormatoNumeros
import es.rafael.calcnumerica.nativa.dominio.Notacion
import es.rafael.calcnumerica.nativa.ui.teclado.DisposicionTeclado
import es.rafael.calcnumerica.nativa.ui.teclado.FamiliaTeclas
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

/** Formato de números configurable (fase 17A): se elige en Ajustes, cambia lo que se ve al momento y no toca la precisión interna. */
@RunWith(AndroidJUnit4::class)
class FormatoNumerosUiTest {
    private val regla = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val cadena: RuleChain = RuleChain.outerRule(SesionLimpia()).around(regla)

    private val sesion get() = ApplicationProvider.getApplicationContext<CalculadoraApp>().sesion

    @After
    fun despues() {
        FormatoActual.formato = FormatoNumeros() // las pruebas siguientes del mismo proceso esperan el formato de siempre
    }

    private fun pulsar(etiqueta: String) {
        val filas = DisposicionTeclado.filas(FamiliaTeclas.TRIG)
        for ((i, fila) in filas.withIndex()) for ((j, t) in fila.withIndex()) {
            if (i >= DisposicionTeclado.FILAS_CIENTIFICAS && t.etiqueta == etiqueta) {
                regla.onNodeWithTag("tecla_${i}_$j").performClick()
                return
            }
        }
        throw AssertionError("no hay tecla fija «$etiqueta»")
    }

    private fun esperarSalida(texto: String) = regla.waitUntil(30_000) {
        try {
            regla.onNodeWithTag("salida_simple").assertTextContains(texto, substring = true)
            true
        } catch (e: AssertionError) {
            false
        }
    }

    @Test
    fun cambiarLasCifrasYElSeparadorCambiaLoQueSeVePeroNoElValor() {
        "1÷7".forEach { pulsar(it.toString()) }
        regla.onNodeWithTag("boton_calcular_arriba").performClick()
        esperarSalida("0,14285714285714285")
        // Ajustes → Números: 4 cifras y punto decimal
        regla.onNodeWithTag("boton_perfil").performClick()
        regla.onNodeWithTag("menu_ajustes").performClick()
        regla.onNodeWithTag("aj_cifras_4").performScrollTo().performClick()
        regla.onNodeWithTag("aj_separador_punto").performScrollTo().performClick()
        regla.onNodeWithTag("aj_numeros_ejemplo").performScrollTo().assertTextContains("π = 3.142", substring = true)
        regla.onNodeWithTag("aj_notacion_ingenieria").performScrollTo().performClick()
        regla.onNodeWithTag("aj_numeros_ejemplo").assertTextContains("1.235E6", substring = true)
        regla.onNodeWithTag("aj_notacion_automatica").performScrollTo().performClick()
        regla.waitUntil(5_000) { sesion.ajustes.value.formato == FormatoNumeros(4, Notacion.AUTOMATICA, comaDecimal = false) }
        // de vuelta en la calculadora, el mismo resultado con el formato nuevo
        regla.onNodeWithTag("boton_volver").performClick()
        regla.onNodeWithTag("salida_simple").assertTextContains("0.1429", substring = true)
        assertEquals(false, regla.onNodeWithTag("salida_simple").fetchSemanticsNode().config.toString().contains("0.14285"))
        // por dentro sigue siendo 1/7 con todos sus dígitos
        assertEquals(1.0 / 7.0, (sesion.interprete.contexto.ans as Valor.Escalar).valor, 0.0)
    }
}
