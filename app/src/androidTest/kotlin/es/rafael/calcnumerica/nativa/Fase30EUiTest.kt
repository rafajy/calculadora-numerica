package es.rafael.calcnumerica.nativa

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

/**
 * Fase 30E (usabilidad, resultados y gráficas) en la app real, con un resultado de Raíces: la gráfica intuitiva primero y pestañas cortas con el
 * título completo encima; las acciones como botones con icono de al menos 48 dp; y «¿Cuánto me fío?», que se despliega (con su animación).
 */
@RunWith(AndroidJUnit4::class)
class Fase30EUiTest {
    private val regla = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val cadena: RuleChain = RuleChain.outerRule(SesionLimpia()).around(regla)

    private fun existe(etiqueta: String) = regla.onAllNodesWithTag(etiqueta, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun calcularRaiz() {
        regla.onNodeWithTag("boton_modulos").performClick()
        regla.onNodeWithTag("modulo_raices").performScrollTo().performClick()
        regla.tocarEjemplo("rz_ejemplo")
        regla.onNodeWithTag("rz_calcular").performScrollTo().performClick()
        regla.waitUntil(30_000) { existe("tarjeta_resultado_rz") }
    }

    @Test
    fun laGraficaIntuitivaVaPrimeroConSuTituloEntero() {
        calcularRaiz()
        // sin tocar nada, la que se ve es la de la función (la intuitiva); el residuo es la segunda pestaña
        regla.onNodeWithTag("rz_grafica_funcion").performScrollTo().assertIsDisplayed()
        assertFalse(existe("rz_grafica_residuo"))
        val funcion = regla.onNodeWithTag("pestana_rz_grafica_funcion").getUnclippedBoundsInRoot()
        val residuo = regla.onNodeWithTag("pestana_rz_grafica_residuo").getUnclippedBoundsInRoot()
        assertTrue("la pestaña de la función va antes", funcion.top < residuo.top || funcion.left < residuo.left)
        // la pestaña, corta y sin cortar; el título completo, con su leyenda, encima de la gráfica
        regla.onNodeWithTag("pestana_rz_grafica_funcion").assertTextContains("La función y las iteraciones")
        regla.onNodeWithTag("titulo_grafica_rz", useUnmergedTree = true).assertTextContains("la línea verde es la raíz", substring = true)
        regla.onNodeWithTag("pestana_rz_grafica_residuo").performClick()
        regla.onNodeWithTag("titulo_grafica_rz", useUnmergedTree = true).assertTextContains("escala logarítmica", substring = true)
    }

    @Test
    fun lasAccionesSonBotonesConIconoYLaCalidadSeDespliega() {
        calcularRaiz()
        for (accion in listOf("boton_guardar_rz", "boton_pdf_rz", "boton_copiar_rz", "abrir_en_rz")) {
            val b = regla.onNodeWithTag(accion).performScrollTo().assertIsDisplayed().getUnclippedBoundsInRoot()
            assertTrue("$accion mide menos de 48 dp de alto", b.bottom - b.top >= 47.5.dp)
            assertTrue("$accion no tiene icono", existe("icono_$accion"))
        }
        assertFalse(existe("calidad_resultado_rz"))
        regla.onNodeWithTag("veredicto_rz").performScrollTo().performClick()
        regla.onNodeWithTag("calidad_resultado_rz").performScrollTo().assertIsDisplayed()
    }
}
