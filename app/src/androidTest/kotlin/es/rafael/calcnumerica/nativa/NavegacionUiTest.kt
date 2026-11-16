package es.rafael.calcnumerica.nativa

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import es.rafael.calcnumerica.core.common.Nivel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

/**
 * La barra fija y la búsqueda (fase 16A) en la app real: desde la calculadora y desde un módulo se va a cualquier sitio; el nivel se cambia en la
 * barra; la búsqueda abre módulos, inserta funciones y abre la Ayuda en su sección.
 */
@RunWith(AndroidJUnit4::class)
class NavegacionUiTest {
    private val regla = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val cadena: RuleChain = RuleChain.outerRule(SesionLimpia(Nivel.SIMPLE)).around(regla)

    private val sesion get() = ApplicationProvider.getApplicationContext<CalculadoraApp>().sesion

    private fun existe(etiqueta: String) = regla.onAllNodesWithTag(etiqueta, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun buscar(texto: String) {
        regla.onNodeWithTag("barra_buscar").performClick()
        regla.onNodeWithTag("bus_campo").performTextReplacement(texto)
        regla.waitForIdle()
    }

    /** Un resultado de la búsqueda (su fila tiene la etiqueta `bus_resultado_N`). */
    private val esResultado = SemanticsMatcher("es un resultado") { n -> n.config.getOrNull(SemanticsProperties.TestTag)?.startsWith("bus_resultado_") == true }

    /** Pulsa el primer resultado cuyo título (o detalle) contiene [texto] (y, si se da, cuya acción es [accion]: «Abrir» o «Insertar»). */
    private fun elegir(texto: String, accion: String? = null) {
        var m = esResultado and hasText(texto, substring = true)
        if (accion != null) m = m and hasText(accion)
        regla.onAllNodes(m).onFirst().performScrollTo().performClick()
    }

    @Test
    fun laBarraLlevaAVariablesFuncionesModulosYDeVueltaALaCalculadora() {
        regla.onNodeWithTag("barra_calculadora").assertIsSelected()
        regla.onNodeWithTag("barra_variables").performClick()
        regla.onNodeWithTag("pestana_variables").assertIsSelected()
        regla.onNodeWithTag("barra_variables").assertIsSelected()
        regla.onNodeWithTag("barra_funciones").performClick()
        regla.onNodeWithTag("pestana_funciones").assertIsSelected()
        regla.onNodeWithTag("boton_modulos").performClick()
        regla.onNodeWithTag("pantalla_catalogo").assertIsDisplayed()
        regla.onNodeWithTag("modulo_raices").performScrollTo().performClick()
        regla.onNodeWithTag("pantalla_raices").assertIsDisplayed()
        // desde un módulo, la misma barra: a la calculadora de un toque
        regla.onNodeWithTag("barra_calculadora").performClick()
        regla.onNodeWithTag("boton_calcular_arriba").assertIsDisplayed()
        // y «Volver» (en la fila del título) vuelve a donde se estaba
        regla.onNodeWithTag("boton_modulos").performClick()
        regla.onNodeWithTag("modulo_derivadas").performScrollTo().performClick()
        regla.onNodeWithTag("boton_volver").performClick()
        regla.onNodeWithTag("pantalla_catalogo").assertIsDisplayed()
    }

    @Test
    fun elNivelSeCambiaDesdeLaBarra() {
        regla.onNodeWithTag("barra_nivel").performClick()
        regla.onNodeWithTag("barra_nivel_avanzado").performClick()
        regla.waitUntil(5_000) { sesion.proyectoActivo.value.nivel == Nivel.AVANZADO }
        regla.onNodeWithTag("boton_modulos").performClick()
        assertTrue(existe("modulo_practicas"))
        regla.onNodeWithTag("barra_nivel").performClick()
        regla.onNodeWithTag("barra_nivel_simple").performClick()
        regla.waitUntil(5_000) { !existe("modulo_practicas") }
        assertEquals(Nivel.SIMPLE, sesion.proyectoActivo.value.nivel)
    }

    @Test
    fun laBusquedaAbreUnModuloPorUnMetodoEInsertaUnaFuncion() {
        buscar("simpson")
        elegir("Simpson")
        regla.onNodeWithTag("pantalla_integrales").assertIsDisplayed()
        // una función de la calculadora se inserta en el editor
        buscar("determinante")
        elegir("det(A)", accion = "Insertar") // el método «Determinante det(A)» de Matrices también sale, y ese se abre
        regla.onNodeWithTag("editor_texto").assertTextEquals("det(")
    }

    @Test
    fun loDeNivelesSuperioresSeVeAparteYLaAyudaSeAbreEnSuSeccion() {
        // Filon (no TOMS 748, que desde la fase 19A también nombran solve y su sección de la Ayuda, visibles en Simple)
        buscar("filon")
        assertTrue("con nivel Simple, Filon no sale de entrada", !existe("bus_resultado_0"))
        regla.onNodeWithTag("bus_mas_niveles").performClick()
        regla.onNodeWithTag("bus_resultado_0").assertIsDisplayed()
        // una sección de la Ayuda
        buscar("vectores y matrices")
        elegir("Vectores y matrices")
        regla.onNodeWithTag("pantalla_ayuda").assertIsDisplayed()
        regla.onNodeWithTag("ay_ejemplo_matrices_0").performScrollTo().assertIsDisplayed()
        // y una variable del proyecto
        regla.runOnIdle { kotlinx.coroutines.runBlocking { sesion.definir("precio = 2.5") } }
        buscar("precio")
        elegir("precio", accion = "Insertar")
        regla.onNodeWithTag("editor_texto").assertTextEquals("precio")
    }

    /** Fase 20A: el ⋮ de un módulo es el de la calculadora: recientes (en la calculadora), Ajustes, Ayuda y perfil de teclado. */
    @Test
    fun elMenuDeUnModuloEsElDeLaCalculadora() {
        regla.onNodeWithTag("boton_modulos").performClick()
        regla.onNodeWithTag("modulo_raices").performScrollTo().performClick()
        regla.onNodeWithTag("boton_perfil").performClick()
        regla.onNodeWithTag("perfil_algebra").performClick()
        regla.waitUntil(5_000) { sesion.ajustes.value.perfilTeclado == "ALGEBRA" }
        regla.onNodeWithTag("pantalla_raices").assertIsDisplayed()
        regla.onNodeWithTag("boton_perfil").performClick()
        regla.onNodeWithTag("menu_ayuda").performClick()
        regla.onNodeWithTag("pantalla_ayuda").assertIsDisplayed()
        regla.onNodeWithTag("boton_perfil").performClick()
        regla.onNodeWithTag("menu_ajustes").performClick()
        regla.onNodeWithTag("pantalla_ajustes").assertIsDisplayed()
        regla.onNodeWithTag("boton_perfil").performClick()
        regla.onNodeWithTag("menu_recientes").performClick()
        regla.onNodeWithTag("panel_recientes").assertIsDisplayed()
        regla.onNodeWithTag("boton_calcular_arriba").assertExists()
    }
}
