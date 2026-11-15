package es.rafael.calcnumerica.nativa

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import es.rafael.calcnumerica.core.common.Valor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

/** El módulo Iteraciones en la interfaz real (fase 19H). */
@RunWith(AndroidJUnit4::class)
class IteracionesUiTest {
    private val regla = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val cadena: RuleChain = RuleChain.outerRule(SesionLimpia()).around(regla)

    private fun existe(etiqueta: String) = regla.onAllNodesWithTag(etiqueta, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun texto(etiqueta: String): String =
        regla.onNodeWithTag(etiqueta, useUnmergedTree = true).fetchSemanticsNode().config.getOrElse(SemanticsProperties.Text) { emptyList() }.joinToString { it.text }

    private fun abrir() {
        regla.onNodeWithTag("boton_modulos").performClick()
        regla.onNodeWithTag("modulo_iteraciones").performScrollTo().performClick()
        regla.onNodeWithTag("pantalla_iteraciones").assertIsDisplayed()
    }

    private fun calcular() {
        regla.onNodeWithTag("cabecera_calcular").performClick()
        regla.waitUntil(60_000) { existe("tarjeta_resultado_it") || existe("it_error_entrada") }
    }

    @Test
    fun laOrbitaDeLaLogisticaLlegaAlCicloDosQueSeGuardaEnUnaVariable() {
        abrir()
        regla.onNodeWithTag("it_ejemplo").performScrollTo().performClick()
        calcular()
        val ciclo = texto("it_ciclo")
        assertTrue(ciclo, "período 2" in ciclo && "0,513" in ciclo && "0,799" in ciclo && "estable" in ciclo)
        assertTrue(texto("it_lyapunov"), "negativo" in texto("it_lyapunov"))
        assertTrue(texto("it_fijo_0"), "inestable" in texto("it_fijo_0"))
        assertTrue(texto("it_fijo_1"), "0,6875" in texto("it_fijo_1"))
        regla.onNodeWithTag("it_grafica_telarana").performScrollTo().assertIsDisplayed()
        regla.onNodeWithTag("it_grafica_serie").performScrollTo().assertIsDisplayed()
        // la salida «Ciclo» (la 3.ª) se guarda como un vector
        regla.onNodeWithTag("boton_guardar_it_2").performScrollTo().performClick()
        regla.onNodeWithTag("campo_nombre_variable").performTextReplacement("c2")
        regla.onNodeWithTag("boton_guardar_confirmar").performClick()
        val sesion = ApplicationProvider.getApplicationContext<CalculadoraApp>().sesion
        regla.waitUntil(5_000) { sesion.interprete.valorDe("c2") != null }
        val v = sesion.interprete.valorDe("c2") as Valor.Vector
        assertEquals(2, v.tamano)
        assertEquals(0.5130445095326298, v[0], 1e-12)
        // una órbita que escapa da un error, no un resultado
        regla.onNodeWithTag("it_funcion").performScrollTo().performTextReplacement("x^2")
        regla.onNodeWithTag("it_x0").performScrollTo().performTextReplacement("2")
        calcular()
        regla.waitUntil(10_000) { existe("texto_error_it") }
        assertTrue(texto("texto_error_it"), "escapa" in texto("texto_error_it"))
    }

    @Test
    fun elDiagramaDeBifurcacionDiceDondeCambiaElPeriodoYPideElParametro() {
        abrir()
        regla.onNodeWithTag("it_op_bifurcacion").performScrollTo().performClick()
        regla.onNodeWithTag("it_ejemplo").performScrollTo().performClick()
        calcular()
        val cambio = texto("it_cambio_0")
        assertTrue(cambio, "de 1 a 2" in cambio)
        regla.onNodeWithTag("it_grafica_bifurcacion").performScrollTo().assertIsDisplayed()
        regla.onNodeWithTag("it_grafica_lyapunov").performScrollTo().assertIsDisplayed()
        // sin r no hay diagrama: el error señala la función
        regla.onNodeWithTag("it_funcion").performScrollTo().performTextReplacement("cos(x)")
        calcular()
        assertTrue(texto("it_error_entrada"), "parámetro r" in texto("it_error_entrada"))
    }
}
