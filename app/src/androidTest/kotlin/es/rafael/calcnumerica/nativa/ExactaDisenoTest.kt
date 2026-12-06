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
import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.nativa.ui.componentes.AccionGuardar
import es.rafael.calcnumerica.nativa.ui.exacta.CampoExacta
import es.rafael.calcnumerica.nativa.ui.exacta.EntradaExacta
import es.rafael.calcnumerica.nativa.ui.exacta.EstadoExacta
import es.rafael.calcnumerica.nativa.ui.exacta.ExactaContenido
import es.rafael.calcnumerica.nativa.ui.exacta.InterpreteExacta
import es.rafael.calcnumerica.nativa.ui.exacta.OperacionExacta
import es.rafael.calcnumerica.nativa.ui.exacta.SalidaExacta
import es.rafael.calcnumerica.nativa.ui.raices.Motivo
import es.rafael.calcnumerica.nativa.ui.theme.CalculadoraTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Diseño de «Álgebra exacta» (fase 21H) en 320×640, 360×780 y horizontal: los formularios, un error y cada resultado con sus pasos. */
@RunWith(AndroidJUnit4::class)
class ExactaDisenoTest {
    @get:Rule
    val regla = createComposeRule()

    private fun ejemplo(op: OperacionExacta) = EntradaExacta(operacion = op).ejemplo()
    private fun salida(e: EntradaExacta) = InterpreteExacta.calcular(e, Contexto(), ContextoLimitado(Limites.Predeterminados))
    private fun estado(e: EntradaExacta) = salida(e).let { s -> EstadoExacta(e, s, paso = InterpreteExacta.reduccion(s)?.pasos?.size ?: 0) }

    @Test
    fun losFormulariosYLosResultadosCabenEnTresTamanos() {
        var ancho by mutableStateOf(320)
        var alto by mutableStateOf(640)
        var est by mutableStateOf(EstadoExacta())
        regla.setContent {
            val ventana = LocalWindowInfo.current.containerSize
            val actual = LocalDensity.current
            val densidad = minOf(ventana.width / ancho.toFloat(), ventana.height / alto.toFloat())
            CompositionLocalProvider(LocalDensity provides Density(densidad, actual.fontScale)) {
                CalculadoraTheme {
                    Box(Modifier.requiredSize(ancho.dp, alto.dp).consumeWindowInsets(WindowInsets.systemBars).testTag("marco")) {
                        ExactaContenido(est, listOf("M", "Hilbert"), {}, {}, {}, {}, {}, AccionGuardar({ "x" }, { _, _, _ -> }), {})
                    }
                }
            }
        }
        val comunes = OperacionExacta.entries.map { "ex_op_${it.name.lowercase()}" } + listOf("ex_ayuda", "ex_a", "ex_calcular", "ex_ejemplo", "ex_guardadas")
        val pasos = listOf("ex_primero", "ex_anterior", "ex_paso_actual", "ex_siguiente", "ex_ultimo", "ex_operacion", "ex_matriz_paso", "boton_pdf_ex")
        val casos = listOf(
            EstadoExacta(ejemplo(OperacionExacta.SISTEMA)) to comunes + listOf("ex_b", "ex_con_pasos"),
            EstadoExacta(EntradaExacta(a = ""), SalidaExacta.ErrorEntrada(CampoExacta.A, Motivo.Falta)) to listOf("ex_error_entrada"),
            estado(ejemplo(OperacionExacta.ESCALONADA)) to listOf("ex_resumen_0", "ex_escalonada", "boton_guardar_ex") + pasos,
            estado(ejemplo(OperacionExacta.ESPACIOS)) to listOf("ex_resumen_0", "ex_resumen_1", "ex_resumen_2") + pasos,
            estado(ejemplo(OperacionExacta.INVERSA)) to listOf("ex_resumen_0", "ex_inversa", "boton_guardar_ex") + pasos,
            estado(EntradaExacta(operacion = OperacionExacta.SISTEMA, a = "1, 1, 1\n2, 2, 2", b = "3; 6")) to listOf("ex_resumen_0", "ex_resumen_1", "ex_resumen_2") + pasos,
            estado(ejemplo(OperacionExacta.GRAM_SCHMIDT)) to listOf("ex_clasico", "ex_modificado", "boton_guardar_ex"),
            EstadoExacta(ejemplo(OperacionExacta.ESCALONADA), enCurso = true) to listOf("ex_progreso", "ex_cancelar"),
        )
        for ((w, h) in listOf(320 to 640, 360 to 780, 640 to 360)) {
            for ((k, caso) in casos.withIndex()) {
                ancho = w
                alto = h
                est = caso.first
                regla.waitForIdle()
                val donde = "${w}x$h, caso $k"
                val marco = regla.onNodeWithTag("marco").getUnclippedBoundsInRoot()
                val dentro = DpRect(marco.left, marco.top, marco.left + w.dp, marco.top + h.dp)
                for (tag in caso.second) {
                    val nodo = regla.enFormulario(tag, useUnmergedTree = true)
                    nodo.performScrollTo()
                    val b = nodo.getUnclippedBoundsInRoot()
                    assertTrue("$tag se sale del ancho en $donde: $b", b.left >= dentro.left - 0.5.dp && b.right <= dentro.right + 0.5.dp)
                    assertTrue("$tag queda fuera del marco en $donde: $b", masAltoQueElMarco(b, dentro) || b.bottom - b.top > h.dp * 0.8f || (b.top >= dentro.top - 0.5.dp && b.bottom <= dentro.bottom + 0.5.dp))
                }
            }
        }
    }
}
