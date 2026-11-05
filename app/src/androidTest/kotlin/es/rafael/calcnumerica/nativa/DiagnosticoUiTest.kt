package es.rafael.calcnumerica.nativa

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.nativa.ejecucion.EstadoTrabajo
import es.rafael.calcnumerica.nativa.ui.diagnostico.AccionesDiagnostico
import es.rafael.calcnumerica.nativa.ui.diagnostico.DiagnosticoContenido
import es.rafael.calcnumerica.nativa.ui.diagnostico.EstadoDiagnostico
import es.rafael.calcnumerica.nativa.ui.diagnostico.LineaVariable
import es.rafael.calcnumerica.nativa.ui.diagnostico.SalidaExpresion
import es.rafael.calcnumerica.nativa.ui.theme.CalculadoraTheme
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.rules.RuleChain
import org.junit.Test
import org.junit.runner.RunWith

/** Interfaz real: navegación, Atrás, expresiones, cálculo con progreso y cancelación. */
@RunWith(AndroidJUnit4::class)
class DiagnosticoUiTest {
    private val regla = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val cadena: RuleChain = RuleChain.outerRule(SesionLimpia()).around(regla)

    /** La pantalla principal es la calculadora: el diagnóstico se abre desde el catálogo de módulos. */
    @Before
    fun irAlDiagnostico() {
        regla.onNodeWithTag("boton_modulos").performClick()
        regla.onNodeWithTag("modulo_diagnostico").performScrollTo().performClick()
        regla.waitForIdle()
    }

    private fun existe(etiqueta: String) = regla.onAllNodesWithTag(etiqueta).fetchSemanticsNodes().isNotEmpty()

    private fun calcular(texto: String) {
        regla.onNodeWithTag("campo_expresion").performTextReplacement(texto)
        regla.onNodeWithTag("boton_calcular").performClick()
    }

    @Test
    fun entornoMuestraQueNoHayPermisosYAtrasVuelve() {
        regla.onNodeWithTag("boton_entorno").performClick()
        regla.onNodeWithTag("pantalla_entorno").assertIsDisplayed()
        regla.onNodeWithTag("texto_sin_permisos").assertIsDisplayed()
        regla.runOnUiThread { regla.activity.onBackPressedDispatcher.onBackPressed() }
        regla.waitForIdle()
        regla.onNodeWithTag("campo_expresion").assertIsDisplayed()
    }

    @Test
    fun botonVolverTambienRegresa() {
        regla.onNodeWithTag("boton_entorno").performClick()
        regla.onNodeWithTag("boton_volver").performClick()
        regla.waitForIdle()
        regla.onNodeWithTag("campo_expresion").assertIsDisplayed()
    }

    @Test
    fun unaExpresionSeEscribeSeCalculaYMuestraSuResultado() {
        regla.onNodeWithTag("campo_expresion").performTextInput("2^3^2")
        regla.onNodeWithTag("boton_calcular").performClick()
        regla.waitUntil(timeoutMillis = 30_000) { existe("tarjeta_resultado_expr") }
        regla.onNodeWithTag("texto_valor_expr").assertTextContains("512", substring = true)
    }

    @Test
    fun elModoDeAnguloCambiaElResultadoYUnComplejoSeMuestraConSuParteImaginaria() {
        calcular("sin(30)")
        regla.waitUntil(timeoutMillis = 30_000) { existe("texto_valor_expr") }
        regla.onNodeWithTag("texto_valor_expr").assertTextContains("-0,98803162409", substring = true)
        regla.onNodeWithTag("modo_grados").performClick()
        calcular("sin(30)")
        regla.waitUntil(timeoutMillis = 30_000) { existe("texto_exacto_expr") }
        regla.onNodeWithTag("texto_valor_expr").assertTextContains("0,5", substring = true)
        regla.onNodeWithTag("texto_exacto_expr").assertTextContains("1/2", substring = true)
        regla.onNodeWithTag("modo_radianes").performClick()
        calcular("sqrt(-4)")
        regla.waitUntil(timeoutMillis = 30_000) { regla.onAllNodesWithTag("texto_valor_expr").fetchSemanticsNodes().isNotEmpty() }
        regla.onNodeWithTag("texto_valor_expr").assertTextContains("0 + 2i", substring = true)
    }

