package es.rafael.calcnumerica.nativa

import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import es.rafael.calcnumerica.nativa.datos.Paleta
import es.rafael.calcnumerica.nativa.dominio.Exponente
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

/**
 * Fase 29A, el piloto en la interfaz real: el formulario se pliega al calcular y vuelve al tocar su resumen, el resultado va antes que el
 * veredicto, la barra con la Calculadora sigue arriba, el carrusel de gráficas y los ajustes nuevos (paleta, exponentes y «Rellena y calcula»).
 */
@RunWith(AndroidJUnit4::class)
class PilotoUiTest {
    private val regla = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val cadena: RuleChain = RuleChain.outerRule(SesionLimpia()).around(regla)

    private val sesion get() = ApplicationProvider.getApplicationContext<CalculadoraApp>().sesion

    private fun existe(etiqueta: String) = regla.onAllNodesWithTag(etiqueta, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun abrir(modulo: String, pantalla: String) {
        regla.onNodeWithTag("boton_modulos").performClick()
        regla.onNodeWithTag(modulo).performScrollTo().performClick()
        regla.onNodeWithTag(pantalla).assertIsDisplayed()
    }

    private fun esperarResultado(sufijo: String) {
        regla.waitUntil(30_000) { existe("tarjeta_resultado_$sufijo") }
        regla.waitForIdle()
    }

    @Test
    fun alCalcularElFormularioSePliegaYVuelveAlTocarSuResumen() {
        abrir("modulo_raices", "pantalla_raices")
        // fase 30A: con el formulario vacío los ejemplos van arriba (Fase30AUiTest); con algo escrito, como siempre:
        regla.enFormulario("rz_funcion").performTextReplacement("x^2-2")
        // los ejemplos van debajo de Calcular (no al principio de la pantalla), plegados en una línea; al desplegarlos, en varias líneas, todos a la
        // vista sin deslizar a lo ancho. Las dos posiciones con el mismo desplazamiento de la pantalla
        assertFalse("los ejemplos se ven sin desplegarlos", existe("rz_ej_kepler"))
        val fila = regla.onNodeWithTag("fila_ejemplos").performScrollTo().getUnclippedBoundsInRoot()
        val calcular = regla.onNodeWithTag("rz_calcular").getUnclippedBoundsInRoot()
        assertTrue("los ejemplos no van debajo de Calcular: $fila frente a $calcular", fila.top >= calcular.bottom)
        assertTrue("los ejemplos plegados ocupan más de una línea: $fila", fila.bottom - fila.top <= 60.dp)
        regla.onNodeWithTag("seccion_ejemplos").performClick()
        val abierta = regla.onNodeWithTag("fila_ejemplos").getUnclippedBoundsInRoot()
        for (ej in listOf("rz_ejemplo", "rz_ej_kepler", "rz_ej_interes", "rz_ej_punto_fijo", "rz_ej_triple", "rz_ej_todas", "rz_ej_polo", "rz_ej_sin_signo")) {
            val b = regla.onNodeWithTag(ej).getUnclippedBoundsInRoot()
            assertTrue("$ej se sale a lo ancho: $b frente a $abierta", b.left >= abierta.left - 0.5.dp && b.right <= abierta.right + 0.5.dp)
        }
        // al elegir uno, se vuelven a plegar
        regla.tocarEjemplo("rz_ejemplo")
        assertFalse("los ejemplos siguen desplegados tras elegir uno", existe("rz_ej_interes"))
        regla.enFormulario("rz_calcular").performScrollTo().performClick()
        esperarResultado("rz")
        assertFalse("el formulario sigue abierto", existe("rz_funcion"))
        regla.onNodeWithTag("formulario_resumen").assertIsDisplayed().assertTextContains("x^3-2*x-5", substring = true)
        // sin desplazarse: la raíz y su veredicto están en pantalla, la raíz primero
        val valor = regla.onNodeWithTag("texto_valor_rz").assertIsDisplayed().getBoundsInRoot()
        val veredicto = regla.onNodeWithTag("estado_resultado_rz").assertIsDisplayed().getBoundsInRoot()
        assertTrue("el veredicto va después del resultado", valor.bottom <= veredicto.top)
        // la barra de la app, con la Calculadora, siempre arriba
        regla.onNodeWithTag("barra_calculadora").assertIsDisplayed()
        // «Cambiar los datos» abre el formulario con lo escrito
        regla.onNodeWithTag("formulario_editar").assertIsDisplayed().performClick()
        regla.enFormulario("rz_funcion").performScrollTo().assertTextContains("x^3-2*x-5", substring = true)
        // un ejemplo también lo abre (para ver lo que rellena)
        regla.onNodeWithTag("cabecera_calcular").performClick()
        esperarResultado("rz")
        regla.waitUntil(5_000) { existe("formulario_resumen") }
        regla.tocarEjemplo("rz_ej_todas")
        regla.enFormulario("rz_funcion").performScrollTo().assertTextContains("sin(x)", substring = true)
    }

    @Test
    fun elVeredictoSeDespliegaEnCuantoMeFioYUnErrorNoPliegaElFormulario() {
        abrir("modulo_raices", "pantalla_raices")
        regla.tocarEjemplo("rz_ej_kepler")
        regla.enFormulario("rz_calcular").performScrollTo().performClick()
        esperarResultado("rz")
        regla.onNodeWithTag("veredicto_resumen_rz", useUnmergedTree = true).assertTextContains("Newton", substring = true)
        assertFalse(existe("calidad_resultado_rz"))
        regla.onNodeWithTag("veredicto_rz").performScrollTo().performClick()
        regla.onNodeWithTag("calidad_resultado_rz").performScrollTo().assertIsDisplayed()
        regla.onNodeWithTag("interpretacion_rz").assertTextContains("f se anula", substring = true) // fase 30A: «La ecuación se cumple en x = …: f se anula ahí…»
        regla.onNodeWithTag("formulario_resumen").performScrollTo()
        // un fallo instructivo: el polo de tan x. El formulario no se pliega (hay que cambiar algo)
        regla.onNodeWithTag("formulario_resumen").performClick()
        regla.tocarEjemplo("rz_ej_polo")
        regla.enFormulario("rz_calcular").performScrollTo().performClick()
        regla.waitUntil(30_000) { existe("texto_error_rz") }
        regla.enFormulario("rz_funcion").performScrollTo().assertIsDisplayed()
        regla.onNodeWithTag("estado_resultado_rz").performScrollTo().assertTextContains("Sin resultado", substring = true)
    }

    @Test
    fun elCarruselCambiaDeGraficaYSeAmplia() {
        abrir("modulo_raices", "pantalla_raices")
        regla.tocarEjemplo("rz_ejemplo")
        regla.enFormulario("rz_calcular").performScrollTo().performClick()
        esperarResultado("rz")
        val antes = regla.enFormulario("rz_grafica_residuo").performScrollTo().getUnclippedBoundsInRoot()
        regla.onNodeWithTag("ampliar_rz").performClick()
        regla.waitForIdle()
        val ampliada = regla.onNodeWithTag("rz_grafica_residuo").getUnclippedBoundsInRoot()
        assertTrue("ampliar no la hizo más alta: $antes → $ampliada", ampliada.bottom - ampliada.top > (antes.bottom - antes.top) * 1.3f)
        regla.onNodeWithTag("ampliar_rz").performClick()
        regla.onNodeWithTag("pestana_rz_grafica_funcion").performScrollTo().performClick()
        regla.waitForIdle()
        regla.enFormulario("rz_grafica_funcion").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun conLasGraficasUnaDebajoDeOtraNoHayCarrusel() {
        regla.onNodeWithTag("boton_perfil").performClick()
        regla.onNodeWithTag("menu_ajustes").performClick()
        regla.onNodeWithTag("aj_graficas_apiladas").performScrollTo().performClick()
        regla.waitUntil(5_000) { !sesion.ajustes.value.graficasEnCarrusel }
        regla.onNodeWithTag("boton_volver").performClick()
        abrir("modulo_raices", "pantalla_raices")
        regla.tocarEjemplo("rz_ejemplo")
        regla.enFormulario("rz_calcular").performScrollTo().performClick()
        esperarResultado("rz")
        assertFalse(existe("carrusel_rz"))
        assertFalse(existe("pestana_rz_grafica_funcion"))
        regla.enFormulario("rz_grafica_funcion").performScrollTo().assertIsDisplayed()
        regla.enFormulario("rz_grafica_residuo").performScrollTo().assertIsDisplayed()
        // las dos posiciones con el mismo desplazamiento de la pantalla; desde la 30E, la intuitiva (la función) va primero
        val residuo = regla.onNodeWithTag("rz_grafica_residuo").getUnclippedBoundsInRoot()
        val funcion = regla.onNodeWithTag("rz_grafica_funcion").getUnclippedBoundsInRoot()
        assertTrue("las dos gráficas no van una debajo de otra: $funcion, $residuo", residuo.top >= funcion.bottom)
    }

    @Test
    fun laAyudaDeLaPantallaEstaTrasElIconoInfo() {
        abrir("modulo_mecanica", "pantalla_mecanica")
        assertFalse(existe("ayuda_pantalla"))
        regla.onNodeWithTag("boton_ayuda_pantalla").performClick()
        regla.onNodeWithTag("ayuda_pantalla").assertIsDisplayed().assertTextContains("péndulo", substring = true)
    }

    @Test
    fun losAjustesNuevosPaletaExponentesYRellenaYCalcula() {
        regla.onNodeWithTag("boton_perfil").performClick()
        regla.onNodeWithTag("menu_ajustes").performClick()
        regla.onNodeWithTag("aj_paleta_verde_petroleo").performScrollTo().performClick()
        regla.onNodeWithTag("aj_exponente_potencia").performScrollTo().performClick()
        regla.onNodeWithTag("aj_ejemplo_calcula").performScrollTo().performClick()
        regla.waitUntil(5_000) { sesion.ajustes.value.ejemploCalcula }
        assertEquals(Paleta.VERDE_PETROLEO, sesion.ajustes.value.paleta)
        assertEquals(Exponente.POTENCIA, sesion.ajustes.value.formato.exponente)
        regla.onNodeWithTag("aj_numeros_ejemplo").assertTextContains("×10", substring = true)
        // con «Rellena y calcula», tocar un ejemplo ya da el resultado
        regla.onNodeWithTag("boton_volver").performClick()
        abrir("modulo_raices", "pantalla_raices")
        regla.tocarEjemplo("rz_ej_interes")
        esperarResultado("rz")
        regla.onNodeWithTag("texto_valor_rz").assertTextContains("0,0717734625", substring = true)
    }
}
