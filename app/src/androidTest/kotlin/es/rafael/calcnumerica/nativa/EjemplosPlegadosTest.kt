package es.rafael.calcnumerica.nativa

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

/**
 * Fase 20E: en los seis módulos con varios ejemplos, los ejemplos no están al comienzo: van plegados («Ejemplos (N)», cerrada al empezar) después del
 * botón Calcular, y al abrir la sección y elegir uno se rellena el formulario (y, desde la fase 29C, la sección se vuelve a plegar).
 */
@RunWith(AndroidJUnit4::class)
class EjemplosPlegadosTest {
    private val regla = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val cadena: RuleChain = RuleChain.outerRule(SesionLimpia()).around(regla)

    private fun existe(etiqueta: String) = regla.onAllNodesWithTag(etiqueta, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun abrirModulo(modulo: String) {
        regla.onNodeWithTag("boton_modulos").performClick()
        regla.onNodeWithTag("modulo_$modulo").performScrollTo().performClick()
    }

    /** Comprueba la pantalla abierta: sección cerrada, después de [calcular], y que [ejemplo] sale al abrirla. */
    private fun comprobar(calcular: String, ejemplo: String) {
        regla.waitUntil(5_000) { existe("seccion_ejemplos") }
        assertFalse("$ejemplo se ve sin abrir la sección", existe(ejemplo))
        // las dos medidas con el mismo desplazamiento de la pantalla
        regla.onNodeWithTag("seccion_ejemplos").performScrollTo()
        regla.waitForIdle()
        val boton = regla.onNodeWithTag(calcular).getUnclippedBoundsInRoot()
        val seccion = regla.onNodeWithTag("seccion_ejemplos").getUnclippedBoundsInRoot()
        // fase 30A/30D: con el formulario vacío, «Empieza con un ejemplo» va arriba (también plegado); con datos, después de Calcular
        if (existe("ejemplos_arriba")) assertTrue("con el formulario vacío los ejemplos van arriba: $seccion, $boton", seccion.bottom <= boton.top)
        else assertTrue("los ejemplos van antes que $calcular: $seccion, $boton", seccion.top >= boton.bottom)
        regla.onNodeWithTag("seccion_ejemplos").performClick()
        assertTrue("$ejemplo no sale al abrir la sección", existe(ejemplo))
        // fase 29C: al elegir uno, la sección se vuelve a plegar
        regla.onNodeWithTag(ejemplo).performScrollTo().performClick()
        if (existe("fila_ejemplos")) assertFalse("la sección sigue abierta tras elegir $ejemplo", existe(ejemplo))
    }

    @Test
    fun enLosSeisModulosLosEjemplosVanPlegadosDespuesDeCalcular() {
        abrirModulo("optimizacion")
        comprobar("ot_calcular", "ot_ej_silla")
        regla.enFormulario("ot_funcion").performScrollTo().assertTextContains("x^2 - y^2", substring = true)
        abrirModulo("edo")
        comprobar("ed_calcular", "ed_ej_oscilador")
        regla.enFormulario("ed_ecuaciones").performScrollTo().assertTextContains("y'' = -y", substring = true)
        abrirModulo("contorno")
        comprobar("ct_calcular", "ct_ej_parabola")
        abrirModulo("integrales_multiples")
        comprobar("mu_calcular", "mu_ej_bola")
        abrirModulo("graficos_3d")
        comprobar("td_dibujar", "td_ej_helice")
        abrirModulo("sistemas")
        regla.enFormulario("ss_ir_no_lineales").performScrollTo().performClick()
        comprobar("nl_calcular", "nl_ej_doble")
    }
}
