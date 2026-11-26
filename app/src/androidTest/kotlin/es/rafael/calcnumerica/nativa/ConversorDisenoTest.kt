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
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.units.Conversor
import es.rafael.calcnumerica.core.units.Magnitud
import es.rafael.calcnumerica.nativa.ui.conversor.ConversorContenido
import es.rafael.calcnumerica.nativa.ui.conversor.EntradaConversor
import es.rafael.calcnumerica.nativa.ui.conversor.EstadoConversor
import es.rafael.calcnumerica.nativa.ui.conversor.FilaConversion
import es.rafael.calcnumerica.nativa.ui.conversor.SalidaConversor
import es.rafael.calcnumerica.nativa.ui.theme.CalculadoraTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Diseño del conversor: la magnitud, el valor, las dos unidades, el botón, el resultado y la tabla caben en tres tamaños con las unidades de nombre más largo. */
@RunWith(AndroidJUnit4::class)
class ConversorDisenoTest {
    @get:Rule
    val regla = createComposeRule()

    @Test
    fun cabeEnTresTamanosConLasUnidadesMasLargas() {
        var ancho by mutableStateOf(320)
        var alto by mutableStateOf(640)
        var estado by mutableStateOf(EstadoConversor())
        regla.setContent {
            val ventana = LocalWindowInfo.current.containerSize
            val actual = LocalDensity.current
            val densidad = minOf(ventana.width / ancho.toFloat(), ventana.height / alto.toFloat())
            CompositionLocalProvider(LocalDensity provides Density(densidad, actual.fontScale)) {
                CalculadoraTheme {
                    Box(Modifier.requiredSize(ancho.dp, alto.dp).consumeWindowInsets(WindowInsets.systemBars).testTag("marco")) {
                        ConversorContenido(estado, {}, {}, {}, {}, null, {})
                    }
                }
            }
        }
        // las de símbolo más largo: «fl oz (EE. UU.)» y «gal/min (EE. UU.)»
        val casos = listOf(
            Triple(Magnitud.VOLUMEN, "flozUS", "galUK"),
            Triple(Magnitud.CAUDAL, "galUS/min", "ft3/s"),
            Triple(Magnitud.DIFERENCIA_TEMPERATURA, "dF", "dC"),
        )
        for ((w, h) in listOf(320 to 640, 360 to 780, 640 to 360)) {
            for ((m, de, a) in casos) {
                ancho = w
                alto = h
                val u1 = m.unidad(de)!!
                val u2 = m.unidad(a)!!
                @Suppress("UNCHECKED_CAST")
                val r = Conversor.convertir(123456.789, u1, u2) as Resultado<ConSalidas>
                val todas = m.unidades.map { FilaConversion(it, 1.2345678901234567e-7) }
                estado = EstadoConversor(EntradaConversor(m, "123456.789", de, a), SalidaConversor.Terminada(123456.789, u1, u2, r, todas, 1))
                regla.waitForIdle()
                val donde = "${w}x$h, $m"
                val marco = regla.onNodeWithTag("marco").getUnclippedBoundsInRoot()
                val dentro = DpRect(marco.left, marco.top, marco.left + w.dp, marco.top + h.dp)
                val etiquetas = listOf("cv_magnitud", "cv_valor", "cv_de", "cv_intercambiar", "cv_a", "cv_convertir", "cv_resultado", "tarjeta_resultado_cv") +
                    m.unidades.map { "cv_todas_${it.id}" }
                for (tag in etiquetas) {
                    val nodo = regla.enFormulario(tag)
                    nodo.performScrollTo()
                    val rr = nodo.getUnclippedBoundsInRoot()
                    assertTrue("$tag se sale del ancho en $donde: $rr", rr.left >= dentro.left - 0.5.dp && rr.right <= dentro.right + 0.5.dp)
                    assertTrue("$tag no cabe en el marco en $donde: $rr", masAltoQueElMarco(rr, dentro) || rr.top >= dentro.top - 0.5.dp && rr.bottom - rr.top > 5.dp)
                }
            }
        }
    }
}
