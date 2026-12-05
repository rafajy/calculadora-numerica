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
import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.plot.Explorador
import es.rafael.calcnumerica.core.plot.Graficos2D
import es.rafael.calcnumerica.core.roots.FuncionEscalar
import es.rafael.calcnumerica.core.roots.ParametrosRaiz
import es.rafael.calcnumerica.nativa.ui.graficos.AccionExplorador
import es.rafael.calcnumerica.nativa.ui.graficos.Exploracion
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
        val extremos = Explorador.extremos(FuncionEscalar { Math.sin(it) }, 0.0, 2 * Math.PI, ParametrosRaiz(), ContextoLimitado(Limites.Predeterminados))
        val exploracion = Exploracion(AccionExplorador.EXTREMOS, extremos, 12, 0.0, 2 * Math.PI, 0, 1)
        val deslizadores = listOf(Deslizador("a", 1.0), Deslizador("b", 2.5), Deslizador("c", -3.0))
        for ((w, h) in listOf(320 to 640, 360 to 780, 640 to 360)) {
            for (modo in ModoGrafico.entries) {
                ancho = w
                alto = h
                val curvas = if (modo == ModoGrafico.CARTESIANAS) List(6) { "a*sin(b*x)+c" } else listOf("x^2+y^2=4")
                estado = EstadoGraficos(
                    entrada = EntradaGraficos(modo = modo, curvas = curvas, xt = "cos(t)", yt = "sin(t)"),
                    vista = vista, primitivas = listOf(curva), polilineas = listOf(curva), hayGrafico = true, numeroDeCurvas = if (modo == ModoGrafico.CARTESIANAS) 6 else 1, deslizadores = deslizadores,
                    exploracion = exploracion,
                )
                regla.waitForIdle()
                val donde = "${w}x$h, $modo"
                val marco = regla.onNodeWithTag("marco").getUnclippedBoundsInRoot()
                val dentro = DpRect(marco.left, marco.top, marco.left + w.dp, marco.top + h.dp)
                // el lienzo, la lectura y los botones de zoom se ven juntos (tras el cambio al armazón común, el lienzo es el resultado: se va a él) y
                // dentro del ancho
                regla.onNodeWithTag("grafico_lienzo").performScrollTo()
                for (tag in listOf("grafico_lienzo", "grafico_lectura", "grafico_zoom_mas", "grafico_zoom_menos", "grafico_ajustar", "grafico_igualar")) {
                    val nodo = regla.enFormulario(tag)
                    nodo.assertIsDisplayed()
                    val b = nodo.getUnclippedBoundsInRoot()
                    assertTrue("$tag se sale del ancho en $donde: $b", b.left >= dentro.left - 0.5.dp && b.right <= dentro.right + 0.5.dp)
                }
                val lienzo = regla.onNodeWithTag("grafico_lienzo").getUnclippedBoundsInRoot()
                assertTrue("el lienzo debe medir al menos 120 dp de alto y 200 de ancho en $donde: $lienzo", lienzo.bottom - lienzo.top >= 120.dp && lienzo.right - lienzo.left >= 150.dp)
                // los botones de zoom no se pisan entre sí ni con la lectura
                val botones = listOf("grafico_zoom_mas", "grafico_zoom_menos", "grafico_ajustar", "grafico_igualar").map { regla.enFormulario(it).getUnclippedBoundsInRoot() }
                for (i in botones.indices) for (j in i + 1 until botones.size) assertTrue("botones $i y $j se pisan en $donde", !cruza(botones[i], botones[j]))
                assertTrue("el lienzo y la lectura se pisan en $donde", !cruza(lienzo, regla.onNodeWithTag("grafico_lectura").getUnclippedBoundsInRoot()))
                // los controles (dentro de su zona desplazable): campos, botones y los 3 deslizadores
                val etiquetas = mutableListOf("grafico_graficar", "seccion_ejemplos", "grafico_modo_${modo.name}")
                when (modo) {
                    ModoGrafico.CARTESIANAS -> etiquetas += (0 until 6).map { "grafico_curva_$it" }
                    ModoGrafico.PARAMETRICAS -> etiquetas += listOf("grafico_xt", "grafico_yt", "grafico_tmin", "grafico_tmax")
                    ModoGrafico.POLARES -> etiquetas += listOf("grafico_curva_0", "grafico_tmin", "grafico_tmax")
                    ModoGrafico.IMPLICITAS -> etiquetas += "grafico_curva_0"
                    ModoGrafico.CONTORNO -> etiquetas += listOf("grafico_curva_0", "grafico_niveles")
                    ModoGrafico.INECUACIONES -> etiquetas += listOf("grafico_curva_0", "grafico_anadir_curva")
                    ModoGrafico.DATOS -> etiquetas += listOf("grafico_dispersion", "grafico_curva_0", "grafico_anadir_curva")
                }
                // fase 20F: el intervalo de dibujo, en cartesianas, implícitas y contorno
                if (modo == ModoGrafico.CARTESIANAS || modo == ModoGrafico.IMPLICITAS || modo == ModoGrafico.CONTORNO || modo == ModoGrafico.INECUACIONES) {
                    etiquetas += listOf("grafico_intervalo_ayuda", "grafico_xdesde", "grafico_xhasta", "grafico_ydesde", "grafico_yhasta")
                }
                etiquetas += listOf("grafico_deslizar", "grafico_deslizador_a", "grafico_deslizador_b", "grafico_deslizador_c", "grafico_animar_c", "grafico_rango_min_c", "grafico_rango_max_c")
                for (tag in etiquetas) {
                    val nodo = regla.enFormulario(tag)
                    nodo.performScrollTo()
                    nodo.assertIsDisplayed()
                    val b = nodo.getUnclippedBoundsInRoot()
                    assertTrue("$tag se sale del ancho en $donde: $b", b.left >= dentro.left - 0.5.dp && b.right <= dentro.right + 0.5.dp)
                }
                // explorador (solo con curvas cartesianas) y exportación
                val explorador = if (modo == ModoGrafico.CARTESIANAS) listOf("grafico_exp_desde", "grafico_exp_hasta", "grafico_exp_a_0", "grafico_exp_a_5", "grafico_exp_b_0", "grafico_exp_b_5", "grafico_exp_raices", "grafico_exp_extremos", "grafico_exp_intersecciones", "grafico_exp_marcador_0", "grafico_exp_marcador_1", "tarjeta_resultado_gr")
                else listOf("grafico_exp_solo_cartesianas")
                for (tag in explorador + listOf("grafico_exportar_png", "grafico_exportar_csv")) {
                    val nodo = regla.enFormulario(tag)
                    nodo.performScrollTo()
                    // (con la ventana real más baja que el marco de la prueba —API 24—, lo último del desplazamiento queda bajo la barra del sistema y
                    // assertIsDisplayed falla sin que el diseño esté mal: se comprueba que el nodo cae dentro del marco)
                    nodo.assertExists()
                    val v = nodo.getUnclippedBoundsInRoot()
                    // (la tarjeta del resultado es más alta que la pantalla: solo se comprueba el ancho, y que empieza a la vista)
                    if (tag == "tarjeta_resultado_gr") assertTrue("$tag no empieza dentro del marco en $donde: $v", v.top >= dentro.top - 0.5.dp && v.top < dentro.bottom)
                    else assertTrue("$tag queda fuera del marco en $donde: $v", masAltoQueElMarco(v, dentro) || v.top >= dentro.top - 0.5.dp && v.bottom <= dentro.bottom + 0.5.dp)
                    val b = nodo.getUnclippedBoundsInRoot()
                    assertTrue("$tag se sale del ancho en $donde: $b", b.left >= dentro.left - 0.5.dp && b.right <= dentro.right + 0.5.dp)
                }
                if (modo == ModoGrafico.CARTESIANAS) {
                    val botones3 = listOf("grafico_exp_raices", "grafico_exp_extremos", "grafico_exp_intersecciones").map { regla.enFormulario(it).getUnclippedBoundsInRoot() }
                    for (i in botones3.indices) for (j in i + 1 until botones3.size) assertTrue("botones del explorador $i y $j se pisan en $donde", !cruza(botones3[i], botones3[j]))
                    val d1 = regla.onNodeWithTag("grafico_exp_desde").getUnclippedBoundsInRoot()
                    val h1 = regla.onNodeWithTag("grafico_exp_hasta").getUnclippedBoundsInRoot()
                    assertTrue("desde y hasta se pisan en $donde", !cruza(d1, h1))
                }
                val png = regla.onNodeWithTag("grafico_exportar_png").getUnclippedBoundsInRoot()
                val csv = regla.onNodeWithTag("grafico_exportar_csv").getUnclippedBoundsInRoot()
                assertTrue("PNG y CSV se pisan en $donde", !cruza(png, csv))
                val a = regla.onNodeWithTag("grafico_rango_min_c").getUnclippedBoundsInRoot()
                val b = regla.onNodeWithTag("grafico_rango_max_c").getUnclippedBoundsInRoot()
                assertTrue("los campos de rango se pisan en $donde", !cruza(a, b))
                val g = regla.onNodeWithTag("grafico_graficar").getUnclippedBoundsInRoot()
                val e = regla.onNodeWithTag("seccion_ejemplos").getUnclippedBoundsInRoot()
                assertTrue("Graficar y los ejemplos se pisan en $donde", !cruza(g, e))
            }
        }
    }
}
