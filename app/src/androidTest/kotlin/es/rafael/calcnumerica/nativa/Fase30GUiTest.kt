package es.rafael.calcnumerica.nativa

import android.appwidget.AppWidgetManager
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import es.rafael.calcnumerica.nativa.widget.TeclaMini
import es.rafael.calcnumerica.nativa.widget.WidgetCalculadora
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

/**
 * Fase 30G (usabilidad) en la app real: «¿Qué hago aquí?» en tres pasos desde el ⋮ de cualquier pantalla, la Ayuda con buscador e índice, Ajustes
 * por secciones con iconos, «Lectura fácil» y el widget de la pantalla de inicio.
 */
@RunWith(AndroidJUnit4::class)
class Fase30GUiTest {
    private val regla = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val cadena: RuleChain = RuleChain.outerRule(SesionLimpia()).around(regla)

    private val app get() = ApplicationProvider.getApplicationContext<CalculadoraApp>()

    private fun existe(etiqueta: String) = regla.onAllNodesWithTag(etiqueta, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun menu(opcion: String) {
        regla.onNodeWithTag("boton_perfil").performClick()
        regla.onNodeWithTag(opcion).performClick()
    }

    @Test
    fun queHagoAquiEnUnModuloDiceSuTareaEnTresPasosYLlevaALaAyuda() {
        regla.onNodeWithTag("boton_modulos").performClick()
        regla.onNodeWithTag("modulo_raices").performScrollTo().performClick()
        menu("menu_que_hago")
        regla.onNodeWithTag("que_hago_dialogo").assertIsDisplayed()
        for (k in 0..2) assertTrue("falta el paso ${k + 1}", existe("que_hago_paso_$k"))
        assertFalse(existe("que_hago_paso_3"))
        // el primer paso dice para qué sirve el módulo
        assertTrue(regla.onAllNodesWithText("Para qué sirve", substring = true).fetchSemanticsNodes().isNotEmpty())
        regla.onNodeWithTag("que_hago_ayuda").performClick()
        regla.waitUntil(5_000) { existe("pantalla_ayuda") }
    }

    @Test
    fun laAyudaTieneBuscadorEIndice() {
        menu("menu_ayuda")
        regla.onNodeWithTag("ay_indice").assertIsDisplayed()
        regla.onNodeWithTag("ay_buscar").performTextInput("zzqqxx")
        regla.onNodeWithTag("ay_sin_resultados").assertIsDisplayed()
        regla.onNodeWithTag("ay_buscar_borrar").performClick()
        assertFalse(existe("ay_sin_resultados"))
        regla.onNodeWithTag("ay_indice").assertIsDisplayed()
    }

    @Test
    fun ajustesVaPorSeccionesConIconoYUnIndiceQueLlevaACadaUna() {
        // en Sencillo, el nivel siguiente añade módulos (en Avanzado ya se ve todo)
        kotlinx.coroutines.runBlocking { app.sesion.cambiarNivel(es.rafael.calcnumerica.core.common.Nivel.SIMPLE) }
        menu("menu_ajustes")
        for (s in listOf("uso", "aspecto", "resultados", "ayudas", "teclado", "limites", "app")) assertTrue("falta la sección $s", existe("aj_seccion_$s"))
        // rft 4: las secciones, en un desplegable
        regla.onNodeWithTag("aj_indice").performClick()
        regla.onNodeWithTag("aj_ir_app").performClick()
        regla.waitForIdle()
        regla.onNodeWithTag("aj_version").assertIsDisplayed()
        // el nivel ya no enumera unos 40 módulos: dice cuántos y la lista va a un toque
        regla.onNodeWithTag("aj_nivel_cuales").performScrollTo().performClick()
        assertTrue(existe("aj_nivel_lista"))
    }

    @Test
    fun conLecturaFacilLaTarjetaDejaSoloLaCifraLaFraseYElVeredicto() {
        menu("menu_ajustes")
        regla.onNodeWithTag("aj_lectura_facil").performScrollTo().performClick()
        regla.waitUntil(5_000) { app.sesion.ajustes.value.lecturaFacil }
        regla.onNodeWithTag("boton_volver").performClick()
        regla.onNodeWithTag("boton_modulos").performClick()
        regla.onNodeWithTag("modulo_integrales").performScrollTo().performClick()
        regla.tocarEjemplo("ig_ejemplo")
        regla.enFormulario("ig_calcular").performScrollTo().performClick()
        regla.waitUntil(30_000) { existe("tarjeta_resultado_ig") }
        assertTrue(existe("texto_valor_ig"))
        assertTrue(existe("banda_veredicto_ig"))
        // lo demás, plegado en «Más datos del resultado»
        assertFalse("las losetas deben ir plegadas", existe("losetas_ig"))
        regla.onNodeWithTag("mas_datos_ig").performScrollTo().performClick()
        regla.waitForIdle()
        assertTrue(existe("losetas_ig") || existe("carrusel_ig"))
    }

    @Test
    fun elWidgetEstaRegistradoYCalcula() {
        val proveedores = AppWidgetManager.getInstance(app).installedProviders.map { it.provider.className }
        assertTrue("el widget no está registrado: $proveedores", proveedores.any { it.endsWith(".widget.WidgetCalculadora") })
        // un widget de prueba (sin ponerlo en la pantalla): 2 + 3 =
        val id = 987_654
        try {
            for (t in listOf(TeclaMini.D2, TeclaMini.MAS, TeclaMini.D3, TeclaMini.IGUAL)) WidgetCalculadora.pulsar(app, id, t)
            assertEquals("5", WidgetCalculadora.estado(app, id).resultado)
            assertEquals("2+3", WidgetCalculadora.estado(app, id).expresion)
        } finally {
            WidgetCalculadora().onDeleted(app, intArrayOf(id))
        }
        assertEquals("", WidgetCalculadora.estado(app, id).expresion)
    }
}
