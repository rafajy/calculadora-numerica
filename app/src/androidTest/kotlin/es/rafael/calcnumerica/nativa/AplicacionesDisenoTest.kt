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
import es.rafael.calcnumerica.nativa.ui.aplicaciones.AplicacionesContenido
import es.rafael.calcnumerica.nativa.ui.aplicaciones.CampoAplicacion
import es.rafael.calcnumerica.nativa.ui.aplicaciones.EntradaAplicacion
import es.rafael.calcnumerica.nativa.ui.aplicaciones.EstadoAplicacion
import es.rafael.calcnumerica.nativa.ui.aplicaciones.InterpreteAplicaciones
import es.rafael.calcnumerica.nativa.ui.aplicaciones.OperacionIntegral
import es.rafael.calcnumerica.nativa.ui.aplicaciones.SalidaAplicacion
import es.rafael.calcnumerica.nativa.ui.aplicaciones.TipoCurva
import es.rafael.calcnumerica.nativa.ui.componentes.AccionGuardar
import es.rafael.calcnumerica.nativa.ui.raices.Motivo
import es.rafael.calcnumerica.nativa.ui.theme.CalculadoraTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Diseño de «Aplicaciones de la integral» (fase 21G) en 320×640, 360×780 y horizontal: los formularios, un error y cada resultado. */
@RunWith(AndroidJUnit4::class)
class AplicacionesDisenoTest {
    @get:Rule
    val regla = createComposeRule()

    private fun ejemplo(op: OperacionIntegral) = EntradaAplicacion(operacion = op).ejemplo()
    private fun salida(e: EntradaAplicacion) = InterpreteAplicaciones.calcular(e, Contexto(), ContextoLimitado(Limites.Predeterminados))

    @Test
    fun losFormulariosYLosResultadosCabenEnTresTamanos() {
        var ancho by mutableStateOf(320)
        var alto by mutableStateOf(640)
        var estado by mutableStateOf(EstadoAplicacion())
        regla.setContent {
            val ventana = LocalWindowInfo.current.containerSize
            val actual = LocalDensity.current
            val densidad = minOf(ventana.width / ancho.toFloat(), ventana.height / alto.toFloat())
            CompositionLocalProvider(LocalDensity provides Density(densidad, actual.fontScale)) {
                CalculadoraTheme {
                    Box(Modifier.requiredSize(ancho.dp, alto.dp).consumeWindowInsets(WindowInsets.systemBars).testTag("marco")) {
                        AplicacionesContenido(estado, {}, {}, {}, {}, {}, AccionGuardar({ "x" }, { _, _, _ -> }), {})
                    }
                }
            }
        }
        val comunes = OperacionIntegral.entries.map { "ai_op_${it.name.lowercase()}" } + listOf("ai_ayuda", "ai_calcular", "ai_ejemplo")
        fun formulario(e: EntradaAplicacion, extra: List<String>) = EstadoAplicacion(e) to comunes + e.campos().map { "ai_${it.name.lowercase()}" } + extra
        val polar = EntradaAplicacion(operacion = OperacionIntegral.AREA, curva = TipoCurva.POLAR, r = "1 + cos(t)", a = "0", b = "2*pi")
        val casos = listOf(
            formulario(ejemplo(OperacionIntegral.AREA), listOf("ai_curva_polar")),
            formulario(ejemplo(OperacionIntegral.VOLUMEN), listOf("ai_discos", "ai_capas")),
            formulario(ejemplo(OperacionIntegral.CURVATURA), listOf("ai_curva_parametrica")),
            formulario(ejemplo(OperacionIntegral.RIEMANN), listOf("ai_riemann_trapecios", "ai_n_texto", "ai_n")),
            EstadoAplicacion(EntradaAplicacion(f = ""), SalidaAplicacion.ErrorEntrada(CampoAplicacion.F, Motivo.Falta)) to listOf("ai_error_entrada"),
            EstadoAplicacion(ejemplo(OperacionIntegral.AREA), salida(ejemplo(OperacionIntegral.AREA))) to listOf("ai_planteamiento", "ai_valor", "ai_error", "ai_grafica", "boton_guardar_ai"),
            EstadoAplicacion(ejemplo(OperacionIntegral.VOLUMEN), salida(ejemplo(OperacionIntegral.VOLUMEN))) to listOf("ai_planteamiento", "ai_valor", "ai_solido", "boton_guardar_ai"),
            EstadoAplicacion(polar, salida(polar)) to listOf("ai_valor", "ai_grafica"),
            EstadoAplicacion(ejemplo(OperacionIntegral.CURVATURA), salida(ejemplo(OperacionIntegral.CURVATURA))) to listOf("ai_kappa", "ai_radio", "ai_centro", "ai_grafica"),
            EstadoAplicacion(ejemplo(OperacionIntegral.CENTROIDE), salida(ejemplo(OperacionIntegral.CENTROIDE))) to listOf("ai_area", "ai_centroide", "ai_grafica"),
            EstadoAplicacion(ejemplo(OperacionIntegral.RIEMANN), salida(ejemplo(OperacionIntegral.RIEMANN))) to listOf("ai_suma", "ai_exacta", "ai_diferencia", "ai_grafica"),
            EstadoAplicacion(ejemplo(OperacionIntegral.AREA), enCurso = true) to listOf("ai_progreso", "ai_cancelar"),
        )
        for ((w, h) in listOf(320 to 640, 360 to 780, 640 to 360)) {
            for ((k, caso) in casos.withIndex()) {
                ancho = w
                alto = h
                estado = caso.first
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
