package es.rafael.calcnumerica.nativa

import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.nativa.ejecucion.EstadoTrabajo
import es.rafael.calcnumerica.nativa.ui.diagnostico.DiagnosticoContenido
import es.rafael.calcnumerica.nativa.ui.diagnostico.EstadoDiagnostico
import es.rafael.calcnumerica.nativa.ui.theme.CalculadoraTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Interfaz real: navegación, Atrás, cálculo con progreso y cancelación. */
@RunWith(AndroidJUnit4::class)
class DiagnosticoUiTest {
    @get:Rule
    val regla = createAndroidComposeRule<MainActivity>()

    private fun existe(etiqueta: String) = regla.onAllNodesWithTag(etiqueta).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun entornoMuestraQueNoHayPermisosYAtrasVuelve() {
        regla.onNodeWithTag("boton_entorno").performClick()
        regla.onNodeWithTag("pantalla_entorno").assertIsDisplayed()
        regla.onNodeWithTag("texto_sin_permisos").assertIsDisplayed()
        regla.runOnUiThread { regla.activity.onBackPressedDispatcher.onBackPressed() }
        regla.waitForIdle()
        regla.onNodeWithTag("boton_1e7").assertIsDisplayed()
    }

    @Test
    fun botonVolverTambienRegresa() {
        regla.onNodeWithTag("boton_entorno").performClick()
        regla.onNodeWithTag("boton_volver").performClick()
        regla.waitForIdle()
        regla.onNodeWithTag("boton_1e7").assertIsDisplayed()
    }

    @Test
    fun sumaDeDiezALaSieteMuestraElResultadoEnElFormatoComun() {
        regla.onNodeWithTag("boton_1e7").performClick()
        regla.waitUntil(timeoutMillis = 120_000) { existe("tarjeta_resultado") }
        // 1.6449339668482315 con coma decimal; se comprueban 14 cifras para no depender del último ulp.
        regla.onNodeWithTag("texto_valor").assertTextContains("1,64493396684823", substring = true)
    }

    @Test
    fun cancelarDetieneLaSumaDeDiezALaNueve() {
        regla.onNodeWithTag("boton_1e9").performClick()
        regla.waitUntil(timeoutMillis = 30_000) { existe("boton_cancelar") }
        regla.onNodeWithTag("boton_cancelar").performClick()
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
                    Box(Modifier.requiredSize(ancho.dp, alto.dp).testTag("marco")) {
                        DiagnosticoContenido(estado, {}, {}, {}, {}, {})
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
                    regla.onNodeWithTag("boton_1e7").assertIsDisplayed()
                    regla.onNodeWithTag("boton_entorno").assertIsDisplayed()
                } catch (ex: AssertionError) {
                    throw AssertionError("No se ve un control en $donde: ${ex.message}", ex)
                }
                for (etiqueta in listOf("boton_entorno", "boton_1e7", "boton_1e9", "boton_1e9_limite", "boton_cancelar", "tarjeta_progreso", "tarjeta_resultado")) {
                    if (regla.onAllNodesWithTag(etiqueta).fetchSemanticsNodes().isEmpty()) continue
                    val b = regla.onNodeWithTag(etiqueta).getUnclippedBoundsInRoot()
                    assertTrue("$etiqueta se sale por la izquierda en $donde", b.left >= marco.left - 0.5.dp)
                    assertTrue("$etiqueta se sale por la derecha en $donde (${b.right} > ${marco.left + w.dp})", b.right <= marco.left + w.dp + 0.5.dp)
                }
            }
        }
    }
}
