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
import es.rafael.calcnumerica.nativa.ui.laplace.CampoLaplace
import es.rafael.calcnumerica.nativa.ui.laplace.EntradaLaplace
import es.rafael.calcnumerica.nativa.ui.laplace.EstadoLaplace
import es.rafael.calcnumerica.nativa.ui.laplace.InterpreteLaplace
import es.rafael.calcnumerica.nativa.ui.laplace.LaplaceContenido
import es.rafael.calcnumerica.nativa.ui.laplace.ModoLaplace
import es.rafael.calcnumerica.nativa.ui.laplace.OperacionLaplace
import es.rafael.calcnumerica.nativa.ui.laplace.SalidaLaplace
import es.rafael.calcnumerica.nativa.ui.raices.Motivo
import es.rafael.calcnumerica.nativa.ui.theme.CalculadoraTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Diseño del módulo Transformada de Laplace (fase 19L) en 320×640, 360×780 y horizontal: los formularios, un error y los resultados. */
@RunWith(AndroidJUnit4::class)
class LaplaceDisenoTest {
    @get:Rule
    val regla = createComposeRule()

    private fun terminada(e: EntradaLaplace): SalidaLaplace.Terminada {
        val plan = InterpreteLaplace.planear(e, Contexto()).first!!
        val r = plan.ejecutar(ContextoLimitado(Limites.Predeterminados))
        return SalidaLaplace.Terminada(e.operacion, r, 12, InterpreteLaplace.graficos(e.operacion, r), InterpreteLaplace.tabla(r), e)
    }

    @Test
    fun losFormulariosYLosResultadosCabenEnTresTamanos() {
        var ancho by mutableStateOf(320)
        var alto by mutableStateOf(640)
        var estado by mutableStateOf(EstadoLaplace())
        regla.setContent {
            val ventana = LocalWindowInfo.current.containerSize
            val actual = LocalDensity.current
            val densidad = minOf(ventana.width / ancho.toFloat(), ventana.height / alto.toFloat())
            CompositionLocalProvider(LocalDensity provides Density(densidad, actual.fontScale)) {
                CalculadoraTheme {
                    Box(Modifier.requiredSize(ancho.dp, alto.dp).consumeWindowInsets(WindowInsets.systemBars).testTag("marco")) {
                        LaplaceContenido(estado, {}, {}, {}, {}, null, {})
                    }
                }
            }
        }
        val punto = EntradaLaplace(funcion = "1/(s^2+1)")
        val tabla = punto.copy(modo = ModoLaplace.TABLA, desde = "0.25", hasta = "3", puntos = "12", funcion = "exp(-s)/s")
        val directa = EntradaLaplace(operacion = OperacionLaplace.DIRECTA, funcion = "exp(-t)*cos(2t)", modo = ModoLaplace.TABLA, desde = "0.5", hasta = "5", puntos = "20")
        val formPunto = listOf("lp_op_talbot", "lp_op_stehfest", "lp_op_directa", "lp_ayuda", "lp_funcion", "lp_modo_punto", "lp_modo_tabla", "lp_punto", "lp_opciones", "lp_calcular", "lp_ejemplo")
        val formTabla = listOf("lp_funcion", "lp_desde", "lp_hasta", "lp_puntos", "lp_calcular")
        val casos = listOf(
            EstadoLaplace(punto) to formPunto,
            EstadoLaplace(tabla) to formTabla,
            EstadoLaplace(directa) to formTabla,
            EstadoLaplace(punto, SalidaLaplace.ErrorEntrada(CampoLaplace.PUNTO, Motivo.Texto("t debe ser mayor que 0"))) to listOf("lp_error_entrada"),
            EstadoLaplace(punto, terminada(punto)) to listOf("tarjeta_resultado_lp"),
            EstadoLaplace(tabla, terminada(tabla)) to listOf("tarjeta_resultado_lp", "aviso_lp_0", "lp_grafica"),
            EstadoLaplace(directa, terminada(directa)) to listOf("tarjeta_resultado_lp", "lp_grafica"),
            EstadoLaplace(punto.copy(punto = "0.5", funcion = "exp(-s)/s"), terminada(punto.copy(punto = "0.5", funcion = "exp(-s)/s"))) to listOf("texto_error_lp"),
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
                    // lo que es más alto que la zona desplazable (la tarjeta con dos avisos largos bajo la cabecera) se recorre desplazando: basta con que quepa a lo ancho
                    assertTrue("$tag queda fuera del marco en $donde: $b", masAltoQueElMarco(b, dentro) || b.bottom - b.top > h.dp * 0.8f || (b.top >= dentro.top - 0.5.dp && b.bottom <= dentro.bottom + 0.5.dp))
                }
            }
        }
    }
}
