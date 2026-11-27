package es.rafael.calcnumerica.nativa

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Nivel
import es.rafael.calcnumerica.nativa.dominio.Modulo
import es.rafael.calcnumerica.nativa.ui.nombreRes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

/**
 * Fase 29B en la app real: el catálogo por campos (todo, con lo de nivel Avanzado, sin cambiar el nivel del proyecto), los favoritos y recientes
 * arriba y la búsqueda por método, que abre el módulo con ese método elegido.
 */
@RunWith(AndroidJUnit4::class)
class CatalogoCamposUiTest {
    private val regla = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val cadena: RuleChain = RuleChain.outerRule(SesionLimpia(Nivel.SIMPLE)).around(regla)

    private val sesion get() = ApplicationProvider.getApplicationContext<CalculadoraApp>().sesion

    private fun existe(etiqueta: String) = regla.onAllNodesWithTag(etiqueta, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun abrirCatalogo() {
        regla.onNodeWithTag("boton_modulos").performClick()
        regla.onNodeWithTag("pantalla_catalogo").assertIsDisplayed()
    }

    private fun volverAlCatalogo() {
        regla.onNodeWithTag("boton_volver").performClick()
        regla.waitUntil(5_000) { existe("pantalla_catalogo") }
    }

    @Test
    fun porCampoSeVeTodoEnAvanzadoYAlVolverPorNivelElNivelEsElDeAntes() {
        abrirCatalogo()
        assertFalse("Optimización es de Intermedio", existe("modulo_optimizacion"))
        regla.onNodeWithTag("cat_orden_campo").performScrollTo().performClick()
        regla.waitUntil(5_000) { sesion.ajustes.value.catalogoPorCampo }
        regla.onNodeWithTag("cat_nota_campo").performScrollTo().assertTextContains("Simple", substring = true)
        // los campos van plegados; al abrir uno, sus módulos, también los de niveles superiores
        assertFalse(existe("modulo_optimizacion"))
        regla.onNodeWithTag("campo_no_lineales").performScrollTo().assertTextContains("(2)", substring = true).performClick()
        regla.onNodeWithTag("modulo_optimizacion").performScrollTo().performClick()
        regla.waitUntil(5_000) { existe("pantalla_optimizacion") }
        // dentro, todo lo de Avanzado: la barra dice Avanzado, pero el proyecto sigue en Simple
        assertTrue("la barra no dice Avanzado", regla.onNodeWithTag("barra_nivel").fetchSemanticsNode().config.toString().contains("Avanzado"))
        assertEquals(Nivel.SIMPLE, sesion.proyectoActivo.value.nivel)
        volverAlCatalogo()
        // elegir un nivel es volver a la vista por nivel
        regla.onNodeWithTag("nivel_simple").performScrollTo().performClick()
        regla.waitUntil(5_000) { !sesion.ajustes.value.catalogoPorCampo }
        regla.onNodeWithTag("nivel_simple").performScrollTo().assertIsDisplayed()
        assertFalse("Optimización vuelve a no verse en Simple", existe("modulo_optimizacion"))
        assertEquals(Nivel.SIMPLE, sesion.proyectoActivo.value.nivel)
    }

    @Test
    fun losFavoritosYLosRecientesVanArriba() {
        abrirCatalogo()
        assertFalse(existe("fav_modulo_integrales") || existe("rec_modulo_raices"))
        // sin favoritos, una línea dice cómo marcarlos
        regla.onNodeWithTag("cat_como_favorito").assertIsDisplayed()
        regla.onNodeWithTag("favorito_integrales").performScrollTo().performClick()
        regla.waitUntil(5_000) { sesion.favoritos.value == listOf(Modulo.INTEGRALES) }
        regla.onNodeWithTag("fav_modulo_integrales").performScrollTo().assertIsDisplayed()
        // abrir Raíces la pone en recientes
        regla.onNodeWithTag("modulo_raices").performScrollTo().performClick()
        regla.waitUntil(5_000) { existe("pantalla_raices") }
        volverAlCatalogo()
        // los recientes van plegados en una línea: se despliegan
        regla.waitUntil(5_000) { existe("cat_recientes") }
        regla.onNodeWithTag("cat_recientes").performScrollTo().performClick()
        regla.waitUntil(5_000) { existe("rec_modulo_raices") }
        // desde recientes se abre el módulo
        regla.onNodeWithTag("rec_modulo_raices").performScrollTo().performClick()
        regla.waitUntil(5_000) { existe("pantalla_raices") }
        volverAlCatalogo()
        // quitar la estrella (en su fila de la lista)
        regla.onNodeWithTag("favorito_integrales").performScrollTo().performClick()
        regla.waitUntil(5_000) { sesion.favoritos.value.isEmpty() }
        assertFalse(existe("fav_modulo_integrales"))
    }

    @Test
    fun buscarNewtonLlevaARaicesConNewton() {
        regla.onNodeWithTag("barra_buscar").performClick()
        regla.onNodeWithTag("bus_campo").performTextInput("Newton")
        regla.waitForIdle()
        // el primero que es el Newton-Raphson de Raíces
        val nombre = regla.activity.getString(R.string.metodo_newton)
        val indice = (0 until 60).first { i -> existe("bus_resultado_$i") && regla.onNodeWithTag("bus_resultado_$i").fetchSemanticsNode().config.toString().let { it.contains(nombre) && it.contains("Raíces") } }
        regla.onNodeWithTag("bus_resultado_$indice").performScrollTo().performClick()
        regla.waitUntil(5_000) { existe("pantalla_raices") }
        regla.enFormulario("rz_metodo").performScrollTo().assertTextContains(nombre, substring = true)
        assertTrue(sesion.tomarMetodo(Modulo.RAICES) == null)
        // y «dogleg» abre los sistemas no lineales con dogleg
        regla.onNodeWithTag("barra_buscar").performClick()
        // la búsqueda vuelve con lo escrito antes: se sustituye
        regla.onNodeWithTag("bus_campo").performTextReplacement("dogleg")
        regla.waitForIdle()
        // es de Intermedio y el proyecto, Simple: se piden los de los demás niveles
        if (!existe("bus_resultado_0")) regla.onNodeWithTag("bus_mas_niveles").performScrollTo().performClick()
        regla.onAllNodesWithTag("bus_resultado_0").onFirst().performClick()
        regla.waitUntil(5_000) { existe("pantalla_no_lineales") }
        regla.waitForIdle()
        assertTrue(sesion.tomarMetodo(Modulo.SISTEMAS) == null)
        val dogleg = regla.activity.getString(MetodoId.NOLINEAL_DOGLEG.nombreRes())
        assertTrue("no queda elegido el dogleg", regla.onAllNodesWithText(dogleg, substring = true).fetchSemanticsNodes().isNotEmpty())
    }
}
