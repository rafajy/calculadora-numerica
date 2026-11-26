package es.rafael.calcnumerica.nativa

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.systemBars
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.test.performClick
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import es.rafael.calcnumerica.nativa.datos.Paleta
import es.rafael.calcnumerica.nativa.sesion.SesionCalculo
import es.rafael.calcnumerica.nativa.ui.raices.EjemploRaices
import es.rafael.calcnumerica.nativa.ui.raices.EstadoRaices
import es.rafael.calcnumerica.nativa.ui.raices.RaicesContenido
import es.rafael.calcnumerica.nativa.ui.raices.RaicesViewModel
import es.rafael.calcnumerica.nativa.ui.raices.SalidaRaices
import es.rafael.calcnumerica.nativa.ui.theme.CalculadoraTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Fase 29A: el armazón y el resultado nuevo de Raíces con cada uno de sus 8 ejemplos calculados, en 320×640, 360×780 y horizontal (dos paneles),
 * con las tres paletas: la fila de ejemplos, el formulario, Calcular, la tarjeta, el veredicto, el carrusel y la barra de acciones caben a lo ancho y
 * empiezan dentro del marco; en horizontal el resultado va en su panel.
 */
@RunWith(AndroidJUnit4::class)
class PilotoDisenoTest {
    @get:Rule
    val regla = createComposeRule()

    private fun estados(): List<EstadoRaices> = EjemploRaices.entries.map { ej ->
        runBlocking {
            val vm = RaicesViewModel(SesionCalculo())
            vm.ejemplo(ej)
            vm.calcular()
            withTimeout(30_000) { vm.estado.first { !it.enCurso && it.salida is SalidaRaices.Terminada } }
        }
    }

    @Test
    fun raicesConSusOchoEjemplosEnTresTamanosYTresPaletas() {
        // fuera del hilo principal: el ViewModel calcula en él
        val estados = estados()
        var ancho by mutableIntStateOf(320)
        var alto by mutableIntStateOf(640)
        var caso by mutableIntStateOf(0)
        var paleta by mutableStateOf(Paleta.AZUL_PIZARRA)
        regla.setContent {
            val ventana = LocalWindowInfo.current.containerSize
            val actual = LocalDensity.current
            val densidad = minOf(ventana.width / ancho.toFloat(), ventana.height / alto.toFloat())
            CompositionLocalProvider(LocalDensity provides Density(densidad, actual.fontScale)) {
                CalculadoraTheme(paleta = paleta) {
                    Box(Modifier.requiredSize(ancho.dp, alto.dp).consumeWindowInsets(WindowInsets.systemBars).testTag("marco")) {
                        RaicesContenido(estados[caso], {}, {}, {}, {}, null, {})
                    }
                }
            }
        }
        val comunes = listOf("fila_ejemplos", "seccion_ejemplos", "rz_funcion", "rz_metodo", "rz_calcular", "tarjeta_resultado_rz", "veredicto_rz", "estado_resultado_rz", "acciones_resultado_rz", "boton_pdf_rz")
        for (p in Paleta.entries.filter { it != Paleta.SISTEMA }) for ((w, h) in listOf(320 to 640, 360 to 780, 640 to 360)) {
            for ((k, ej) in EjemploRaices.entries.withIndex()) {
                ancho = w
                alto = h
                caso = k
                paleta = p
                regla.waitForIdle()
                val donde = "${w}x$h, $ej, $p"
                val marco = regla.onNodeWithTag("marco").getUnclippedBoundsInRoot()
                val dentro = DpRect(marco.left, marco.top, marco.left + w.dp, marco.top + h.dp)
                // con el formulario plegado (al pasar de un ejemplo calculado a otro) solo está su resumen
                val plegado = regla.onAllNodesWithTag("formulario_resumen").fetchSemanticsNodes().isNotEmpty()
                val etiquetas = (if (plegado) comunes - listOf("rz_funcion", "rz_metodo", "rz_calcular") + "formulario_resumen" else comunes) + (if (ej.falloEsperado) listOf("texto_error_rz") else listOf("texto_valor_rz", "interpretacion_rz")) +
                    (if (regla.onAllNodesWithTag("carrusel_rz").fetchSemanticsNodes().isNotEmpty()) listOf("carrusel_rz") else emptyList()) +
                    (if (w >= 600) listOf("panel_resultado") else emptyList())
                for (tag in etiquetas) {
                    val nodo = regla.enFormulario(tag, useUnmergedTree = true)
                    if (tag != "panel_resultado") nodo.performScrollTo() // el panel es el propio contenedor desplazable
                    val b = nodo.getUnclippedBoundsInRoot()
                    assertTrue("$tag se sale del ancho en $donde: $b", b.left >= dentro.left - 0.5.dp && b.right <= dentro.right + 0.5.dp)
                    // lo que es más alto que la pantalla (la tarjeta entera en horizontal) no puede empezar dentro: basta con que se vea una parte
                    if (b.bottom - b.top < h.dp) assertTrue("$tag queda fuera del marco en $donde: $b", masAltoQueElMarco(b, dentro) || b.top >= dentro.top - 0.5.dp && b.top < dentro.bottom)
                    else assertTrue("$tag no se ve en $donde: $b", b.bottom > dentro.top && b.top < dentro.bottom)
                }
            }
        }
    }

