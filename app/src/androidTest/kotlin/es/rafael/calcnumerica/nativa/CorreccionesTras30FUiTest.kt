package es.rafael.calcnumerica.nativa

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import kotlin.math.abs

/**
 * Las correcciones pedidas al probar la 30E y la 30F en el móvil (rlg.txt, 2026-12-04), en la app real: la versión en Ajustes, «Datos del
 * cálculo» de Series, «Exportar CSV» que dice qué exporta, Epidemias como los demás módulos, las listas largas compactas, la gráfica del «Paso a
 * paso» que no se mueve, el ✕ que borra un campo y los nombres de la barra en todos los tamaños.
 */
@RunWith(AndroidJUnit4::class)
class CorreccionesTras30FUiTest {
    private val regla = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val cadena: RuleChain = RuleChain.outerRule(SesionLimpia()).around(regla)

    private val sesion get() = ApplicationProvider.getApplicationContext<CalculadoraApp>().sesion

    private fun existe(etiqueta: String) = regla.onAllNodesWithTag(etiqueta, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun cuantos(prefijo: Regex) = regla.onAllNodes(androidx.compose.ui.test.SemanticsMatcher("etiqueta $prefijo") { n ->
        n.config.getOrNull(SemanticsProperties.TestTag)?.let { prefijo.matches(it) } == true
    }, useUnmergedTree = true).fetchSemanticsNodes().size

    private fun texto(etiqueta: String): String =
        regla.onNodeWithTag(etiqueta, useUnmergedTree = true).fetchSemanticsNode().config[SemanticsProperties.Text].joinToString("") { it.text }

    private fun abrir(modulo: String) {
        regla.onNodeWithTag("boton_modulos").performClick()
        regla.onNodeWithTag("modulo_$modulo").performScrollTo().performClick()
    }

    @Test
    fun ajustesDiceLaVersionInstalada() {
        regla.onNodeWithTag("boton_perfil").performClick()
        regla.onNodeWithTag("menu_ajustes").performClick()
        regla.onNodeWithTag("aj_version").performScrollTo().assertIsDisplayed().assertTextContains("Versión instalada", substring = true)
    }

    @Test
    fun losDatosDelCalculoDeUnLimiteNoMezclanElTerminoDeLaSerieYVanConPuntoYComa() {
        abrir("series")
        regla.enFormulario("sr_termino").performScrollTo().performTextReplacement("1/k^2")
        regla.enFormulario("sr_op_limite").performScrollTo().performClick()
        regla.enFormulario("sr_funcion").performScrollTo().performTextReplacement("sin(x)/x")
        regla.enFormulario("sr_punto").performScrollTo().performTextReplacement("0")
        regla.onNodeWithTag("cabecera_calcular").performClick()
        regla.waitUntil(30_000) { existe("formulario_resumen") }
        val resumen = regla.onNodeWithTag("formulario_resumen").fetchSemanticsNode().config[SemanticsProperties.Text].joinToString(" ") { it.text }
        assertTrue(resumen, "sin(x)/x" in resumen && "1/k^2" !in resumen)
        assertTrue("separados por punto y coma: $resumen", ";" in resumen && "·" !in resumen)
    }

    @Test
    fun conVariasTablasUnSoloExportarCsvConUnMenuQueLasNombra() {
        abrir("schrodinger")
        regla.enFormulario("sch_calcular").performScrollTo().performClick()
        regla.waitUntil(60_000) { existe("acciones_resultado_sch") }
        // antes salían 7 «Exportar CSV» iguales; ahora uno con su menú
        assertEquals(0, cuantos(Regex("boton_csv_sch_\\d+")))
        regla.onNodeWithTag("boton_csv_sch").performScrollTo().performClick()
        assertTrue("el menú nombra cada tabla", cuantos(Regex("boton_csv_sch_\\d+")) >= 2)
    }

    @Test
    fun epidemiasAbreConLosEjemplosArribaYDibujaEnElCarrusel() {
        abrir("epidemias")
        assertTrue("al abrir el módulo, los ejemplos van arriba", existe("ejemplos_arriba"))
        regla.enFormulario("ep_calcular").performScrollTo().performClick()
        regla.waitUntil(60_000) { existe("tarjeta_resultado_ep") }
        assertTrue("las gráficas, en el carrusel común", existe("carrusel_ep"))
        assertTrue(existe("pestana_ep_grafica_principal"))
    }

    @Test
    fun elUltimoFotogramaDeUnAutomataSaleCompactoYEnteroAUnToque() {
        abrir("tejido")
        regla.enFormulario("te_calcular").performScrollTo().performClick()
        regla.waitUntil(60_000) { existe("tarjeta_resultado_te") }
        // las salidas: la tabla del crecimiento, los tamaños de los grupos y el último fotograma (una matriz de miles de números)
        val k = (1..4).firstOrNull { existe("texto_valor_te_${it}_completa") }
        assertTrue("la matriz del último fotograma tiene «Ver la lista completa»", k != null)
        val boton = "texto_valor_te_${k}_completa"
        // la loseta entera es un nodo (nombre, valor y botón): su texto, sin la lista entera
        val loseta = regla.onNodeWithTag("texto_valor_te_$k").fetchSemanticsNode().config[SemanticsProperties.Text].joinToString(" ") { it.text }
        assertTrue(loseta, loseta.length < 400)
        regla.onNodeWithTag(boton, useUnmergedTree = true).performScrollTo().performClick()
        regla.onNodeWithTag(boton).assertTextContains("Ver menos")
    }

    @Test
    fun laGraficaDelPasoAPasoNoSeMueveAlCambiarDePaso() {
        abrir("optimizacion")
        regla.enFormulario("ot_calcular").performScrollTo().performClick()
        regla.waitUntil(60_000) { existe("seccion_pasos_ot") }
        regla.onNodeWithTag("seccion_pasos_ot").performScrollTo().performClick()
        regla.waitUntil(5_000) { existe("paso_grafica_ot") }
        fun distancia() = regla.onNodeWithTag("paso_grafica_ot").getUnclippedBoundsInRoot().top - regla.onNodeWithTag("paso_numero_ot", useUnmergedTree = true).getUnclippedBoundsInRoot().top
        val primera = distancia()
        for (boton in listOf("paso_siguiente_ot", "paso_siguiente_ot", "paso_ultimo_ot", "paso_primero_ot")) {
            regla.onNodeWithTag(boton).performScrollTo().performClick()
            regla.waitForIdle()
            assertTrue("la gráfica se ha movido tras $boton: ${distancia()} frente a $primera", abs((distancia() - primera).value) < 0.5f)
        }
    }

    @Test
    fun elAspaBorraElCampoEnteroDeUnaVez() {
        regla.onNodeWithTag("boton_modulos").performClick()
        assertFalse("sin nada escrito no hay ✕", existe("cat_buscar_borrar"))
        regla.onNodeWithTag("cat_buscar").performTextInput("integral")
        regla.onNodeWithTag("cat_buscar_borrar").assertIsDisplayed().performClick()
        val escrito = regla.onNodeWithTag("cat_buscar").fetchSemanticsNode().config.getOrNull(SemanticsProperties.EditableText)?.text.orEmpty()
        assertEquals("", escrito)
    }

    @Test
    fun losNombresDeLaBarraSalenTambienConLaInterfazAmpliada() {
        for (escala in listOf(1f, 1.15f, 1.3f)) {
            runBlocking { sesion.cambiarAjustes { it.copy(escala = escala) } }
            regla.waitForIdle()
            for (b in listOf("barra_calculadora", "barra_variables", "boton_modulos", "barra_buscar", "boton_perfil")) {
                val nombre = "barra_nombre_$b"
                assertTrue("sin nombre bajo $b al ${(escala * 100).toInt()} %", existe(nombre))
                val n = regla.onNodeWithTag(nombre, useUnmergedTree = true).getUnclippedBoundsInRoot()
                val boton = regla.onNodeWithTag(b).getUnclippedBoundsInRoot()
                assertTrue("el nombre de $b se sale del botón: $n frente a $boton", n.left >= boton.left - 0.5.dp && n.right <= boton.right + 0.5.dp)
            }
        }
    }
}
