package es.rafael.calcnumerica.nativa

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.systemBars
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import es.rafael.calcnumerica.nativa.ui.calculadora.AccionesCalculadora
import es.rafael.calcnumerica.nativa.ui.calculadora.CalculadoraContenido
import es.rafael.calcnumerica.nativa.ui.calculadora.EstadoCalculadora
import es.rafael.calcnumerica.nativa.ui.componentes.CabeceraModulo
import es.rafael.calcnumerica.nativa.ui.theme.CalculadoraTheme
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * La barra fija (fase 16A) cabe entera, sin solapes y con botones pulsables, en la calculadora y en un módulo, en 320×640, 360×780 y horizontal.
 * Fase 29A: en horizontal la cabecera de un módulo es UNA fila (Volver, título, Calcular y la barra), para dejar más pantalla.
 */
@RunWith(AndroidJUnit4::class)
class BarraDisenoTest {
    @get:Rule
    val regla = createComposeRule()

    private var ancho by mutableStateOf(320)
    private var alto by mutableStateOf(640)

    private fun montar(contenido: @Composable () -> Unit) {
        regla.setContent {
            val ventana = LocalWindowInfo.current.containerSize
            val actual = LocalDensity.current
            val densidad = minOf(ventana.width / ancho.toFloat(), ventana.height / alto.toFloat())
            CompositionLocalProvider(LocalDensity provides Density(densidad, actual.fontScale)) {
                CalculadoraTheme {
                    Box(Modifier.requiredSize(ancho.dp, alto.dp).consumeWindowInsets(WindowInsets.systemBars).testTag("marco")) { contenido() }
                }
            }
        }
    }

    private fun cruza(a: DpRect, b: DpRect) = a.left < b.right - 0.5.dp && b.left < a.right - 0.5.dp && a.top < b.bottom - 0.5.dp && b.top < a.bottom - 0.5.dp

    private fun comprobar(etiquetas: List<String>) {
        for ((w, h) in listOf(320 to 640, 360 to 780, 640 to 360)) {
            ancho = w
            alto = h
            regla.waitForIdle()
            val marco = regla.onNodeWithTag("marco").getUnclippedBoundsInRoot()
            val rects = etiquetas.map { tag ->
                regla.onNodeWithTag(tag).assertIsDisplayed()
                val r = regla.onNodeWithTag(tag).getUnclippedBoundsInRoot()
                assertTrue("$tag se sale en ${w}x$h: $r", r.left >= marco.left - 0.5.dp && r.right <= marco.left + w.dp + 0.5.dp)
                assertTrue("$tag demasiado pequeño en ${w}x$h: $r", r.right - r.left >= 40.dp && r.bottom - r.top >= 40.dp)
                tag to r
            }
            for (i in rects.indices) for (j in i + 1 until rects.size) assertFalse("${rects[i].first} y ${rects[j].first} se solapan en ${w}x$h", cruza(rects[i].second, rects[j].second))
        }
    }

    private val barra = listOf("barra_calculadora", "barra_variables", "barra_funciones", "boton_modulos", "barra_buscar", "barra_nivel")

    @Test
    fun enLaCalculadora() {
        montar { CalculadoraContenido(EstadoCalculadora(), AccionesCalculadora.Vacias) }
        comprobar(barra + "boton_perfil")
        // y la fila de «= Calcular», con la unidad de ángulo y el modo, también cabe sin solapes
        comprobarFila(listOf("boton_calcular_arriba", "boton_angulo", "boton_modo", "boton_deshacer", "boton_rehacer", "boton_teclado_sistema"))
    }

    @Test
    fun enUnModulo() {
        montar { Scaffold(topBar = { CabeceraModulo("Raíces de ecuaciones", onVolver = {}) }) { relleno -> Box(Modifier.padding(relleno)) } }
        // fase 20A: la misma barra que la calculadora, con su ⋮; «Volver» va en la fila del título
        comprobar(barra + "boton_perfil")
        comprobarFila(listOf("boton_volver", "titulo_pantalla"))
        regla.onNodeWithTag("boton_volver").assertIsDisplayed()
        regla.onNodeWithTag("titulo_pantalla").assertIsDisplayed()
    }

