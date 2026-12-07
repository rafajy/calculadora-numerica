package es.rafael.calcnumerica.nativa.escritorio

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.runDesktopComposeUiTest
import es.rafael.calcnumerica.core.common.Nivel
import es.rafael.calcnumerica.nativa.CalculadoraApp
import es.rafael.calcnumerica.nativa.ui.RegistroAtajos
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes

/**
 * Los atajos llegan a la pantalla de delante: en un módulo, Intro (desde un campo de una línea, o sin nada con el foco) y Ctrl+Intro pulsan
 * Calcular; en un campo de varias líneas Intro es un salto de línea y no calcula, pero Ctrl+Intro sí; fuera de un módulo (el catálogo) no hay
 * nada que calcular.
 */
@OptIn(ExperimentalTestApi::class)
class AtajosEnPantallaTest {
    private fun ComposeUiTest.hay(m: SemanticsMatcher) = onAllNodes(m, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun ComposeUiTest.hay(etiqueta: String) = hay(hasTestTag(etiqueta))

    private val calculando = SemanticsMatcher("calculando") { it.config.getOrNull(SemanticsProperties.TestTag)?.endsWith("_calculando") == true }

    private val ejemplo = hasAnyAncestor(hasTestTag("fila_ejemplos")) and hasClickAction() and !hasTestTag("seccion_ejemplos")

    private fun ComposeUiTest.pulsar(n: SemanticsNodeInteraction) {
        runOnUiThread { n.performSemanticsAction(SemanticsActions.OnClick) }
        waitForIdle()
    }

    private fun ComposeUiTest.atajo(atajos: RegistroAtajos, tecla: RegistroAtajos.Tecla): Boolean {
        var hecho = false
        runOnUiThread { hecho = atajos.calcular(tecla) }
        waitForIdle()
        return hecho
    }

    /**
     * Abre EDO (su campo de ecuaciones es de varias líneas) con los datos del primer ejemplo, sin calcular; [tecladoApp]: los campos se escriben
     * con el teclado de la app (si no, con el físico, lo normal en ordenador).
     */
    private fun ComposeUiTest.abrirEdo(atajos: RegistroAtajos, tecladoApp: Boolean = true) {
        val datos = File("build/datos-atajos").apply { deleteRecursively(); mkdirs() }
        System.setProperty("calculadora.datos", datos.absolutePath)
        val app = CalculadoraApp()
        runBlocking {
            app.sesion.esperarCarga()
            app.sesion.cambiarNivel(Nivel.AVANZADO)
            app.sesion.cambiarAjustes { it.copy(ejemploCalcula = false, bienvenidaVista = true, tecladoAppEnModulos = tecladoApp) }
        }
        setContent { CompositionLocalProvider(LocalContext provides app) { Contenido(app, atajos) } }
        waitForIdle()
        pulsar(onNodeWithTag("boton_modulos"))
        waitUntil(timeoutMillis = 5_000L) { hay("pantalla_catalogo") }
        assertFalse(atajo(atajos, RegistroAtajos.Tecla.INTRO_SUELTO), "en el catálogo no hay nada que calcular")
        pulsar(onNodeWithTag("modulo_edo").performScrollTo())
        if (!hay(ejemplo)) pulsar(onNodeWithTag("seccion_ejemplos").performScrollTo())
        val e = onAllNodes(ejemplo, useUnmergedTree = true).fetchSemanticsNodes().first().config[SemanticsProperties.TestTag]
        pulsar(onNodeWithTag(e).performScrollTo())
        assertFalse(hay("formulario_resumen"), "con «Rellena» solo, el ejemplo no calcula")
    }

    private fun ComposeUiTest.llegaResultado() =
        runCatching { waitUntil(timeoutMillis = 60_000L) { hay("formulario_resumen") && !hay(calculando) } }.isSuccess

    private fun ComposeUiTest.enfocar(etiqueta: String) {
        runOnUiThread { onNodeWithTag(etiqueta).performScrollTo().performSemanticsAction(SemanticsActions.RequestFocus) }
        waitForIdle()
    }

    @Test
    fun `Intro sin nada con el foco calcula`() = runDesktopComposeUiTest(width = 480, height = 900, testTimeout = 3.minutes) {
        val atajos = RegistroAtajos()
        abrirEdo(atajos)
        // antes que el foco no hace nada (no hay campo con el foco): llega después, sin que nadie lo haya usado
        assertFalse(atajo(atajos, RegistroAtajos.Tecla.INTRO_EN_CAMPO))
        assertTrue(atajo(atajos, RegistroAtajos.Tecla.INTRO_SUELTO))
        assertTrue(llegaResultado(), "Intro no calculó")
    }

    @Test
    fun `Intro en un campo de una línea calcula`() = runDesktopComposeUiTest(width = 480, height = 900, testTimeout = 3.minutes) {
        val atajos = RegistroAtajos()
        abrirEdo(atajos, tecladoApp = true)
        enfocar("ed_t1")
        assertTrue(atajo(atajos, RegistroAtajos.Tecla.INTRO_EN_CAMPO))
        assertTrue(llegaResultado(), "Intro en un campo no calculó")
    }

    @Test
    fun `en un campo de varias líneas Intro no calcula y Ctrl+Intro sí`() = runDesktopComposeUiTest(width = 480, height = 900, testTimeout = 3.minutes) {
        val atajos = RegistroAtajos()
        abrirEdo(atajos, tecladoApp = true)
        enfocar("ed_ecuaciones")
        assertFalse(atajo(atajos, RegistroAtajos.Tecla.INTRO_EN_CAMPO), "Intro en un campo de varias líneas es un salto de línea")
        assertFalse(hay(calculando) || hay("formulario_resumen"))
        assertTrue(atajo(atajos, RegistroAtajos.Tecla.CTRL_INTRO))
        assertTrue(llegaResultado(), "Ctrl+Intro no calculó")
    }
    @Test
    fun `Intro en un campo de una línea calcula, sin el teclado de la app`() = runDesktopComposeUiTest(width = 480, height = 900, testTimeout = 3.minutes) {
        val atajos = RegistroAtajos()
        abrirEdo(atajos, tecladoApp = false)
        enfocar("ed_t1")
        assertTrue(atajo(atajos, RegistroAtajos.Tecla.INTRO_EN_CAMPO))
        assertTrue(llegaResultado(), "Intro en un campo no calculó")
    }

    @Test
    fun `en un campo de varias líneas Intro no calcula y Ctrl+Intro sí, sin el teclado de la app`() = runDesktopComposeUiTest(width = 480, height = 900, testTimeout = 3.minutes) {
        val atajos = RegistroAtajos()
        abrirEdo(atajos, tecladoApp = false)
        enfocar("ed_ecuaciones")
        assertFalse(atajo(atajos, RegistroAtajos.Tecla.INTRO_EN_CAMPO), "Intro en un campo de varias líneas es un salto de línea")
        assertFalse(hay(calculando) || hay("formulario_resumen"))
        assertTrue(atajo(atajos, RegistroAtajos.Tecla.CTRL_INTRO))
        assertTrue(llegaResultado(), "Ctrl+Intro no calculó")
    }
}
