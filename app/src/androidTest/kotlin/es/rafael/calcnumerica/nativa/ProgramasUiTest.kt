package es.rafael.calcnumerica.nativa

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import es.rafael.calcnumerica.core.common.Nivel
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

/** «Programas» (fase 27J) en la interfaz real: la bisección de ejemplo se ejecuta y se usa en la calculadora; el paso a paso muestra la tabla. */
@RunWith(AndroidJUnit4::class)
class ProgramasUiTest {
    private val regla = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val cadena: RuleChain = RuleChain.outerRule(SesionLimpia()).around(regla)

    private val sesion get() = ApplicationProvider.getApplicationContext<CalculadoraApp>().sesion

    private fun hayTexto(t: String) = regla.onAllNodesWithText(t, substring = true).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun laBiseccionSeEjecutaYSeUsaEnLaCalculadora() {
        runBlocking { sesion.cambiarNivel(Nivel.AVANZADO) }
        regla.onNodeWithTag("boton_modulos").performClick()
        regla.onNodeWithTag("modulo_programas").performScrollTo().performClick()
        regla.onNodeWithTag("pantalla_programas").assertIsDisplayed()
        regla.onNodeWithTag("pg_calcular").performScrollTo().performClick()
        regla.waitUntil(30_000) { hayTexto("Devuelve 2,094551") }
        regla.onNodeWithTag("pg_guardado_0").performScrollTo().assertIsDisplayed()
        regla.onNodeWithTag("seccion_ejemplos").performScrollTo().performClick()
        regla.onNodeWithTag("pg_ej_armonica").performScrollTo().performClick()
        regla.onNodeWithTag("pg_calcular").performScrollTo().performClick()
        regla.waitUntil(30_000) { hayTexto("Devuelve 2,28333") }
        regla.onNodeWithTag("pg_traza").performScrollTo().assertIsDisplayed()
        // el programa guardado se llama desde la calculadora
        val r = sesion.interprete.ejecutar("biseccion(2, 3, 1e-10)")
        assertTrue(r is es.rafael.calcnumerica.core.common.Resultado.Exito)
    }
}
