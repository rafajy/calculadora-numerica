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
import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.nativa.ui.espectral.PotencialSchrodinger
import es.rafael.calcnumerica.nativa.ui.espectral.EstadoSchrodinger
import es.rafael.calcnumerica.nativa.ui.espectral.InterpreteSchrodinger
import es.rafael.calcnumerica.nativa.ui.espectral.SalidaSchrodinger
import es.rafael.calcnumerica.nativa.ui.espectral.SchrodingerContenido
import es.rafael.calcnumerica.nativa.ui.theme.CalculadoraTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Diseño de «Schrödinger 1D» (fase 23C) en 320×640, 360×780 y horizontal: el formulario y el resultado (tabla y gráfica) de cada potencial de la biblioteca. */
@RunWith(AndroidJUnit4::class)
class SchrodingerDisenoTest {
    @get:Rule
    val regla = createComposeRule()

    @Test
    fun elFormularioYElResultadoDeCadaEjemploCabenEnTresTamanos() {
        var ancho by mutableStateOf(320)
        var alto by mutableStateOf(640)
        var estado by mutableStateOf(EstadoSchrodinger())
        regla.setContent {
            val ventana = LocalWindowInfo.current.containerSize
            val actual = LocalDensity.current
            val densidad = minOf(ventana.width / ancho.toFloat(), ventana.height / alto.toFloat())
            CompositionLocalProvider(LocalDensity provides Density(densidad, actual.fontScale)) {
                CalculadoraTheme {
                    Box(Modifier.requiredSize(ancho.dp, alto.dp).consumeWindowInsets(WindowInsets.systemBars).testTag("marco")) {
                        SchrodingerContenido(estado, {}, {}, {}, {}, null, {})
                    }
                }
            }
        }
        val salidas = PotencialSchrodinger.entries.map { ej ->
            val (plan, _) = InterpreteSchrodinger.planear(ej.entrada, Contexto())
            val r = plan!!.ejecutar(ContextoLimitado(Limites.Predeterminados))
            @Suppress("UNCHECKED_CAST")
            ej to SalidaSchrodinger.Terminada(r as Resultado<ConSalidas>, 5, ej.entrada)
        }
        for ((w, h) in listOf(320 to 640, 360 to 780, 640 to 360)) {
            for ((ej, s) in salidas) {
                ancho = w
                alto = h
                estado = EstadoSchrodinger(ej.entrada, s)
                regla.waitForIdle()
                val donde = "${w}x$h, $ej"
                val marco = regla.onNodeWithTag("marco").getUnclippedBoundsInRoot()
                val dentro = DpRect(marco.left, marco.top, marco.left + w.dp, marco.top + h.dp)
                val etiquetas = listOf(
                    "sch_unidades_electron_nm_ev", "sch_v", "sch_masa", "sch_a", "sch_b", "sch_pared_a", "sch_pared_b", "sch_n", "sch_k", "enlace_ficha", "sch_calcular",
                    "esp_tabla", "sch_ortogonalidad", "sch_ver_densidad", "sch_grafica", "tarjeta_resultado_sch",
                )
                for (tag in etiquetas) {
                    val nodo = regla.enFormulario(tag)
                    nodo.performScrollTo()
                    val b = nodo.getUnclippedBoundsInRoot()
                    assertTrue("$tag se sale del ancho en $donde: $b", b.left >= dentro.left - 0.5.dp && b.right <= dentro.right + 0.5.dp)
                    assertTrue("$tag queda fuera del marco en $donde: $b", masAltoQueElMarco(b, dentro) || b.top >= dentro.top - 0.5.dp && b.top < dentro.bottom)
                }
            }
        }
    }
}
