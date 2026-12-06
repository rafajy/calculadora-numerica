package es.rafael.calcnumerica.nativa.escritorio

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.runDesktopComposeUiTest
import kotlin.time.Duration.Companion.minutes
import es.rafael.calcnumerica.core.common.Nivel
import es.rafael.calcnumerica.nativa.CalculadoraApp
import es.rafael.calcnumerica.nativa.dominio.Modulo
import java.io.File
import javax.imageio.ImageIO
import kotlinx.coroutines.runBlocking
import org.junit.Test
import kotlin.test.assertTrue

/**
 * Todos los módulos en ordenador: en cada uno (las mismas listas que `ArmazonTodosTest` en Android) se toca el primer ejemplo con «Rellena y
 * calcula» y tiene que llegar un resultado (el formulario se pliega en su resumen) sin que nada falle. Deja una captura de cada uno en
 * `build/capturas/modulos`.
 */
@OptIn(ExperimentalTestApi::class)
class TodosLosModulosTest {
    private val capturas = File("build/capturas/modulos").apply { mkdirs() }

    private val modulos = listOf(
        Modulo.COMA_FLOTANTE, Modulo.QUE_NUMERO, Modulo.ENTEROS, Modulo.COMBINATORIA, Modulo.GRAFOS, Modulo.POLINOMIOS, Modulo.ALGEBRA_POLI,
        Modulo.SIMPLIFICACION, Modulo.MATRICES, Modulo.SISTEMAS, Modulo.ALGEBRA_EXACTA, Modulo.ALGEBRA_MAS, Modulo.ALGEBRA_DISPERSA,
        Modulo.DERIVADAS, Modulo.INTEGRALES, Modulo.APLICACIONES_INTEGRAL, Modulo.PRIMITIVAS, Modulo.SERIES, Modulo.TABLA_VALORES,
        Modulo.RAICES, Modulo.OPTIMIZACION,
        Modulo.INTEGRALES_MULTIPLES, Modulo.VECTORIAL, Modulo.COMPLEJA, Modulo.INTERPOLACION, Modulo.APROXIMACION, Modulo.FOURIER, Modulo.LAPLACE,
        Modulo.EDO, Modulo.EDO_EXACTA, Modulo.CONTORNO, Modulo.STURM_LIOUVILLE, Modulo.RETARDOS, Modulo.EDP, Modulo.ELEMENTOS_FINITOS,
        Modulo.EC_INTEGRAL, Modulo.ITERACIONES, Modulo.CAOS,
        Modulo.ESTADISTICA, Modulo.MULTIVARIANTE, Modulo.FINANZAS, Modulo.GRAFICOS, Modulo.GRAFICOS_3D, Modulo.MECANICA, Modulo.OSCILADORES, Modulo.ORBITAL, Modulo.FISICA_ESTADISTICA,
        Modulo.CIRCUITOS, Modulo.ELECTROSTATICA, Modulo.OPTICA, Modulo.SCHRODINGER, Modulo.SCHRODINGER_TIEMPO,
        Modulo.ESTEQUIOMETRIA, Modulo.TERMODINAMICA, Modulo.CINETICA_QUIMICA, Modulo.ACIDO_BASE, Modulo.CALOR_FISICO, Modulo.TUBERIAS, Modulo.CRECIMIENTO, Modulo.ECOLOGIA, Modulo.GENETICA, Modulo.EPIDEMIAS,
        Modulo.NEURONAS, Modulo.TEJIDO, Modulo.REACCION_DIFUSION, Modulo.FARMACOCINETICA, Modulo.ENZIMAS, Modulo.PROGRAMAS, Modulo.COMPARACIONES, Modulo.LABORATORIOS, Modulo.CONVERSOR,
    )

    private fun ComposeUiTest.hay(m: SemanticsMatcher) = onAllNodes(m, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun ComposeUiTest.hay(etiqueta: String) = hay(hasTestTag(etiqueta))

    private val calculando = SemanticsMatcher("calculando") { it.config.getOrNull(SemanticsProperties.TestTag)?.endsWith("_calculando") == true }

    private val ejemplo = hasAnyAncestor(hasTestTag("fila_ejemplos")) and hasClickAction() and !hasTestTag("seccion_ejemplos")

    private fun ComposeUiTest.pulsar(n: SemanticsNodeInteraction) {
        runOnUiThread { n.performSemanticsAction(SemanticsActions.OnClick) }
        waitForIdle()
    }

    private fun ComposeUiTest.primerEjemplo(): String? {
        fun leer() = onAllNodes(ejemplo, useUnmergedTree = true).fetchSemanticsNodes().firstNotNullOfOrNull { it.config.getOrNull(SemanticsProperties.TestTag) }
        return leer() ?: if (hay("seccion_ejemplos")) {
            pulsar(onNodeWithTag("seccion_ejemplos").performScrollTo())
            leer()
        } else null
    }

    /** Abre [m], toca su primer ejemplo y devuelve por qué no calculó (o `null`). */
    private fun ComposeUiTest.comprobar(m: Modulo): String? {
        pulsar(onNodeWithTag("boton_modulos"))
        waitUntil(timeoutMillis = 5_000L) { hay("pantalla_catalogo") }
        pulsar(onNodeWithTag("modulo_${m.name.lowercase()}").performScrollTo())
        val e = primerEjemplo() ?: return "$m: sin ejemplos"
        pulsar(onNodeWithTag(e).performScrollTo())
        val ok = runCatching { waitUntil(timeoutMillis = 120_000L) { hay("formulario_resumen") && !hay(calculando) } }.isSuccess
        waitForIdle()
        ImageIO.write(onRoot().captureToImage().toAwtImage(), "png", File(capturas, "${m.name.lowercase()}.png"))
        pulsar(onNodeWithTag("boton_volver"))
        return if (ok) null else "$m · $e: no llegó el resultado"
    }

    // sola tarda ≈ 40 s; con el resto de la compilación a la vez puede pasar del minuto que da la prueba por omisión
    @Test
    fun cadaModuloCalculaSuPrimerEjemplo() = runDesktopComposeUiTest(width = 480, height = 900, testTimeout = 5.minutes) {
        val datos = File("build/datos-todos").apply { deleteRecursively(); mkdirs() }
        System.setProperty("calculadora.datos", datos.absolutePath)
        val app = CalculadoraApp()
        runBlocking {
            app.sesion.esperarCarga()
            app.sesion.cambiarNivel(Nivel.AVANZADO)
            app.sesion.cambiarAjustes { it.copy(ejemploCalcula = true, bienvenidaVista = true) }
        }
        setContent { CompositionLocalProvider(LocalContext provides app) { Contenido(app) } }
        waitForIdle()
        val fallos = mutableListOf<String>()
        for (m in modulos) {
            try {
                comprobar(m)?.let { fallos += it }
            } catch (t: Throwable) {
                fallos += "$m: ${t::class.simpleName}: ${t.message?.lineSequence()?.firstOrNull()}"
                runCatching { if (hay("boton_volver")) pulsar(onNodeWithTag("boton_volver")) }
            }
        }
        File(capturas, "fallos.txt").writeText(fallos.joinToString("\n"))
        assertTrue(fallos.isEmpty(), "en ordenador, estos módulos fallaron:\n" + fallos.joinToString("\n"))
    }
}