    /** Fase 29A: en horizontal, la barra de la app va en la fila del título (con «Calcular»), y la cabecera entera no pasa de 60 dp. */
    @Test
    fun enHorizontalLaCabeceraEsUnaSolaFila() {
        montar { Scaffold(topBar = { CabeceraModulo("Raíces de ecuaciones", onVolver = {}, onCalcular = {}) }) { relleno -> Box(Modifier.padding(relleno).testTag("cuerpo")) } }
        ancho = 640
        alto = 360
        regla.waitForIdle()
        val marco = regla.onNodeWithTag("marco").getUnclippedBoundsInRoot()
        val titulo = regla.onNodeWithTag("titulo_pantalla").getUnclippedBoundsInRoot()
        val etiquetas = listOf("boton_volver", "titulo_pantalla", "cabecera_calcular") + barra + "boton_perfil"
        val rects = etiquetas.map { tag -> tag to regla.onNodeWithTag(tag).assertIsDisplayed().getUnclippedBoundsInRoot() }
        for ((tag, r) in rects) {
            assertTrue("$tag se sale en horizontal: $r", r.left >= marco.left - 0.5.dp && r.right <= marco.right + 0.5.dp)
            assertTrue("$tag no está en la fila del título: $r frente a $titulo", r.top < titulo.bottom && r.bottom > titulo.top)
        }
        for (i in rects.indices) for (j in i + 1 until rects.size) assertFalse("${rects[i].first} y ${rects[j].first} se solapan en horizontal", cruza(rects[i].second, rects[j].second))
        val cuerpo = regla.onNodeWithTag("cuerpo").getUnclippedBoundsInRoot()
        assertTrue("la cabecera ocupa demasiado en horizontal: el contenido empieza en ${cuerpo.top - marco.top}", cuerpo.top - marco.top <= 60.dp)
    }

    /** Fase 20A: la barra de un módulo es la de la calculadora, botón a botón y en el mismo sitio (en vertical; en horizontal va en la fila del título). */
    @Test
    fun laBarraDeUnModuloEsLaDeLaCalculadora() {
        val todos = barra + "boton_perfil"
        var calculadora by mutableStateOf(true)
        montar {
            if (calculadora) CalculadoraContenido(EstadoCalculadora(), AccionesCalculadora.Vacias)
            else Scaffold(topBar = { CabeceraModulo("Raíces de ecuaciones", onVolver = {}) }) { relleno -> Box(Modifier.padding(relleno)) }
        }
        for ((w, h) in listOf(320 to 640, 360 to 780)) {
            ancho = w
            alto = h
            calculadora = true
            regla.waitForIdle()
            val enCalculadora = todos.map { regla.onNodeWithTag(it).getUnclippedBoundsInRoot() }
            calculadora = false
            regla.waitForIdle()
            val enModulo = todos.map { regla.onNodeWithTag(it).getUnclippedBoundsInRoot() }
            for (i in todos.indices) {
                val a = enCalculadora[i]
                val b = enModulo[i]
                assertTrue("${todos[i]} cambia de sitio o de tamaño en ${w}x$h: $a frente a $b", kotlin.math.abs((a.left - b.left).value) < 0.5f && kotlin.math.abs((a.right - b.right).value) < 0.5f)
            }
        }
    }

    private fun comprobarFila(etiquetas: List<String>) {
        for ((w, h) in listOf(320 to 640, 360 to 780, 640 to 360)) {
            ancho = w
            alto = h
            regla.waitForIdle()
            val marco = regla.onNodeWithTag("marco").getUnclippedBoundsInRoot()
            val rects = etiquetas.map { tag -> tag to regla.onNodeWithTag(tag).getUnclippedBoundsInRoot() }
            for ((tag, r) in rects) assertTrue("$tag se sale en ${w}x$h: $r", r.left >= marco.left - 0.5.dp && r.right <= marco.left + w.dp + 0.5.dp && r.right - r.left >= 32.dp)
            for (i in rects.indices) for (j in i + 1 until rects.size) assertFalse("${rects[i].first} y ${rects[j].first} se solapan en ${w}x$h", cruza(rects[i].second, rects[j].second))
        }
    }
}
