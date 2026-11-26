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
import es.rafael.calcnumerica.core.pde.EsquemaCalor
import es.rafael.calcnumerica.nativa.ui.edp.EdpContenido
import es.rafael.calcnumerica.nativa.ui.edp.EntradaEdp
import es.rafael.calcnumerica.nativa.ui.edp.TipoFrontera
import es.rafael.calcnumerica.nativa.ui.edp.EstadoEdp
import es.rafael.calcnumerica.nativa.ui.edp.TipoEdp
import es.rafael.calcnumerica.nativa.ui.theme.CalculadoraTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Diseño del módulo EDP (fase 17G) en 320×640, 360×780 y horizontal. */
@RunWith(AndroidJUnit4::class)
class EdpDisenoTest {
    @get:Rule
    val regla = createComposeRule()

    @Test
    fun cadaProblemaCabeEnTresTamanos() {
        var ancho by mutableStateOf(320)
        var alto by mutableStateOf(640)
        var estado by mutableStateOf(EstadoEdp())
        regla.setContent {
            val ventana = LocalWindowInfo.current.containerSize
            val actual = LocalDensity.current
            val densidad = minOf(ventana.width / ancho.toFloat(), ventana.height / alto.toFloat())
            CompositionLocalProvider(LocalDensity provides Density(densidad, actual.fontScale)) {
                CalculadoraTheme {
                    Box(Modifier.requiredSize(ancho.dp, alto.dp).consumeWindowInsets(WindowInsets.systemBars).testTag("marco")) {
                        EdpContenido(estado, {}, {}, {}, {}, {})
                    }
                }
            }
        }
        for ((w, h) in listOf(320 to 640, 360 to 780, 640 to 360)) {
            // fase 18C: también con Robin en todos los lados (c_u y c_d a la vista)
            for (tipo in TipoEdp.entries) for (robin in listOf(false, true)) {
                ancho = w
                alto = h
                val lado = if (robin) TipoFrontera.ROBIN else TipoFrontera.DIRICHLET
                estado = EstadoEdp(EntradaEdp(tipo = tipo, esquema = EsquemaCalor.EXPLICITO, tipoIzq = lado, tipoDer = lado, tipoAbajo = lado, tipoArriba = lado))
                regla.waitForIdle()
                val donde = "${w}x$h, $tipo${if (robin) ", Robin" else ""}"
                val marco = regla.onNodeWithTag("marco").getUnclippedBoundsInRoot()
                val dentro = DpRect(marco.left, marco.top, marco.left + w.dp, marco.top + h.dp)
                val etiquetas = listOf(
                    "pd_tipo_calor", "pd_tipo_onda", "pd_tipo_poisson", "pd_ecuacion", "pd_a", "pd_b", "pd_izq_tipo_dirichlet", "pd_izq_tipo_neumann", "pd_izq",
                    "pd_der", "pd_ayuda", "pd_nx", "pd_calcular", "pd_ejemplo",
                ) + when (tipo) {
                    TipoEdp.CALOR -> listOf("pd_coeficiente", "pd_t", "pd_inicial", "pd_fuente", "pd_esquema_explicito", "pd_esquema_implicito", "pd_esquema_crank_nicolson", "pd_nt", "pd_estabilidad")
                    TipoEdp.ONDA -> listOf("pd_coeficiente", "pd_t", "pd_inicial", "pd_velocidad", "pd_nt", "pd_estabilidad")
                    TipoEdp.POISSON -> listOf("pd_f_poisson", "pd_c", "pd_d", "pd_abajo", "pd_arriba", "pd_abajo_tipo_neumann", "pd_ny")
                } + (if (robin) listOf("pd_izq_tipo_robin", "pd_izq_cu", "pd_izq_cd", "pd_der_cu", "pd_der_cd") else emptyList()) +
                    (if (robin && tipo == TipoEdp.POISSON) listOf("pd_abajo_cu", "pd_abajo_cd", "pd_arriba_cu", "pd_arriba_cd", "pd_arriba_tipo_robin") else emptyList())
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
