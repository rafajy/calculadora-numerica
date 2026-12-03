package es.rafael.calcnumerica.nativa

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import es.rafael.calcnumerica.nativa.datos.AjustesApp
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

/**
 * Fase 30B (usabilidad, entrada y navegación) en la app real: estados vacíos con un ejemplo de un toque, búsquedas sugeridas, «Mis datos» desde
 * Inicio, la barra compacta y el recorrido con globos.
 */
@RunWith(AndroidJUnit4::class)
class Fase30BUiTest {
    private val regla = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val cadena: RuleChain = RuleChain.outerRule(SesionLimpia()).around(regla)

    private val sesion get() = ApplicationProvider.getApplicationContext<CalculadoraApp>().sesion

    private fun existe(etiqueta: String) = regla.onAllNodesWithTag(etiqueta, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun ajustar(cambio: (AjustesApp) -> AjustesApp) {
        regla.runOnIdle { kotlinx.coroutines.runBlocking { sesion.cambiarAjustes(cambio) } }
        regla.waitForIdle()
    }

    @Test
    fun variablesYFuncionesVaciasCreanSuEjemploConUnToque() {
        regla.onNodeWithTag("barra_variables").performClick()
        regla.onNodeWithTag("vacio_sin_variables").assertIsDisplayed()
        regla.onNodeWithTag("sin_variables_boton").performClick()
        regla.waitUntil(5_000) { existe("variable_a") }
        assertFalse("ya no está vacía", existe("vacio_sin_variables"))
        regla.onNodeWithTag("pestana_funciones").performClick()
        regla.onNodeWithTag("sin_funciones_boton").performScrollTo().performClick()
        regla.waitUntil(5_000) { existe("funcion_f") }
    }

    @Test
    fun buscarSugiereBusquedasQueDanResultados() {
        regla.onNodeWithTag("barra_buscar").performClick()
        regla.onNodeWithTag("vacio_bus_vacio").assertIsDisplayed()
        regla.onNodeWithTag("bus_sugerencia_0").performScrollTo().performClick()
        regla.onNodeWithTag("bus_campo").assertTextContains("raíces", substring = true)
        regla.waitUntil(5_000) { existe("bus_resultado_0") }
    }

    @Test
    fun inicioLlevaAMisDatosYDeAhiACadaLista() {
        regla.onNodeWithTag("barra_inicio").performClick()
        regla.onNodeWithTag("ini_mis_datos").performScrollTo().performClick()
        regla.onNodeWithTag("pantalla_mis_datos").assertIsDisplayed()
        regla.onNodeWithTag("md_variables_n", useUnmergedTree = true).assertTextEquals("0")
        regla.onNodeWithTag("md_funciones").performClick()
        regla.onNodeWithTag("pantalla_variables").assertIsDisplayed()
        regla.onNodeWithTag("vacio_sin_funciones").assertIsDisplayed()
    }

    @Test
    fun laBarraCompactaLlevaMisDatosYDejaBuscarYElNivelEnElMenu() {
        assertTrue(existe("barra_variables"))
        ajustar { it.copy(barraCompacta = true) }
        assertFalse("en la compacta, Variables va dentro de Mis datos", existe("barra_variables"))
        assertFalse(existe("barra_buscar"))
        regla.onNodeWithTag("barra_mis_datos").performClick()
        regla.onNodeWithTag("pantalla_mis_datos").assertIsDisplayed()
        regla.onNodeWithTag("boton_perfil").performClick()
        regla.onNodeWithTag("menu_nivel_simple").assertIsDisplayed()
        regla.onNodeWithTag("menu_buscar").performClick()
        regla.onNodeWithTag("pantalla_busqueda").assertIsDisplayed()
    }

    @Test
    fun elRecorridoSeñalaLaBarraYTermina() {
        regla.onNodeWithTag("barra_inicio").performClick()
        regla.onNodeWithTag("ini_recorrido").performScrollTo().performClick()
        regla.onNodeWithTag("recorrido").assertIsDisplayed()
        regla.onNodeWithTag("recorrido_paso").assertTextContains("Paso 1 de", substring = true)
        regla.onNodeWithTag("recorrido_titulo").assertTextEquals("Inicio")
        // en Inicio no están el editor ni «Calcular»: esos pasos se saltan; se llega al final y se cierra
        var vueltas = 0
        while (existe("recorrido_saltar") && vueltas++ < 20) regla.onNodeWithTag("recorrido_siguiente").performClick()
        regla.onNodeWithTag("recorrido_titulo").assertTextEquals("¡Listo!")
        regla.onNodeWithTag("recorrido_siguiente").performClick()
        assertFalse(existe("recorrido"))
    }

    @Test
    fun desdeAjustesAtrasLoCierraYEnLaCalculadoraSeñalaElEditorYCalcular() {
        regla.onNodeWithTag("boton_perfil").performClick()
        regla.onNodeWithTag("menu_ajustes").performClick()
        regla.onNodeWithTag("aj_recorrido").performScrollTo().performClick()
        regla.onNodeWithTag("recorrido").assertIsDisplayed()
        Espresso.pressBack()
        regla.waitForIdle()
        assertFalse("Atrás cierra el recorrido", existe("recorrido"))
        regla.onNodeWithTag("pantalla_ajustes").assertIsDisplayed()
        // en la calculadora (donde lo abre la bienvenida), el editor y «Calcular» también son pasos
        regla.onNodeWithTag("barra_calculadora").performClick()
        regla.waitUntil(5_000) { existe("editor_propio") }
        regla.runOnIdle { ApplicationProvider.getApplicationContext<CalculadoraApp>().recorrido.empezar() }
        val vistos = textos()
        assertTrue(vistos, "Aquí se escribe" in vistos && "|Calcular|" in vistos)
    }

    private fun textos(): String {
        val r = StringBuilder("|")
        var vueltas = 0
        while (existe("recorrido") && vueltas++ < 20) {
            r.append(regla.onNodeWithTag("recorrido_titulo").fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsProperties.Text].joinToString()).append('|')
            regla.onNodeWithTag("recorrido_siguiente").performClick()
        }
        return r.toString()
    }
}
