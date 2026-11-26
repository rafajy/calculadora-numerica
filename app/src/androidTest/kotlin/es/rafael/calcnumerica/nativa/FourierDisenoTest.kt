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
import es.rafael.calcnumerica.core.signal.TipoFiltro
import es.rafael.calcnumerica.nativa.ui.fourier.EntradaFourier
import es.rafael.calcnumerica.nativa.ui.fourier.EstadoFourier
import es.rafael.calcnumerica.nativa.ui.fourier.FourierContenido
import es.rafael.calcnumerica.nativa.ui.fourier.FuenteSenal
import es.rafael.calcnumerica.nativa.ui.fourier.OperacionFourier
import es.rafael.calcnumerica.nativa.ui.theme.CalculadoraTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Diseño del módulo Fourier y señales (fase 17F) en 320×640, 360×780 y horizontal. */
@RunWith(AndroidJUnit4::class)
class FourierDisenoTest {
    @get:Rule
    val regla = createComposeRule()

    @Test
    fun cadaOperacionYFuenteCabeEnTresTamanos() {
        var ancho by mutableStateOf(320)
        var alto by mutableStateOf(640)
        var estado by mutableStateOf(EstadoFourier())
        regla.setContent {
            val ventana = LocalWindowInfo.current.containerSize
            val actual = LocalDensity.current
            val densidad = minOf(ventana.width / ancho.toFloat(), ventana.height / alto.toFloat())
            CompositionLocalProvider(LocalDensity provides Density(densidad, actual.fontScale)) {
                CalculadoraTheme {
                    Box(Modifier.requiredSize(ancho.dp, alto.dp).consumeWindowInsets(WindowInsets.systemBars).testTag("marco")) {
                        FourierContenido(estado, {}, {}, {}, {}, {}, onImportarCsv = {})
                    }
                }
            }
        }
        for ((w, h) in listOf(320 to 640, 360 to 780, 640 to 360)) {
            for (op in OperacionFourier.entries) for (fuente in FuenteSenal.entries) {
                ancho = w
                alto = h
                estado = EstadoFourier(EntradaFourier(operacion = op, fuente = fuente, tipoFiltro = TipoFiltro.PASO_BANDA))
                regla.waitForIdle()
                val donde = "${w}x$h, $op, $fuente"
                val marco = regla.onNodeWithTag("marco").getUnclippedBoundsInRoot()
                val dentro = DpRect(marco.left, marco.top, marco.left + w.dp, marco.top + h.dp)
                val etiquetas = listOf("fo_fuente_funcion", "fo_fuente_datos", "fo_op_espectro", "fo_op_filtro", "fo_op_dft", "fo_op_fir", "fo_op_iir", "fo_op_convolucion", "fo_op_espectrograma", "fo_op_ondiculas", "fo_ayuda", "fo_calcular", "fo_ejemplo") +
                    (if (fuente == FuenteSenal.FUNCION) listOf("fo_funcion", "fo_t0", "fo_fs", "fo_n") else listOf("fo_datos", "fo_fs_datos", "fo_importar_csv")) +
                    when (op) {
                        OperacionFourier.ESPECTRO -> listOf("fo_ventana_rectangular", "fo_ventana_hann", "fo_ventana_hamming", "fo_ventana_blackman")
                        OperacionFourier.FILTRO -> listOf("fo_filtro_paso_bajo", "fo_filtro_paso_alto", "fo_filtro_paso_banda", "fo_f1", "fo_f2")
                        OperacionFourier.DFT -> emptyList()
                        OperacionFourier.FIR -> listOf("fo_tipo_digital", "fo_ventana", "fo_orden", "fo_f1")
                        OperacionFourier.IIR -> listOf("fo_tipo_digital", "fo_familia", "fo_orden", "fo_f1")
                        OperacionFourier.CONVOLUCION -> listOf("fo_datos2", "fo_conv")
                        OperacionFourier.ESPECTROGRAMA -> listOf("fo_longitud", "fo_salto")
                        OperacionFourier.ONDICULAS -> listOf("fo_ondicula", "fo_niveles")
                    }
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
