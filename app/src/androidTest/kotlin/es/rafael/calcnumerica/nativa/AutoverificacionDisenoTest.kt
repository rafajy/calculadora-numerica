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
import es.rafael.calcnumerica.core.common.AreaReferencia
import es.rafael.calcnumerica.core.common.BateriaReferencias
import es.rafael.calcnumerica.core.common.Calculado
import es.rafael.calcnumerica.core.common.CasoReferencia
import es.rafael.calcnumerica.core.common.ToleranciaCaso
import es.rafael.calcnumerica.nativa.ui.diagnostico.AutoverificacionContenido
import es.rafael.calcnumerica.nativa.ui.diagnostico.EstadoAutoverificacion
import es.rafael.calcnumerica.nativa.ui.theme.CalculadoraTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Diseño de «Comprobar este móvil» (21E) en 320×640, 360×780 y horizontal: inicio, en curso, todo bien, discrepancias, cancelada y fallo. */
@RunWith(AndroidJUnit4::class)
class AutoverificacionDisenoTest {
    @get:Rule
    val regla = createComposeRule()

    @Test
    fun todosLosEstadosCabenEnTresTamanos() {
        var ancho by mutableStateOf(320)
        var alto by mutableStateOf(640)
        var estado by mutableStateOf(EstadoAutoverificacion())
        val movil = "Móvil: Xiaomi 2201117TY · Android 16 · API 36"
        regla.setContent {
            val ventana = LocalWindowInfo.current.containerSize
            val actual = LocalDensity.current
            val densidad = minOf(ventana.width / ancho.toFloat(), ventana.height / alto.toFloat())
            CompositionLocalProvider(LocalDensity provides Density(densidad, actual.fontScale)) {
                CalculadoraTheme {
                    Box(Modifier.requiredSize(ancho.dp, alto.dp).consumeWindowInsets(WindowInsets.systemBars).testTag("marco")) {
                        AutoverificacionContenido(estado, movil, {}, {}, {})
                    }
                }
            }
        }
        val buenos = BateriaReferencias.casos().take(12)
        val largo = "integral(exp(-x^2)*cos(3*x)*sin(x)^2/(1+x^4)+sqrt(abs(x)), x, -inf, inf)"
        val malos = listOf(
            CasoReferencia(AreaReferencia.FUNCIONES, "sin(1)", listOf(0.8414709848078965), ToleranciaCaso.Ulps(4)) { Calculado.Numeros(listOf(0.8414709848078976)) },
            CasoReferencia(AreaReferencia.IMPROPIAS, largo, listOf(1.0), ToleranciaCaso.Relativa(1e-9, 1.0)) { Calculado.Error("la integral no converge con 2000 subintervalos (error estimado 3.2e-4)") },
            CasoReferencia(AreaReferencia.FICHAS, "BISECCION", listOf(1.4142135623730951, 30.0), ToleranciaCaso.Relativa(1e-8, 1.0)) { Calculado.Numeros(listOf(1.4142135623730951, 31.0)) },
        )
        val bien = BateriaReferencias.ejecutar(buenos)
        val mal = BateriaReferencias.ejecutar(buenos + malos)
        val cancelada = BateriaReferencias.ejecutar(buenos + malos, cancelado = { true })
        val comunes = listOf("av_movil")
        val casos = listOf(
            EstadoAutoverificacion() to comunes + "av_comprobar",
            EstadoAutoverificacion(enCurso = true, fraccion = 0.4, etapa = largo) to comunes + listOf("av_progreso", "av_etapa", "av_cancelar"),
            EstadoAutoverificacion(informe = bien) to comunes + listOf("av_comprobar", "av_resumen", "av_todo_bien", "av_area_funciones", "av_pdf"),
            EstadoAutoverificacion(informe = mal) to comunes + listOf("av_resumen", "av_area_fichas", "av_discrepancia_0", "av_discrepancia_1", "av_discrepancia_2", "av_pdf"),
            EstadoAutoverificacion(informe = cancelada) to comunes + listOf("av_resumen", "av_pdf"),
            EstadoAutoverificacion(error = "falta el recurso referencias/funciones.csv") to comunes + listOf("av_fallo", "av_comprobar"),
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