    @Test
    fun unErrorDeSintaxisSenalaElCaracterConUnMarcador() {
        calcular("2+*3")
        regla.waitUntil(timeoutMillis = 30_000) { existe("tarjeta_error_expresion") }
        regla.onNodeWithTag("texto_error_expr").assertTextContains("carácter 3", substring = true)
        regla.onNodeWithTag("texto_expresion_evaluada").assertTextContains("2+*3")
        regla.onNodeWithTag("marcador_error").assertTextContains("  ^", substring = true)
    }

    @Test
    fun lasVariablesPersistenEntreCalculos() {
        calcular("a=3")
        regla.waitUntil(timeoutMillis = 30_000) { existe("variable_a") }
        calcular("b=a^2+1")
        regla.waitUntil(timeoutMillis = 30_000) { existe("variable_b") }
        regla.onNodeWithTag("variable_b").assertTextContains("b = a^2+1", substring = true)
        regla.onNodeWithTag("variable_b").assertTextContains("10", substring = true)
        calcular("2b")
        regla.waitUntil(timeoutMillis = 30_000) { existe("sesion_ans") }
        regla.onNodeWithTag("sesion_ans").assertTextContains("20", substring = true)
    }

    @Test
    fun sumaDeDiezALaSieteMuestraElResultadoEnElFormatoComun() {
        regla.onNodeWithTag("boton_1e7").performScrollTo().performClick()
        regla.waitUntil(timeoutMillis = 120_000) { existe("tarjeta_resultado") }
        // 1.6449339668482315 con coma decimal; se comprueban 14 cifras para no depender del último ulp.
        regla.onNodeWithTag("texto_valor").assertTextContains("1,64493396684823", substring = true)
    }

    @Test
    fun cancelarDetieneLaSumaDeDiezALaNueve() {
        regla.onNodeWithTag("boton_1e9").performScrollTo().performClick()
        regla.waitUntil(timeoutMillis = 30_000) { existe("boton_cancelar") }
        regla.onNodeWithTag("boton_cancelar").performScrollTo().performClick()
        regla.waitUntil(timeoutMillis = 30_000) { existe("tarjeta_resultado") }
        regla.onNodeWithTag("texto_error").assertTextContains("cancelado", substring = true, ignoreCase = true)
    }
}

/** Sin recortes ni desbordes horizontales en 320×640, 360×780 y horizontal (SPEC §16). */
@RunWith(AndroidJUnit4::class)
class DiagnosticoDisenoTest {
    @get:Rule
    val regla = createComposeRule()

    private val exito = EstadoTrabajo.Terminado(
        Resultado.exito(
            Valor.Escalar(1.6449340658482265),
            CriterioParada.PasosFijos(1_000_000_000L),
            MetodoId.SUMA_COMPENSADA,
            iteraciones = 954,
            evaluaciones = 1_000_000_000L,
        ),
    )
    private val fallo = EstadoTrabajo.Terminado(Resultado.fallo(ErrorNumerico.LimiteTiempo(2_000L), evaluaciones = 123_456L))

    private val sesion = EstadoDiagnostico(
        salidaExpresion = SalidaExpresion(
            "b*f(2)",
            Resultado.exito(Valor.Escalar(50.0), CriterioParada.MetodoDirecto, MetodoId.EVALUAR_EXPRESION, evaluaciones = 9),
        ),
        ans = Valor.Escalar(50.0),
        variables = listOf(
            LineaVariable("a", null, Valor.Escalar(3.0)),
            LineaVariable("b", "a^2+1", Valor.Escalar(10.0)),
            LineaVariable("matriz_con_nombre_largo", "[[1,2,3],[4,5,6],[7,8,9]]*[[1],[2],[3]]", Valor.Matriz(3, 1, doubleArrayOf(14.0, 32.0, 50.0))),
        ),
        funciones = listOf("f(x) = x^2+1", "g(x, y, a) = a*x*y + sin(x)*cos(y)/(1+x^2+y^2)"),
    )

