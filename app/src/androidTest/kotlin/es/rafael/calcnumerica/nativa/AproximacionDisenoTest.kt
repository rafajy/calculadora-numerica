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
import es.rafael.calcnumerica.nativa.ui.aproximacion.AproximacionContenido
import es.rafael.calcnumerica.nativa.ui.aproximacion.EntradaAprox
import es.rafael.calcnumerica.nativa.ui.aproximacion.EstadoAprox
import es.rafael.calcnumerica.nativa.ui.aproximacion.MetodoAprox
import es.rafael.calcnumerica.nativa.ui.theme.CalculadoraTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Diseño del módulo Aproximación (fase 17E) en 320×640, 360×780 y horizontal. */
@RunWith(AndroidJUnit4::class)
class AproximacionDisenoTest {
    @get:Rule
    val regla = createComposeRule()

    @Test
    fun cadaMetodoCabeEnTresTamanos() {
        var ancho by mutableStateOf(320)
        var alto by mutableStateOf(640)
        var estado by mutableStateOf(EstadoAprox())
        regla.setContent {
            val ventana = LocalWindowInfo.current.containerSize
            val actual = LocalDensity.current
            val densidad = minOf(ventana.width / ancho.toFloat(), ventana.height / alto.toFloat())
            CompositionLocalProvider(LocalDensity provides Density(densidad, actual.fontScale)) {
                CalculadoraTheme {
                    Box(Modifier.requiredSize(ancho.dp, alto.dp).consumeWindowInsets(WindowInsets.systemBars).testTag("marco")) {
                        AproximacionContenido(estado, {}, {}, {}, {}, {})
                    }
                }
            }
        }
        for ((w, h) in listOf(320 to 640, 360 to 780, 640 to 360)) {
            for (m in MetodoAprox.entries) {
                ancho = w
                alto = h
                estado = EstadoAprox(EntradaAprox(metodo = m, grado = if (m == MetodoAprox.CHEBYSHEV) "" else "8"))
                regla.waitForIdle()
                regla.abrirOpciones()
                val donde = "${w}x$h, $m"
                val marco = regla.onNodeWithTag("marco").getUnclippedBoundsInRoot()
                val dentro = DpRect(marco.left, marco.top, marco.left + w.dp, marco.top + h.dp)
                val etiquetas = listOf("ap_funcion", "ap_a", "ap_b", "ap_metodo_${m.name.lowercase()}", "ap_ayuda", "ap_calcular", "ap_ejemplo") +
                    when (m) {
                        MetodoAprox.TAYLOR -> listOf("ap_centro", "ap_grado")
                        MetodoAprox.CHEBYSHEV -> listOf("ap_grado", "ap_tolerancia")
                        MetodoAprox.PADE -> listOf("ap_centro", "ap_l", "ap_m")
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
