package es.rafael.calcnumerica.nativa

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import es.rafael.calcnumerica.core.common.Nivel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

/**
 * Niveles de uso en la app real (PLAN 15A): una instalación nueva empieza en Simple; el catálogo, los menús de métodos y los tipos de gráfico
 * ofrecen solo lo del nivel; el nivel se cambia en el catálogo, es del proyecto y cambiarlo no borra nada.
 */
@RunWith(AndroidJUnit4::class)
class NivelesUiTest {
    private val regla = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val cadena: RuleChain = RuleChain.outerRule(SesionLimpia(Nivel.SIMPLE)).around(regla)

    private val sesion get() = ApplicationProvider.getApplicationContext<CalculadoraApp>().sesion

    private fun existe(etiqueta: String) = regla.onAllNodesWithTag(etiqueta, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun abrirCatalogo() {
        regla.onNodeWithTag("boton_modulos").performClick()
        regla.onNodeWithTag("pantalla_catalogo").assertIsDisplayed()
    }

    private fun nivel(n: Nivel) {
        regla.onNodeWithTag("nivel_${n.name.lowercase()}").performScrollTo().performClick()
        regla.waitUntil(5_000) { sesion.proyectoActivo.value.nivel == n }
        regla.waitForIdle()
    }

    @Test
    fun unaInstalacionNuevaVeSoloLoSimpleYElNivelSeCambiaEnElCatalogo() {
        assertEquals(Nivel.SIMPLE, sesion.proyectoActivo.value.nivel)
        abrirCatalogo()
        for (m in listOf("calculadora", "raices", "derivadas", "integrales", "graficos", "matrices", "sistemas", "interpolacion", "explorador", "conversor")) {
            assertTrue("falta $m en Simple", existe("modulo_$m"))
        }
        for (m in listOf("optimizacion", "edo", "proyectos", "cuaderno", "laboratorios", "practicas", "diagnostico")) assertFalse("sobra $m en Simple", existe("modulo_$m"))
        regla.onNodeWithTag("cat_mas").performScrollTo().assertIsDisplayed()
        nivel(Nivel.INTERMEDIO)
        assertTrue(existe("modulo_optimizacion") && existe("modulo_proyectos") && existe("modulo_cuaderno"))
        assertFalse(existe("modulo_practicas"))
        nivel(Nivel.AVANZADO)
        assertTrue(existe("modulo_practicas") && existe("modulo_diagnostico") && existe("modulo_especializados"))
        assertFalse("con Avanzado no hay nada más que añadir", existe("cat_mas"))
        nivel(Nivel.SIMPLE)
        assertFalse(existe("modulo_optimizacion"))
    }

    @Test
    fun conNivelSimpleRaicesNoOfreceLoAvanzadoNiElLaboratorioYConAvanzadoSi() {
        abrirCatalogo()
        regla.onNodeWithTag("modulo_raices").performScrollTo().performClick()
        regla.onNodeWithTag("pantalla_raices").assertIsDisplayed()
        assertFalse(existe("rz_laboratorio"))
        regla.onNodeWithTag("rz_metodo").performScrollTo().performClick()
        assertTrue(existe("rz_metodo_biseccion") && existe("rz_metodo_brent") && existe("rz_metodo_todas_las_raices"))
        assertFalse(existe("rz_metodo_toms748") || existe("rz_metodo_halley") || existe("rz_metodo_newton_modificado"))
        regla.onNodeWithTag("rz_metodo_brent").performClick()
        regla.onNodeWithTag("boton_volver").performClick()
        nivel(Nivel.AVANZADO)
        regla.onNodeWithTag("modulo_raices").performScrollTo().performClick()
        regla.onNodeWithTag("rz_laboratorio").performScrollTo().assertIsDisplayed()
        regla.onNodeWithTag("rz_metodo").performScrollTo().performClick()
        assertTrue(existe("rz_metodo_toms748") && existe("rz_metodo_halley"))
    }

    @Test
    fun conNivelSimpleGraficosSoloTieneCartesianas() {
        abrirCatalogo()
        regla.onNodeWithTag("modulo_graficos").performScrollTo().performClick()
        regla.onNodeWithTag("pantalla_graficos").assertIsDisplayed()
        assertTrue(existe("grafico_modo_CARTESIANAS"))
        assertFalse(existe("grafico_modo_PARAMETRICAS") || existe("grafico_modo_POLARES") || existe("grafico_modo_IMPLICITAS") || existe("grafico_modo_CONTORNO"))
        regla.onNodeWithTag("boton_volver").performClick()
        nivel(Nivel.INTERMEDIO)
        regla.onNodeWithTag("modulo_graficos_avanzados").performScrollTo().performClick() // abre Gráficos
        regla.onNodeWithTag("pantalla_graficos").assertIsDisplayed()
        assertTrue(existe("grafico_modo_PARAMETRICAS") && existe("grafico_modo_CONTORNO"))
    }

    @Test
    fun elNivelEsDelProyectoYCambiarloNoBorraNada() {
        runBlocking {
            sesion.definir("a = 7")
            sesion.definir("f(x) = x^2")
        }
        abrirCatalogo()
        nivel(Nivel.AVANZADO)
        nivel(Nivel.SIMPLE)
        nivel(Nivel.INTERMEDIO)
        assertEquals(listOf("a"), sesion.definiciones.value.variables.map { it.nombre })
        assertEquals(listOf("f"), sesion.definiciones.value.funciones.map { it.nombre })
        // otro proyecto empieza con el nivel del abierto y luego lleva el suyo
        val original = sesion.proyectoActivo.value.id
        runBlocking { sesion.crearProyecto("Otro") }
        regla.waitForIdle()
        assertEquals(Nivel.INTERMEDIO, sesion.proyectoActivo.value.nivel)
        nivel(Nivel.AVANZADO)
        runBlocking { sesion.cambiarProyecto(original) }
        regla.waitUntil(5_000) { existe("modulo_cuaderno") && !existe("modulo_practicas") } // el catálogo sigue al proyecto abierto
        assertEquals(Nivel.INTERMEDIO, sesion.proyectoActivo.value.nivel)
        assertEquals(7.0, (sesion.definiciones.value.variables.first().valor as es.rafael.calcnumerica.core.common.Valor.Escalar).valor, 0.0)
    }

    @Test
    fun laPaginaDeEspecializadosAbreElModuloDeCadaMetodo() {
        abrirCatalogo()
        nivel(Nivel.AVANZADO)
        regla.onNodeWithTag("modulo_especializados").performScrollTo().performClick()
        regla.onNodeWithTag("pantalla_especializados").assertIsDisplayed()
        regla.onNodeWithTag("es_opt_sqp").performScrollTo().performClick()
        regla.onNodeWithTag("pantalla_optimizacion").assertIsDisplayed()
        regla.onNodeWithTag("boton_volver").performClick()
        regla.onNodeWithTag("es_toms748").performScrollTo().performClick()
        regla.onNodeWithTag("pantalla_raices").assertIsDisplayed()
    }
}
