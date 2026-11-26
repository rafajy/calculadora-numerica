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
import es.rafael.calcnumerica.nativa.ui.series.CampoSeries
import es.rafael.calcnumerica.nativa.ui.series.EntradaSeries
import es.rafael.calcnumerica.nativa.ui.series.EstadoSeries
import es.rafael.calcnumerica.nativa.ui.series.OperacionSeries
import es.rafael.calcnumerica.nativa.ui.series.SeriesContenido
import es.rafael.calcnumerica.nativa.ui.series.campos
import es.rafael.calcnumerica.nativa.ui.theme.CalculadoraTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Diseño del módulo Series y límites (fase 17D) en 320×640, 360×780 y horizontal. */
@RunWith(AndroidJUnit4::class)
class SeriesDisenoTest {
    @get:Rule
    val regla = createComposeRule()

    private val etiquetaDe = mapOf(
        CampoSeries.TERMINO to "sr_termino", CampoSeries.INDICE to "sr_indice", CampoSeries.DESDE to "sr_desde", CampoSeries.HASTA to "sr_hasta",
        CampoSeries.FUNCION to "sr_funcion", CampoSeries.PUNTO to "sr_punto", CampoSeries.TOLERANCIA to "sr_tolerancia",
    )

    @Test
    fun cadaOperacionCabeEnTresTamanos() {
        var ancho by mutableStateOf(320)
        var alto by mutableStateOf(640)
        var estado by mutableStateOf(EstadoSeries())
        regla.setContent {
            val ventana = LocalWindowInfo.current.containerSize
            val actual = LocalDensity.current
            val densidad = minOf(ventana.width / ancho.toFloat(), ventana.height / alto.toFloat())
            CompositionLocalProvider(LocalDensity provides Density(densidad, actual.fontScale)) {
                CalculadoraTheme {
                    Box(Modifier.requiredSize(ancho.dp, alto.dp).consumeWindowInsets(WindowInsets.systemBars).testTag("marco")) {
                        SeriesContenido(estado, {}, {}, {}, {}, null, {})
                    }
                }
            }
        }
        for ((w, h) in listOf(320 to 640, 360 to 780, 640 to 360)) {
            for (op in OperacionSeries.entries) {
                ancho = w
                alto = h
                estado = EstadoSeries(EntradaSeries(operacion = op))
                regla.waitForIdle()
                regla.abrirOpciones()
                val donde = "${w}x$h, $op"
                val marco = regla.onNodeWithTag("marco").getUnclippedBoundsInRoot()
                val dentro = DpRect(marco.left, marco.top, marco.left + w.dp, marco.top + h.dp)
                val etiquetas = op.campos().map { etiquetaDe.getValue(it) } + listOf("sr_op_${op.name.lowercase()}", "sr_ayuda", "sr_calcular", "sr_ejemplo") +
                    (if (op == OperacionSeries.SERIE) listOf("sr_metodo_automatico", "sr_metodo_richardson") else emptyList()) +
                    (if (op == OperacionSeries.LIMITE) listOf("sr_lado_ambos", "sr_lado_izquierda") else emptyList())
                for (tag in etiquetas) {
                    val nodo = regla.enFormulario(tag)
                    nodo.performScrollTo()
                    val b = nodo.getUnclippedBoundsInRoot()
                    assertTrue("$tag se sale del ancho en $donde: $b", b.left >= dentro.left - 0.5.dp && b.right <= dentro.right + 0.5.dp)
                    assertTrue("$tag queda fuera del marco en $donde: $b", masAltoQueElMarco(b, dentro) || b.top >= dentro.top - 0.5.dp && b.bottom <= dentro.bottom + 0.5.dp)
                }
            }
        }
    }
}