    private val errorDeSintaxis = EstadoDiagnostico(
        salidaExpresion = SalidaExpresion("2+*3", Resultado.fallo(ErrorNumerico.ExpresionInvalida(2, "no se esperaba «*»"))),
    )

    private val errorLargo = EstadoDiagnostico(
        salidaExpresion = SalidaExpresion(
            "1+".repeat(40) + "*",
            Resultado.fallo(ErrorNumerico.ExpresionInvalida(80, "no se esperaba «*»")),
        ),
    )

    @Test
    fun ningunControlSeSaleDelAnchoEnTamanosDeMovil() {
        var ancho by mutableStateOf(320)
        var alto by mutableStateOf(640)
        var estado by mutableStateOf(EstadoDiagnostico())
        regla.setContent {
            // La ventana del emulador no mide 640×360 dp en horizontal: se reduce la densidad para que el
            // tamaño LÓGICO (dp) quepa entero. La disposición solo depende de dp y sp, así que la
            // geometría que se mide es exactamente la de un móvil de ese tamaño.
            val ventana = LocalWindowInfo.current.containerSize
            val actual = LocalDensity.current
            val densidad = minOf(ventana.width / ancho.toFloat(), ventana.height / alto.toFloat())
            CompositionLocalProvider(LocalDensity provides Density(densidad, actual.fontScale)) {
                CalculadoraTheme {
                    // Se descuentan las barras del sistema: en API 37 se dibujan encima del contenido y, con la
                    // densidad escalada, sus márgenes serían desproporcionados. Lo que se mide es el contenido.
                    Box(Modifier.requiredSize(ancho.dp, alto.dp).consumeWindowInsets(WindowInsets.systemBars).testTag("marco")) {
                        DiagnosticoContenido(estado, AccionesDiagnostico.Vacias)
                    }
                }
            }
        }
        val estados = listOf(
            EstadoDiagnostico(),
            EstadoDiagnostico(trabajo = EstadoTrabajo.EnCurso(0.37, "Sumando términos")),
            EstadoDiagnostico(trabajo = EstadoTrabajo.EnCurso(null, null)),
            EstadoDiagnostico(trabajo = exito, duracionMs = 3_456L, referencia = 1.6449340658482265),
            EstadoDiagnostico(trabajo = fallo, duracionMs = 2_001L),
            sesion,
            sesion.copy(trabajo = exito, duracionMs = 3_456L, referencia = 1.6449340658482265),
            errorDeSintaxis,
            errorLargo,
        )
        val etiquetas = listOf(
            "boton_entorno", "campo_expresion", "boton_calcular", "tarjeta_resultado_expr", "tarjeta_error_expresion",
            "tarjeta_sesion", "boton_1e7", "boton_1e9", "boton_1e9_limite", "boton_cancelar", "tarjeta_progreso", "tarjeta_resultado",
        )
        for ((w, h) in listOf(320 to 640, 360 to 780, 640 to 360)) {
            for (e in estados) {
                ancho = w
                alto = h
                estado = e
                regla.waitForIdle()
                val marco = regla.onNodeWithTag("marco").getUnclippedBoundsInRoot()
                val donde = "${w}x$h con $e"
                try {
                    // lo de arriba (barra, campo y botón de calcular) debe verse sin desplazarse
                    regla.onNodeWithTag("boton_entorno").assertIsDisplayed()
                    regla.onNodeWithTag("campo_expresion").assertIsDisplayed()
                    regla.onNodeWithTag("boton_calcular").assertIsDisplayed()
                } catch (ex: AssertionError) {
                    throw AssertionError("No se ve un control en $donde: ${ex.message}", ex)
                }
                for (etiqueta in etiquetas) {
                    if (regla.onAllNodesWithTag(etiqueta).fetchSemanticsNodes().isEmpty()) continue
                    val b = regla.onNodeWithTag(etiqueta).getUnclippedBoundsInRoot()
                    assertTrue("$etiqueta se sale por la izquierda en $donde", b.left >= marco.left - 0.5.dp)
                    assertTrue("$etiqueta se sale por la derecha en $donde (${b.right} > ${marco.left + w.dp})", b.right <= marco.left + w.dp + 0.5.dp)
                }
            }
        }
    }
}
