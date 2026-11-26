package es.rafael.calcnumerica.nativa

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.systemBars
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.plot.EjeSpec
import es.rafael.calcnumerica.core.plot.PlotScene
import es.rafael.calcnumerica.core.plot.Polilinea
import es.rafael.calcnumerica.nativa.ui.raices.EntradaRaices
import es.rafael.calcnumerica.nativa.ui.raices.EstadoRaices
import es.rafael.calcnumerica.nativa.ui.raices.RaicesContenido
import es.rafael.calcnumerica.nativa.ui.raices.SalidaRaices
import es.rafael.calcnumerica.nativa.ui.raices.METODOS_RAICES
import es.rafael.calcnumerica.nativa.ui.theme.CalculadoraTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Diseño del módulo Raíces: nada se sale del ancho, los campos hermanos no se pisan y los botones se pueden alcanzar, en tres tamaños de móvil. */
@RunWith(AndroidJUnit4::class)
class RaicesDisenoTest {
    @get:Rule
    val regla = createComposeRule()

    private fun cruza(a: DpRect, b: DpRect): Boolean {
        val t = 0.5.dp
        return a.left < b.right - t && b.left < a.right - t && a.top < b.bottom - t && b.top < a.bottom - t
    }

    private val escena = PlotScene(listOf(Polilinea(doubleArrayOf(0.0, 1.0, 2.0), doubleArrayOf(1.0, 0.1, 0.01), 0xFF1F4E8C.toInt(), 2f)), EjeSpec("k"), EjeSpec("|f|"), "Residuo")

    @Test
    fun losCamposYBotonesCabenEnTresTamanosParaCadaMetodo() {
        var ancho by mutableStateOf(320)
        var alto by mutableStateOf(640)
        var estado by mutableStateOf(EstadoRaices())
        regla.setContent {
            val ventana = LocalWindowInfo.current.containerSize
            val actual = LocalDensity.current
            val densidad = minOf(ventana.width / ancho.toFloat(), ventana.height / alto.toFloat())
            CompositionLocalProvider(LocalDensity provides Density(densidad, actual.fontScale)) {
                CalculadoraTheme {
                    Box(Modifier.requiredSize(ancho.dp, alto.dp).consumeWindowInsets(WindowInsets.systemBars).testTag("marco")) {
                        RaicesContenido(estado, {}, {}, {}, {}, null, {})
                    }
                }
            }
        }
        val parejas = listOf("rz_a" to "rz_b", "rz_x0" to "rz_x1", "rz_tol_abs" to "rz_tol_rel", "rz_calcular" to "rz_ejemplo")
        val sueltos = listOf("rz_funcion", "rz_metodo", "rz_derivada", "rz_segunda", "rz_multiplicidad", "rz_max_iter", "rz_calcular")
        val error = SalidaRaices.Terminada(
            Resultado.fallo(ErrorNumerico.ExpresionInvalida(0, "esto es un mensaje de error bastante largo para comprobar que el texto se parte en varias líneas y no se sale")),
            MetodoId.BRENT, 5, escena, escena,
        )
        for ((w, h) in listOf(320 to 640, 360 to 780, 640 to 360)) {
            for (metodo in METODOS_RAICES) for (salida in listOf(SalidaRaices.Nada, error)) {
                ancho = w
                alto = h
                estado = EstadoRaices(EntradaRaices().copy(metodo = metodo), salida)
                regla.waitForIdle()
                regla.abrirOpciones() // fase 16D: las opciones van plegadas
                val donde = "${w}x$h, $metodo, ${salida::class.simpleName}"
                val marco = regla.onNodeWithTag("marco").getUnclippedBoundsInRoot()
                val dentro = DpRect(marco.left, marco.top, marco.left + w.dp, marco.top + h.dp)
                for (tag in sueltos + parejas.flatMap { it.toList() }) {
                    // fase 29A: el ejemplo va en la fila deslizable; «desplazar hasta» solo mueve la fila a lo ancho
                    if (tag == "rz_ejemplo") regla.onNodeWithTag("fila_ejemplos").performScrollTo()
                    val nodo = regla.onNodeWithTag(tag)
                    nodo.performScrollTo()
                    // con la ventana real más baja que el marco (API 24), lo último del desplazamiento queda bajo la barra del sistema y assertIsDisplayed
                    // falla sin que el diseño esté mal (fase 5B): se comprueba que el nodo cae dentro del marco
                    nodo.assertExists()
                    val v = nodo.getUnclippedBoundsInRoot()
                    assertTrue("$tag queda fuera del marco en $donde: $v", v.top >= dentro.top - 0.5.dp && v.bottom <= dentro.bottom + 0.5.dp)
                    val b = nodo.getUnclippedBoundsInRoot()
                    assertTrue("$tag se sale del ancho en $donde: $b", b.left >= dentro.left - 0.5.dp && b.right <= dentro.right + 0.5.dp)
                }
                for ((p, q) in parejas) {
                    val a = regla.onNodeWithTag(p).getUnclippedBoundsInRoot()
                    val b = regla.onNodeWithTag(q).getUnclippedBoundsInRoot()
                    assertTrue("$p y $q se pisan en $donde: $a $b", !cruza(a, b))
                }
                if (salida !== SalidaRaices.Nada) {
                    for (tag in listOf("rz_grafica_residuo", "rz_grafica_funcion")) {
                        regla.verGrafica(tag) // fase 29A: van en un carrusel
                        regla.waitForIdle()
                        val nodo = regla.onNodeWithTag(tag)
                        nodo.performScrollTo()
                        val b = nodo.getUnclippedBoundsInRoot()
                        assertTrue("$tag se sale del ancho en $donde: $b", b.left >= dentro.left - 0.5.dp && b.right <= dentro.right + 0.5.dp && b.bottom - b.top > 40.dp)
                    }
                }
            }
        }
    }
}
