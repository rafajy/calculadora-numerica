package es.rafael.calcnumerica.nativa

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.click
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import androidx.compose.ui.test.swipe
import androidx.test.ext.junit.runners.AndroidJUnit4
import es.rafael.calcnumerica.nativa.ui.graficos.ModoGrafico
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

/** El módulo Gráficos 2D en la interfaz real (fase 5A): tipos de gráfico, gestos táctiles, lectura al tocar y deslizadores. */
@RunWith(AndroidJUnit4::class)
class GraficosUiTest {
    private val regla = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val cadena: RuleChain = RuleChain.outerRule(SesionLimpia()).around(regla)

    private fun existe(etiqueta: String) = regla.onAllNodesWithTag(etiqueta, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun abrir() {
        regla.onNodeWithTag("boton_modulos").performClick()
        regla.onNodeWithTag("modulo_graficos").performScrollTo().performClick()
        regla.onNodeWithTag("pantalla_graficos").assertIsDisplayed()
    }

    private fun modo(m: ModoGrafico) {
        regla.onNodeWithTag("grafico_modo_${m.name}").performScrollTo().performClick()
    }

    private fun graficar() {
        regla.onNodeWithTag("grafico_graficar").performScrollTo().performClick()
    }

    /** Espera a que el muestreo en segundo plano termine (la barra de progreso desaparece). */
    private fun esperar() {
        regla.waitUntil(30_000) { !existe("grafico_progreso") }
        regla.waitForIdle()
    }

    /** Los límites de la vista, leídos de la descripción accesible del lienzo: [xMin, xMax, yMin, yMax]. */
    private fun vista(): DoubleArray {
        val d = regla.onNodeWithTag("grafico_lienzo").fetchSemanticsNode().config[SemanticsProperties.StateDescription]
        val numeros = Regex("-?\\d+(?:,\\d+)?(?:e[+-]?\\d+)?").findAll(d).map { it.value.replace(',', '.').toDouble() }.toList()
        assertEquals("descripción: $d", 4, numeros.size)
        return numeros.toDoubleArray()
    }

    private fun texto(etiqueta: String) = regla.onNodeWithTag(etiqueta, useUnmergedTree = true).fetchSemanticsNode().config[SemanticsProperties.Text].joinToString("") { it.text }

    @Test
    fun cadaTipoDeGraficoDibujaSuEjemploConLaPantallaIntacta() {
        abrir()
        for (m in ModoGrafico.entries) {
            modo(m)
            regla.onNodeWithTag("grafico_ejemplo").performScrollTo().performClick()
            graficar()
            esperar()
            assertTrue("sin error en $m", !existe("gr_error_grafico_curva_0") && !existe("gr_error_grafico_xt"))
            regla.onNodeWithTag("grafico_lienzo").assertIsDisplayed()
            if (PUEDE_CAPTURAR) {
                // la curva, la rejilla y los textos: bastantes colores; y el resto de la pantalla NO queda tapado por el fondo del gráfico (error de la 3A)
                assertTrue("el gráfico de $m parece vacío", regla.onNodeWithTag("grafico_lienzo").coloresVisibles() > 8)
                regla.onNodeWithTag("grafico_graficar").performScrollTo()
                assertTrue("el botón Graficar quedó tapado en $m", regla.onNodeWithTag("grafico_graficar").coloresVisibles() > 2)
            }
        }
    }

    @Test
    fun elPellizcoAcercaYElArrastreMueveLaVista() {
        abrir()
        regla.onNodeWithTag("grafico_curva_0").performTextReplacement("sin(x)")
        graficar()
        esperar()
        val v0 = vista()
        // dos dedos que se separan: acerca (la anchura de la vista disminuye)
        regla.onNodeWithTag("grafico_lienzo").performTouchInput {
            val c = center
            pinch(Offset(c.x - 40f, c.y), Offset(c.x - 160f, c.y), Offset(c.x + 40f, c.y), Offset(c.x + 160f, c.y))
        }
        esperar()
        val v1 = vista()
        assertTrue("el pellizco debe acercar: ${v0.toList()} → ${v1.toList()}", (v1[1] - v1[0]) < 0.6 * (v0[1] - v0[0]))
        // arrastrar hacia la izquierda mueve la vista hacia la derecha (el contenido sigue al dedo)
        regla.onNodeWithTag("grafico_lienzo").performTouchInput { swipe(Offset(center.x + 100f, center.y), Offset(center.x - 100f, center.y), 300) }
        esperar()
        val v2 = vista()
        assertTrue("arrastrar a la izquierda mueve la vista a la derecha: ${v1.toList()} → ${v2.toList()}", v2[0] > v1[0] + 0.05 * (v1[1] - v1[0]))
        assertEquals("el arrastre horizontal no cambia el zoom", v1[1] - v1[0], v2[1] - v2[0], 0.02 * (v1[1] - v1[0]))
        // Ajustar vuelve a la vista inicial
        regla.onNodeWithTag("grafico_ajustar").performClick()
        esperar()
        val v3 = vista()
        assertEquals(v0[0], v3[0], 0.01 * (v0[1] - v0[0]))
        assertEquals(v0[1], v3[1], 0.01 * (v0[1] - v0[0]))
    }

    @Test
    fun losBotonesDeZoomAcercanYAlejan() {
        abrir()
        regla.onNodeWithTag("grafico_curva_0").performTextReplacement("x^2")
        graficar()
        esperar()
        val v0 = vista()
        regla.onNodeWithTag("grafico_zoom_mas").performClick()
        esperar()
        val v1 = vista()
        assertEquals((v0[1] - v0[0]) / 1.5, v1[1] - v1[0], 0.01 * (v0[1] - v0[0]))
        regla.onNodeWithTag("grafico_zoom_menos").performClick()
        esperar()
        val v2 = vista()
        assertEquals(v0[1] - v0[0], v2[1] - v2[0], 0.01 * (v0[1] - v0[0]))
        regla.onNodeWithTag("grafico_igualar").performClick()
        esperar()
        val v3 = vista()
        assertTrue("1:1 deja una vista válida", v3[1] > v3[0] && v3[3] > v3[2])
    }

    @Test
    fun tocarLaGraficaMuestraLasCoordenadasDelPuntoMasCercanoDeLaCurva() {
        abrir()
        regla.onNodeWithTag("grafico_curva_0").performTextReplacement("x")
        graficar()
        esperar()
        // y = x pasa por el centro de la zona de dibujo
        regla.onNodeWithTag("grafico_lectura").assertTextContains("Toca la gráfica", substring = true)
        regla.onNodeWithTag("grafico_lienzo").performTouchInput { click(center) }
        regla.waitUntil(10_000) { texto("grafico_lectura").startsWith("Curva 1") || texto("grafico_lectura").startsWith("Punto") }
        val t = texto("grafico_lectura")
        val numeros = Regex("-?\\d+(?:,\\d+)?").findAll(t.substringAfter("x =")).map { it.value.replace(',', '.').toDouble() }.toList()
        assertTrue("lectura: $t", t.startsWith("Curva 1") && numeros.size >= 2 && Math.abs(numeros[0] - numeros[1]) < 0.2 * (1 + Math.abs(numeros[0])))
    }

    @Test
    fun losParametrosLibresTienenDeslizadorYMoverloCambiaElValor() {
        abrir()
        modo(ModoGrafico.CARTESIANAS)
        regla.onNodeWithTag("grafico_ejemplo").performScrollTo().performClick() // sin(x) y a*cos(b*x)
        graficar()
        esperar()
        regla.onNodeWithTag("grafico_deslizador_a").performScrollTo().assertIsDisplayed()
        regla.onNodeWithTag("grafico_deslizador_b").assertExists()
        regla.onNodeWithTag("grafico_deslizador_a").performSemanticsAction(SemanticsActions.SetProgress) { it(3f) }
        regla.waitUntil(10_000) { texto("grafico_param_valor_a") == "a = 3" }
        esperar()
        // el rango se puede cambiar
        regla.onNodeWithTag("grafico_rango_max_a").performScrollTo().performTextReplacement("10")
        regla.onNodeWithTag("grafico_deslizador_a").performSemanticsAction(SemanticsActions.SetProgress) { it(8f) }
        regla.waitUntil(10_000) { texto("grafico_param_valor_a") == "a = 8" }
    }

    @Test
    fun unaExpresionMalEscritaSeSenalaEnSuCampoYSeCorrigeSinPerderLoDemas() {
        abrir()
        graficar()
        regla.onNodeWithTag("gr_error_grafico_curva_0").performScrollTo().assertIsDisplayed()
        regla.onNodeWithTag("grafico_curva_0").performTextReplacement("sin(x")
        graficar()
        regla.onNodeWithTag("gr_error_grafico_curva_0").performScrollTo().assertIsDisplayed()
        regla.onNodeWithTag("grafico_curva_0").performTextReplacement("sin(x)")
        graficar()
        esperar()
        assertTrue(!existe("gr_error_grafico_curva_0"))
    }

    @Test
    fun sePuedenAnadirYQuitarCurvasHastaSeis() {
        abrir()
        for (k in 1..5) regla.onNodeWithTag("grafico_anadir_curva").performScrollTo().performClick()
        regla.onAllNodesWithTag("grafico_anadir_curva").assertCountEquals(0)
        for ((i, f) in listOf("sin(x)", "cos(x)", "x/3", "x^2/9-1", "abs(x)/3", "-x/2").withIndex()) regla.onNodeWithTag("grafico_curva_$i").performScrollTo().performTextReplacement(f)
        graficar()
        esperar()
        regla.onNodeWithTag("grafico_lienzo").assertIsDisplayed()
        regla.onNodeWithTag("grafico_quitar_5").performScrollTo().performClick()
        regla.onNodeWithTag("grafico_anadir_curva").assertExists()
    }

    @Test
    fun atrasVuelveAlCatalogo() {
        abrir()
        regla.onNodeWithTag("boton_volver").performClick()
        regla.onNodeWithTag("modulo_graficos").assertExists()
    }

    @Test
    fun elExploradorMarcaLosExtremosDeSinXConSuResiduoYElResultadoCompleto() {
        abrir()
        regla.onNodeWithTag("grafico_curva_0").performTextReplacement("sin(x)")
        graficar()
        esperar()
        regla.onNodeWithTag("grafico_exp_desde").performScrollTo().performTextReplacement("0")
        regla.onNodeWithTag("grafico_exp_hasta").performTextReplacement("2*pi")
        regla.onNodeWithTag("grafico_exp_extremos").performScrollTo().performClick()
        regla.waitUntil(30_000) { existe("grafico_exp_marcador_1") }
        regla.onNodeWithTag("grafico_exp_marcador_0", useUnmergedTree = true).assertTextContains("Máximo", substring = true)
        regla.onNodeWithTag("grafico_exp_marcador_0", useUnmergedTree = true).assertTextContains("x = 1,5707963", substring = true)
        regla.onNodeWithTag("grafico_exp_marcador_1", useUnmergedTree = true).assertTextContains("Mínimo", substring = true)
        regla.onNodeWithTag("tarjeta_resultado_gr").performScrollTo().assertIsDisplayed()
        // los marcadores se ven en el gráfico (puntos rojo y azul) y la pantalla no queda tapada
        if (PUEDE_CAPTURAR) {
            assertTrue(regla.onNodeWithTag("grafico_lienzo").coloresVisibles() > 8)
            regla.onNodeWithTag("grafico_exp_extremos").performScrollTo()
            assertTrue(regla.onNodeWithTag("grafico_exp_extremos").coloresVisibles() > 2)
        }
    }

    @Test
    fun elExploradorHallaLasRaicesYLasInterseccionesDeDosCurvas() {
        abrir()
        regla.onNodeWithTag("grafico_anadir_curva").performScrollTo().performClick()
        regla.onNodeWithTag("grafico_curva_0").performTextReplacement("x^2")
        regla.onNodeWithTag("grafico_curva_1").performTextReplacement("x+2")
        graficar()
        esperar()
        regla.onNodeWithTag("grafico_exp_desde").performScrollTo().performTextReplacement("-3")
        regla.onNodeWithTag("grafico_exp_hasta").performTextReplacement("3")
        regla.onNodeWithTag("grafico_exp_b_1").performScrollTo().performClick()
        regla.onNodeWithTag("grafico_exp_intersecciones").performScrollTo().performClick()
        regla.waitUntil(30_000) { existe("grafico_exp_marcador_1") }
        regla.onNodeWithTag("grafico_exp_marcador_0", useUnmergedTree = true).assertTextContains("Intersección", substring = true)
        regla.onNodeWithTag("grafico_exp_marcador_0", useUnmergedTree = true).assertTextContains("x = -1", substring = true)
        regla.onNodeWithTag("grafico_exp_marcador_1", useUnmergedTree = true).assertTextContains("x = 2", substring = true)
        // dos curvas iguales: error en su sitio
        regla.onNodeWithTag("grafico_exp_b_0").performScrollTo().performClick()
        regla.onNodeWithTag("grafico_exp_intersecciones").performScrollTo().performClick()
        regla.onNodeWithTag("gr_error_exp_curva_b").performScrollTo().assertIsDisplayed()
        // raíces de la curva 1 (x²): la raíz doble en 0
        regla.onNodeWithTag("grafico_exp_raices").performScrollTo().performClick()
        regla.waitUntil(30_000) { existe("grafico_exp_marcador_0") && !existe("gr_error_exp_curva_b") }
        regla.onNodeWithTag("grafico_exp_marcador_0", useUnmergedTree = true).assertTextContains("Raíz", substring = true)
    }

    @Test
    fun exportarCsvAbreSuDialogoConOpcionesYSinGraficoLosBotonesEstanDesactivados() {
        abrir()
        regla.onNodeWithTag("grafico_exportar_csv").performScrollTo().assertIsNotEnabled()
        regla.onNodeWithTag("grafico_exportar_png").assertIsNotEnabled()
        regla.onNodeWithTag("grafico_curva_0").performTextReplacement("x^2")
        graficar()
        esperar()
        regla.onNodeWithTag("grafico_exportar_csv").performScrollTo().assertIsEnabled().performClick()
        regla.onNodeWithTag("dialogo_exportar_csv").assertIsDisplayed()
    }

    @Test
    fun elExploradorAvisaSiElGraficoNoEsCartesiano() {
        abrir()
        modo(ModoGrafico.IMPLICITAS)
        regla.onNodeWithTag("grafico_ejemplo").performScrollTo().performClick()
        graficar()
        esperar()
        regla.onNodeWithTag("grafico_exp_solo_cartesianas").performScrollTo().assertIsDisplayed()
    }

    /** Fase 20F: «x desde» y «x hasta» fijan el intervalo de dibujo y la ventana; «Ajustar» vuelve a él. */
    @Test
    fun elIntervaloDeDibujoFijaLaVentana() {
        abrir()
        regla.onNodeWithTag("grafico_curva_0").performTextReplacement("sin(x)")
        regla.onNodeWithTag("grafico_xdesde").performScrollTo().performTextReplacement("0")
        regla.onNodeWithTag("grafico_xhasta").performScrollTo().performTextReplacement("3")
        graficar()
        esperar()
        val v = vista()
        assertEquals(0.0, v[0], 1e-6)
        assertEquals(3.0, v[1], 1e-6)
        regla.onNodeWithTag("grafico_zoom_menos").performClick()
        esperar()
        regla.onNodeWithTag("grafico_ajustar").performClick()
        esperar()
        val w = vista()
        assertEquals(0.0, w[0], 1e-6)
        assertEquals(3.0, w[1], 1e-6)
        // un intervalo al revés se señala en su campo
        regla.onNodeWithTag("grafico_xhasta").performScrollTo().performTextReplacement("-1")
        graficar()
        regla.onNodeWithTag("gr_error_grafico_xhasta", useUnmergedTree = true).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun laRegionDeUnaInecuacionSeAnimaConSuDeslizadorYLosDatosDanCajas() {
        // fase 27H: el ejemplo de inecuaciones (disco de radio a e y ≥ x) con ▶ en el deslizador de a, y el de datos (cajas)
        abrir()
        modo(ModoGrafico.INECUACIONES)
        regla.onNodeWithTag("grafico_ejemplo").performScrollTo().performClick()
        graficar()
        esperar()
        regla.onNodeWithTag("grafico_lienzo").assertIsDisplayed()
        regla.waitUntil(10_000) { existe("grafico_param_valor_a") }
        val antes = texto("grafico_param_valor_a")
        regla.onNodeWithTag("grafico_animar_a").performScrollTo().performClick()
        regla.waitUntil(20_000) { texto("grafico_param_valor_a") != antes }
        modo(ModoGrafico.DATOS)
        regla.onNodeWithTag("grafico_ejemplo").performScrollTo().performClick()
        graficar()
        esperar()
        regla.onNodeWithTag("grafico_lienzo").assertIsDisplayed()
        regla.onNodeWithTag("grafico_dispersion").performScrollTo().assertIsDisplayed()
    }
}
