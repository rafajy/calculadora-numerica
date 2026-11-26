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
import es.rafael.calcnumerica.nativa.ui.iteraciones.CampoIteracion
import es.rafael.calcnumerica.nativa.ui.iteraciones.EntradaIteraciones
import es.rafael.calcnumerica.nativa.ui.iteraciones.EstadoIteraciones
import es.rafael.calcnumerica.nativa.ui.iteraciones.InterpreteIteraciones
import es.rafael.calcnumerica.nativa.ui.iteraciones.IteracionesContenido
import es.rafael.calcnumerica.nativa.ui.iteraciones.OperacionIteracion
import es.rafael.calcnumerica.nativa.ui.iteraciones.SalidaIteraciones
import es.rafael.calcnumerica.nativa.ui.raices.Motivo
import es.rafael.calcnumerica.nativa.ui.theme.CalculadoraTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Diseño del módulo Iteraciones (fase 19H) en 320×640, 360×780 y horizontal: los dos formularios, un error y los dos resultados. */
@RunWith(AndroidJUnit4::class)
class IteracionesDisenoTest {
    @get:Rule
    val regla = createComposeRule()

    private fun terminada(e: EntradaIteraciones): SalidaIteraciones.Terminada {
        val plan = InterpreteIteraciones.planear(e, Contexto()).first!!
        val r = plan.ejecutar(ContextoLimitado(Limites.Predeterminados))
        return SalidaIteraciones.Terminada(e.operacion, r, 12, InterpreteIteraciones.graficos(plan, r), e)
    }

    @Test
    fun losFormulariosYLosResultadosCabenEnTresTamanos() {
        var ancho by mutableStateOf(320)
        var alto by mutableStateOf(640)
        var estado by mutableStateOf(EstadoIteraciones())
        regla.setContent {
            val ventana = LocalWindowInfo.current.containerSize
            val actual = LocalDensity.current
            val densidad = minOf(ventana.width / ancho.toFloat(), ventana.height / alto.toFloat())
            CompositionLocalProvider(LocalDensity provides Density(densidad, actual.fontScale)) {
                CalculadoraTheme {
                    Box(Modifier.requiredSize(ancho.dp, alto.dp).consumeWindowInsets(WindowInsets.systemBars).testTag("marco")) {
                        IteracionesContenido(estado, {}, {}, {}, {}, null, {})
                    }
                }
            }
        }
        val orbita = EntradaIteraciones(funcion = "r*x*(1-x)")
        val bif = orbita.copy(operacion = OperacionIteracion.BIFURCACION, x0 = "0.2", valoresR = "200", transitorio = "500", puntos = "50")
        val formOrbita = listOf("it_op_orbita", "it_op_bifurcacion", "it_ayuda", "it_funcion", "it_parametro", "it_x0", "it_n", "it_desde", "it_hasta", "it_calcular", "it_ejemplo")
        val formBif = listOf("it_funcion", "it_x0", "it_r_desde", "it_r_hasta", "it_valores_r", "it_transitorio", "it_puntos", "it_calcular")
        val casos = listOf(
            EstadoIteraciones(orbita) to formOrbita,
            EstadoIteraciones(bif) to formBif,
            EstadoIteraciones(orbita, SalidaIteraciones.ErrorEntrada(CampoIteracion.HASTA, Motivo.Texto("falta (o deja vacíos los dos para una ventana automática)"))) to listOf("it_error_entrada"),
            EstadoIteraciones(orbita, terminada(orbita)) to listOf("tarjeta_resultado_it", "it_fijo_0", "it_fijo_1", "it_ciclo", "it_lyapunov", "it_grafica_telarana", "it_grafica_serie"),
            EstadoIteraciones(bif, terminada(bif)) to listOf("tarjeta_resultado_it", "it_cambio_0", "it_grafica_bifurcacion", "it_grafica_lyapunov"),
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
                    // lo que es más alto que la pantalla (la tarjeta del diagrama en horizontal) se recorre desplazando: basta con que quepa a lo ancho
                    assertTrue("$tag queda fuera del marco en $donde: $b", masAltoQueElMarco(b, dentro) || b.bottom - b.top > h.dp || (b.top >= dentro.top - 0.5.dp && b.bottom <= dentro.bottom + 0.5.dp))
                }
            }
        }
    }
}
