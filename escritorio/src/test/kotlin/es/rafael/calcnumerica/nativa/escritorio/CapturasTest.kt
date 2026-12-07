package es.rafael.calcnumerica.nativa.escritorio

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.runDesktopComposeUiTest
import es.rafael.calcnumerica.nativa.CalculadoraApp
import java.io.File
import javax.imageio.ImageIO
import kotlinx.coroutines.runBlocking
import org.junit.Test
import kotlin.test.assertTrue

/**
 * Abre la app de ordenador sin ventana, la recorre como lo haría alguien (bienvenida, calculadora, Matrices → Determinante, Raíces con su
 * gráfica) y guarda capturas en `build/capturas` para mirarlas. Comprueba además lo pedido en el móvil: «det(A)» y «Qué significa».
 */
@OptIn(ExperimentalTestApi::class)
class CapturasTest {
    private val salida = File("build/capturas").apply { mkdirs() }

    private fun ComposeUiTest.hay(m: SemanticsMatcher) = onAllNodes(m, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private val calculando = SemanticsMatcher("calculando") { it.config.getOrNull(SemanticsProperties.TestTag)?.endsWith("_calculando") == true }

    /** Pulsa [n] desde el hilo de la interfaz, como un clic real (la navegación exige ese hilo). */
    private fun ComposeUiTest.pulsar(n: androidx.compose.ui.test.SemanticsNodeInteraction) {
        runOnUiThread { n.performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick) }
        waitForIdle()
    }

    private fun ComposeUiTest.captura(nombre: String) {
        waitForIdle()
        ImageIO.write(onRoot().captureToImage().toAwtImage(), "png", File(salida, "$nombre.png"))
    }

    private fun ComposeUiTest.abrir(modulo: String) {
        pulsar(onNodeWithTag("boton_modulos"))
        waitUntil(timeoutMillis = 5_000L) { hay(hasTestTag("pantalla_catalogo")) }
        pulsar(onNodeWithTag("modulo_$modulo").performScrollTo())
        waitForIdle()
    }

    private fun ComposeUiTest.tocarEjemplo(etiqueta: String) {
        if (!hay(hasTestTag(etiqueta)) && hay(hasTestTag("seccion_ejemplos"))) pulsar(onNodeWithTag("seccion_ejemplos").performScrollTo())
        pulsar(onNodeWithTag(etiqueta).performScrollTo())
        waitForIdle()
        waitUntil(timeoutMillis = 60_000L) { !hay(calculando) }
        waitForIdle()
    }

    @Test
    fun recorrido() = runDesktopComposeUiTest(width = 480, height = 900) {
        val datos = File("build/datos-prueba").apply { deleteRecursively(); mkdirs() }
        System.setProperty("calculadora.datos", datos.absolutePath)
        val app = CalculadoraApp()
        runBlocking { app.sesion.esperarCarga(); app.sesion.cambiarAjustes { it.copy(ejemploCalcula = true) } }
        setContent { CompositionLocalProvider(LocalContext provides app) { Contenido(app) } }
        try {
            pasos()
        } catch (e: Throwable) {
            // al cerrar la escena tras un fallo, la navegación lanza otra excepción que tapa esta: se escribe antes
            File(salida, "fallo.txt").writeText(e.stackTraceToString())
            throw e
        }
    }

    private fun ComposeUiTest.pasos() {
        waitUntil(timeoutMillis = 10_000L) { hay(hasText("Saltar")) }
        captura("01_bienvenida")
        pulsar(onNode(hasText("Saltar")))
        waitUntil(timeoutMillis = 5_000L) { !hay(hasText("Saltar")) }
        captura("02_calculadora")

        abrir("matrices")
        tocarEjemplo("mt_ej_determinante")
        captura("03_determinante")
        assertTrue(hay(hasText("det(A)", substring = true)), "la salida se llama det(A)")
        assertTrue(hay(hasText("A es invertible", substring = true)), "dice qué significa")
        pulsar(onNodeWithTag("boton_volver"))

        abrir("raices")
        if (hay(hasTestTag("seccion_ejemplos"))) pulsar(onNodeWithTag("seccion_ejemplos").performScrollTo())
        val primero = onAllNodes(SemanticsMatcher("ejemplo de Raíces") { it.config.getOrNull(SemanticsProperties.TestTag)?.startsWith("rz_ej_") == true }, useUnmergedTree = true)
            .fetchSemanticsNodes().firstNotNullOfOrNull { it.config.getOrNull(SemanticsProperties.TestTag) }
        assertTrue(primero != null, "Raíces tiene ejemplos")
        tocarEjemplo(primero!!)
        captura("04_raices")
        // la gráfica del resultado (el renderizador de Skia): se baja hasta ella
        val grafica = onAllNodes(SemanticsMatcher("gráfica") { it.config.getOrNull(SemanticsProperties.TestTag)?.startsWith("rz_grafica") == true }, useUnmergedTree = true)
            .fetchSemanticsNodes().firstNotNullOfOrNull { it.config.getOrNull(SemanticsProperties.TestTag) }
        if (grafica != null) {
            onNodeWithTag(grafica, useUnmergedTree = true).performScrollTo()
            captura("05_grafica")
        }

        // Ajustes, en ordenador: «este ordenador», no «este móvil»; el teclado de los módulos, «El del ordenador»
        pulsar(onNodeWithTag("boton_perfil"))
        pulsar(onNodeWithTag("menu_ajustes"))
        waitUntil(timeoutMillis = 5_000L) { hay(hasTestTag("pantalla_ajustes")) }
        onNodeWithTag("aj_seccion_teclado", useUnmergedTree = true).performScrollTo()
        captura("06_ajustes_teclado")
        assertTrue(hay(hasText("El del ordenador")), "el teclado de los módulos se llama «El del ordenador»")
        onNodeWithTag("aj_seccion_app", useUnmergedTree = true).performScrollTo()
        captura("07_ajustes_app")
        assertTrue(hay(hasText("La app y este ordenador")), "la sección se llama «La app y este ordenador»")
        assertTrue(hay(hasText("Comprobar este ordenador")))
        val movil = SemanticsMatcher("habla del móvil") { n ->
            n.config.getOrNull(SemanticsProperties.Text).orEmpty().any { Regex("""\b(m[óo]vil|Android)\b""", RegexOption.IGNORE_CASE).containsMatchIn(it.text) }
        }
        assertTrue(!hay(movil), "en Ajustes no se habla del móvil ni de Android")
    }
}
