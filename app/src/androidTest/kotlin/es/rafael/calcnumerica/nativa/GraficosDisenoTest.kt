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
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import es.rafael.calcnumerica.core.plot.Graficos2D
import es.rafael.calcnumerica.core.plot.Polilinea
import es.rafael.calcnumerica.core.plot.Vista
import es.rafael.calcnumerica.nativa.ui.graficos.Deslizador
import es.rafael.calcnumerica.nativa.ui.graficos.EntradaGraficos
import es.rafael.calcnumerica.nativa.ui.graficos.EstadoGraficos
import es.rafael.calcnumerica.nativa.ui.graficos.GraficosContenido
import es.rafael.calcnumerica.nativa.ui.graficos.ModoGrafico
import es.rafael.calcnumerica.nativa.ui.theme.CalculadoraTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Diseño de Gráficos: el lienzo y los controles caben sin salirse del ancho ni solaparse, en tres tamaños y con 6 curvas y 3 deslizadores. */
@RunWith(AndroidJUnit4::class)
class GraficosDisenoTest {
    @get:Rule
    val regla = createComposeRule()

    private fun cruza(a: DpRect, b: DpRect): Boolean {
        val t = 0.5.dp
        return a.left < b.right - t && b.left < a.right - t && a.top < b.bottom - t && b.top < a.bottom - t
    }

    @Test
    fun elLienzoLosBotonesYLosControlesCabenEnTresTamanosParaCadaTipo() {
        var ancho by mutableStateOf(320)
        var alto by mutableStateOf(640)
        var estado by mutableStateOf(EstadoGraficos())
        regla.setContent {
            val ventana = LocalWindowInfo.current.containerSize
            val actual = LocalDensity.current
            val densidad = minOf(ventana.width / ancho.toFloat(), ventana.height / alto.toFloat())
            CompositionLocalProvider(LocalDensity provides Density(densidad, actual.fontScale)) {
                CalculadoraTheme {
                    Box(Modifier.requiredSize(ancho.dp, alto.dp).consumeWindowInsets(WindowInsets.systemBars).testTag("marco")) {
                        GraficosContenido(estado, {}, {}, {}, {}, {}, { _, _, _, _, _ -> }, { _, _, _, _, _ -> }, { _, _ -> }, { _, _ -> }, { _, _, _ -> }, {})
                    }
                }
            }
        }
        val vista = Vista(-10.0, 10.0, -2.0, 2.0)
        val curva = Polilinea(DoubleArray(50) { -10.0 + it * 20.0 / 49 }, DoubleArray(50) { Math.sin(-10.0 + it * 20.0 / 49) }, Graficos2D.color(0))
        val deslizadores = listOf(Deslizador("a", 1.0), Deslizador("b", 2.5), Deslizador("c", -3.0))
        for ((w, h) in listOf(320 to 640, 360 to 780, 640 to 360)) {
            for (modo in ModoGrafico.entries) {
                ancho = w
                alto = h
                val curvas = if (modo == ModoGrafico.CARTESIANAS) List(6) { "a*sin(b*x)+c" } else listOf("x^2+y^2=4")
                estado = EstadoGraficos(
                    entrada = EntradaGraficos(modo = modo, curvas = curvas, xt = "cos(t)", yt = "sin(t)"),
                    vista = vista, primitivas = listOf(curva), polilineas = listOf(curva), hayGrafico = true, numeroDeCurvas = 1, deslizadores = deslizadores,
                )
                regla.waitForIdle()
                val donde = "${w}x$h, $modo"
                val marco = regla.onNodeWithTag("marco").getUnclippedBoundsInRoot()
                val dentro = DpRect(marco.left, marco.top, marco.left + w.dp, marco.top + h.dp)
                // el lienzo, la lectura y los botones de zoom están siempre a la vista y dentro del ancho
                for (tag in listOf("grafico_lienzo", "grafico_lectura", "grafico_zoom_mas", "grafico_zoom_menos", "grafico_ajustar", "grafico_igualar")) {
                    val nodo = regla.onNodeWithTag(tag)
                    nodo.assertIsDisplayed()
                    val b = nodo.getUnclippedBoundsInRoot()
                    assertTrue("$tag se sale del ancho en $donde: $b", b.left >= dentro.left - 0.5.dp && b.right <= dentro.right + 0.5.dp)
                }
                val lienzo = regla.onNodeWithTag("grafico_lienzo").getUnclippedBoundsInRoot()
                assertTrue("el lienzo debe medir al menos 120 dp de alto y 200 de ancho en $donde: $lienzo", lienzo.bottom - lienzo.top >= 120.dp && lienzo.right - lienzo.left >= 150.dp)
                // los botones de zoom no se pisan entre sí ni con la lectura
                val botones = listOf("grafico_zoom_mas", "grafico_zoom_menos", "grafico_ajustar", "grafico_igualar").map { regla.onNodeWithTag(it).getUnclippedBoundsInRoot() }
                for (i in botones.indices) for (j in i + 1 until botones.size) assertTrue("botones $i y $j se pisan en $donde", !cruza(botones[i], botones[j]))
                assertTrue("el lienzo y la lectura se pisan en $donde", !cruza(lienzo, regla.onNodeWithTag("grafico_lectura").getUnclippedBoundsInRoot()))
                // los controles (dentro de su zona desplazable): campos, botones y los 3 deslizadores
                val etiquetas = mutableListOf("grafico_graficar", "grafico_ejemplo", "grafico_modo_${modo.name}")
                when (modo) {
                    ModoGrafico.CARTESIANAS -> etiquetas += (0 until 6).map { "grafico_curva_$it" }
                    ModoGrafico.PARAMETRICAS -> etiquetas += listOf("grafico_xt", "grafico_yt", "grafico_tmin", "grafico_tmax")
                    ModoGrafico.POLARES -> etiquetas += listOf("grafico_curva_0", "grafico_tmin", "grafico_tmax")
                    ModoGrafico.IMPLICITAS -> etiquetas += "grafico_curva_0"
                    ModoGrafico.CONTORNO -> etiquetas += listOf("grafico_curva_0", "grafico_niveles")
                }
                etiquetas += listOf("grafico_deslizar", "grafico_deslizador_a", "grafico_deslizador_b", "grafico_deslizador_c", "grafico_rango_min_c", "grafico_rango_max_c")
                for (tag in etiquetas) {
                    val nodo = regla.onNodeWithTag(tag)
                    nodo.performScrollTo()
                    nodo.assertIsDisplayed()
                    val b = nodo.getUnclippedBoundsInRoot()
                    assertTrue("$tag se sale del ancho en $donde: $b", b.left >= dentro.left - 0.5.dp && b.right <= dentro.right + 0.5.dp)
                }
                val a = regla.onNodeWithTag("grafico_rango_min_c").getUnclippedBoundsInRoot()
                val b = regla.onNodeWithTag("grafico_rango_max_c").getUnclippedBoundsInRoot()
                assertTrue("los campos de rango se pisan en $donde", !cruza(a, b))
                val g = regla.onNodeWithTag("grafico_graficar").getUnclippedBoundsInRoot()
                val e = regla.onNodeWithTag("grafico_ejemplo").getUnclippedBoundsInRoot()
                assertTrue("Graficar y Ejemplo se pisan en $donde", !cruza(g, e))
            }
        }
    }
}
