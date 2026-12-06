package es.rafael.calcnumerica.nativa

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import es.rafael.calcnumerica.nativa.dominio.Modulo
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

/**
 * Pedido del dueño (2026-12-06): Ajustes → «Rellena y calcula» tiene que valer en TODOS los módulos. Antes solo lo respetaban 27; en Contorno,
 * No lineales, Optimización, Primitivas y otros 38 el ejemplo solo rellenaba el formulario.
 *
 * En cada módulo de las listas de [ArmazonTodosTest], con el ajuste puesto, se toca el primer ejemplo y, SIN pulsar Calcular, tiene que llegar
 * un resultado: el formulario se pliega en su resumen (`formulario_resumen`), lo que solo pasa tras un resultado nuevo pedido.
 */
@RunWith(AndroidJUnit4::class)
class RellenaYCalculaTodosTest {
    private val regla = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val cadena: RuleChain = RuleChain.outerRule(SesionLimpia()).around(regla)

    private val app get() = ApplicationProvider.getApplicationContext<CalculadoraApp>()

    private fun conEtiqueta(prefijo: String) = SemanticsMatcher("etiqueta que empieza por $prefijo") { it.config.getOrNull(SemanticsProperties.TestTag)?.startsWith(prefijo) == true }

    private val calculando = SemanticsMatcher("calculando") { it.config.getOrNull(SemanticsProperties.TestTag)?.endsWith("_calculando") == true }

    private fun hay(m: SemanticsMatcher) = regla.onAllNodes(m, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun hay(etiqueta: String) = hay(hasTestTag(etiqueta))

    private val ejemplo = hasAnyAncestor(hasTestTag("fila_ejemplos")) and hasClickAction() and !hasTestTag("seccion_ejemplos")

    private fun abrir(m: Modulo) {
        regla.onNodeWithTag("boton_modulos").performClick()
        regla.waitUntil(5_000) { hay("pantalla_catalogo") }
        regla.onNodeWithTag("modulo_${m.name.lowercase()}").performScrollTo().performClick()
        regla.waitUntil(10_000) { hay("formulario_resumen") || hay(conEtiqueta("pantalla_")) && hay("cabecera_calcular") }
    }

    /** La etiqueta del primer ejemplo del módulo abierto (desplegando la línea de ejemplos si hace falta), o `null` si no tiene. */
    private fun primerEjemplo(): String? {
        fun leer() = regla.onAllNodes(ejemplo, useUnmergedTree = true).fetchSemanticsNodes().firstNotNullOfOrNull { it.config.getOrNull(SemanticsProperties.TestTag) }
        return leer() ?: if (hay("seccion_ejemplos")) {
            regla.onNodeWithTag("seccion_ejemplos").performScrollTo().performClick()
            leer()
        } else null
    }

    /** Toca el primer ejemplo de [m] y devuelve por qué no calculó solo (o `null` si calculó). */
    private fun comprobar(m: Modulo): String? {
        abrir(m)
        val e = primerEjemplo() ?: return "$m: sin ejemplos"
        if (hay("formulario_resumen")) return "$m: el formulario ya estaba plegado al entrar"
        regla.tocarEjemplo(e)
        val calculo = runCatching { regla.waitUntil(150_000) { hay("formulario_resumen") && !hay(calculando) } }
        regla.waitForIdle()
        regla.onNodeWithTag("boton_volver").performClick()
        return if (calculo.isSuccess) null else "$m · $e: el ejemplo no calculó solo"
    }

    private fun recorrer(modulos: List<Modulo>) {
        runBlocking { app.sesion.cambiarAjustes { it.copy(ejemploCalcula = true) } }
        val fallos = mutableListOf<String>()
        for (m in modulos) {
            try {
                comprobar(m)?.let { fallos += it }
            } catch (t: Throwable) {
                fallos += "$m: no se pudo recorrer (${t.message?.lineSequence()?.firstOrNull()})"
                if (hay("barra_calculadora")) regla.onNodeWithTag("barra_calculadora").performClick()
            }
        }
        assertTrue("con «Rellena y calcula», estos ejemplos no calcularon solos:\n" + fallos.joinToString("\n"), fallos.isEmpty())
    }

    @Test
    fun numerosAlgebraYCalculo() = recorrer(ArmazonTodosTest.NUMEROS_ALGEBRA_CALCULO)

    @Test
    fun variasVariablesAproximacionYEcuaciones() = recorrer(ArmazonTodosTest.VARIAS_VARIABLES_ECUACIONES)

    @Test
    fun estadisticaVisualizacionYFisica() = recorrer(ArmazonTodosTest.ESTADISTICA_VISUALIZACION_FISICA)

    @Test
    fun quimicaBiologiaYHerramientas() = recorrer(ArmazonTodosTest.QUIMICA_BIOLOGIA_HERRAMIENTAS)
}