    /**
     * Girar el móvil: en horizontal el formulario se ve abierto (dos paneles), pero al volver a vertical la pantalla queda como estaba: plegada tras
     * un cálculo, o abierta si estaba abierta o si se editó un campo en horizontal.
     */
    @Test
    fun alGirarYVolverElFormularioQuedaComoEstaba() {
        val vm = RaicesViewModel(SesionCalculo())
        var ancho by mutableIntStateOf(360)
        var alto by mutableIntStateOf(780)
        regla.setContent {
            val ventana = LocalWindowInfo.current.containerSize
            val actual = LocalDensity.current
            val densidad = minOf(ventana.width / ancho.toFloat(), ventana.height / alto.toFloat())
            val estado by vm.estado.collectAsState()
            CompositionLocalProvider(LocalDensity provides Density(densidad, actual.fontScale)) {
                CalculadoraTheme {
                    Box(Modifier.requiredSize(ancho.dp, alto.dp).consumeWindowInsets(WindowInsets.systemBars).testTag("marco")) {
                        RaicesContenido(estado, vm::cambiar, vm::calcular, vm::cancelar, { vm.ejemplo(EjemploRaices.CUBICA) }, null, {})
                    }
                }
            }
        }
        fun hay(tag: String) = regla.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        fun girar(w: Int, h: Int) {
            ancho = w
            alto = h
            regla.waitForIdle()
        }
        regla.runOnIdle { vm.ejemplo(EjemploRaices.CUBICA) }
        regla.enFormulario("rz_calcular").performScrollTo().performClick()
        regla.waitUntil(30_000) { hay("formulario_resumen") }
        // plegado en vertical; en horizontal, abierto a la izquierda; de vuelta en vertical, plegado otra vez
        girar(640, 360)
        assertTrue("en horizontal el formulario no está abierto", hay("rz_funcion") && hay("panel_resultado"))
        assertFalse(hay("formulario_resumen"))
        girar(360, 780)
        assertTrue("al volver a vertical no se ha vuelto a plegar", hay("formulario_resumen") && !hay("rz_funcion"))
        // abierto en vertical: sigue abierto tras girar y volver
        regla.onNodeWithTag("formulario_editar").performScrollTo().performClick()
        girar(640, 360)
        girar(360, 780)
        assertTrue("el formulario abierto se ha plegado al girar", hay("rz_funcion") && !hay("formulario_resumen"))
        // plegado otra vez (un cálculo nuevo); en horizontal se edita un campo: de vuelta en vertical, abierto
        regla.enFormulario("rz_calcular").performScrollTo().performClick()
        regla.waitUntil(30_000) { hay("formulario_resumen") }
        girar(640, 360)
        regla.enFormulario("rz_funcion").performScrollTo().performClick()
        girar(360, 780)
        assertTrue("tras editar en horizontal el formulario se ha plegado", hay("rz_funcion") && !hay("formulario_resumen"))
    }
}
