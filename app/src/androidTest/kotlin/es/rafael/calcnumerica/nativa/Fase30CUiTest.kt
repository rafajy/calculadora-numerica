package es.rafael.calcnumerica.nativa

import androidx.compose.ui.test.assertContentDescriptionContains
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performFirstLinkClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

/**
 * Fase 30C (usabilidad, lenguaje y catálogo) en la app real: el catálogo en tarjetas con icono, tarea y métodos (y la rejilla de iconos); la
 * tarea de cada módulo arriba de su formulario, con el glosario en los métodos; «Precisión alta: tolerancia 1e-10» en los campos y en el resumen
 * de las opciones; y, en un módulo sin interpretación propia, la frase de precisión y el veredicto sin jerga.
 */
@RunWith(AndroidJUnit4::class)
class Fase30CUiTest {
    private val regla = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val cadena: RuleChain = RuleChain.outerRule(SesionLimpia()).around(regla)

    private val sesion get() = ApplicationProvider.getApplicationContext<CalculadoraApp>().sesion

    private fun existe(etiqueta: String) = regla.onAllNodesWithTag(etiqueta, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun abrir(modulo: String) {
        regla.onNodeWithTag("boton_modulos").performClick()
        regla.onNodeWithTag("modulo_$modulo").performScrollTo().performClick()
    }

    @Test
    fun elCatalogoTieneTarjetasConIconoTareaYMetodos() {
        regla.onNodeWithTag("boton_modulos").performClick()
        regla.onNodeWithTag("modulo_integrales").performScrollTo()
            .assertTextContains("Integrales", substring = true)
            .assertTextContains("Calcula el área bajo una curva", substring = true)
            .assertTextContains("adaptativos", substring = true)
        assertTrue("falta el icono del módulo", existe("icono_modulo_integrales"))
        // la vista compacta es una rejilla de iconos
        regla.runOnIdle { kotlinx.coroutines.runBlocking { sesion.cambiarAjustes { it.copy(catalogoCompacto = true) } } }
        regla.waitForIdle()
        regla.onNodeWithTag("modulo_raices").performScrollTo().assertIsDisplayed()
        assertTrue("falta el icono en la rejilla", existe("icono_modulo_raices"))
    }

    @Test
    fun cadaModuloDiceSuTareaYExplicaLosTerminosDeSusMetodos() {
        abrir("derivadas")
        regla.onNodeWithTag("tarea_modulo", useUnmergedTree = true).assertTextContains("pendiente", substring = true)
        regla.onNodeWithTag("metodos_modulo", useUnmergedTree = true).assertTextContains("jacobiano", substring = true)
        assertTrue(existe("icono_modulo_derivadas"))
        // «Diferencias finitas» es el primer término de la línea de métodos: se explica al tocarlo
        regla.onNodeWithTag("metodos_modulo", useUnmergedTree = true).performFirstLinkClick()
        regla.onNodeWithTag("glosario_def").assertIsDisplayed().assertTextContains("derivada", substring = true)
        regla.onNodeWithTag("glosario_cerrar").performClick()
    }

    @Test
    fun laToleranciaDiceSuSentidoYElResultadoSuPrecisionConPalabras() {
        abrir("integrales")
        // plegadas: el resumen ya dice el sentido delante del valor
        regla.onNodeWithTag("opciones_resumen", useUnmergedTree = true).assertTextContains("Precisión alta: tolerancia relativa 1e-10", substring = true)
        regla.onNodeWithTag("opciones_metodo").performScrollTo().performClick()
        regla.onNodeWithTag("ig_tol_rel_precision", useUnmergedTree = true).performScrollTo().assertTextContains("Precisión alta: tolerancia 1e-10")
        // la tolerancia absoluta 0 no se usa: no dice nada
        assertTrue(!existe("ig_tol_abs_precision"))
        regla.tocarEjemplo("ig_ejemplo")
        regla.onNodeWithTag("ig_calcular").performScrollTo().performClick()
        regla.waitUntil(30_000) { existe("tarjeta_resultado_ig") }
        // sin interpretación propia: la de precisión, con el error estimado y la tolerancia escritos
        regla.onNodeWithTag("interpretacion_ig", useUnmergedTree = true).performScrollTo()
            .assertTextContains("Precisión: ±", substring = true).assertTextContains("tolerancia relativa", substring = true)
        // el veredicto dice cómo se comprobó en palabras llanas, con el nombre técnico entre paréntesis
        regla.onNodeWithTag("veredicto_resumen_ig", useUnmergedTree = true).assertTextContains("comprobado", substring = true)
        // A-010: el error estimado, en la rejilla de métricas que sigue al veredicto (con su nombre también para TalkBack)
        regla.onNodeWithTag("metrica_error_ig").assertTextContains("± ", substring = true).assertContentDescriptionContains("Error estimado: ±", substring = true)
    }
}
