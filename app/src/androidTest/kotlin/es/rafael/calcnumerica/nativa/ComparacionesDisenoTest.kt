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
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.nativa.ui.comparaciones.AreaCmp
import es.rafael.calcnumerica.nativa.ui.comparaciones.ComparacionesContenido
import es.rafael.calcnumerica.nativa.ui.comparaciones.EntradaCmp
import es.rafael.calcnumerica.nativa.ui.comparaciones.EstadoCmp
import es.rafael.calcnumerica.nativa.ui.comparaciones.Herramienta
import es.rafael.calcnumerica.nativa.ui.comparaciones.ResultadosDePrueba
import es.rafael.calcnumerica.nativa.ui.comparaciones.SalidaCmp
import es.rafael.calcnumerica.nativa.ui.theme.CalculadoraTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Diseño de «Comparaciones y laboratorio»: las tres herramientas, con su formulario y su resultado, caben en tres tamaños. */
@RunWith(AndroidJUnit4::class)
class ComparacionesDisenoTest {
    @get:Rule
    val regla = createComposeRule()

    @Test
    fun lasTresHerramientasCabenEnTresTamanos() {
        var ancho by mutableStateOf(320)
        var alto by mutableStateOf(640)
        var estado by mutableStateOf(EstadoCmp())
        regla.setContent {
            val ventana = LocalWindowInfo.current.containerSize
            val actual = LocalDensity.current
            val densidad = minOf(ventana.width / ancho.toFloat(), ventana.height / alto.toFloat())
            CompositionLocalProvider(LocalDensity provides Density(densidad, actual.fontScale)) {
                CalculadoraTheme {
                    Box(Modifier.requiredSize(ancho.dp, alto.dp).consumeWindowInsets(WindowInsets.systemBars).testTag("marco")) {
                        ComparacionesContenido(estado, {}, { _, _ -> }, {}, {}, {}, null, {})
                    }
                }
            }
        }
        val casos = listOf(
            Triple(Herramienta.COMPARAR, AreaCmp.INTEGRALES, listOf("cp_funcion", "cp_a", "cp_b", "cmp_tabla", "boton_csv_comparacion")),
            Triple(Herramienta.SENSIBILIDAD, AreaCmp.EDO, listOf("cp_ecuacion", "cp_y0", "cp_t0", "cp_t1", "cp_parametro", "cp_desde", "cp_hasta", "cp_puntos", "cp_grafica", "rz_tabla_traza", "boton_csv_traza")),
            Triple(Herramienta.CONVERGENCIA, AreaCmp.DERIVADAS, listOf("cp_funcion", "cp_punto", "cp_precision", "cp_inicial", "cp_niveles", "cp_exacto", "cp_grafica", "rz_tabla_traza", "boton_csv_traza")),
        )
        for ((w, h) in listOf(320 to 640, 360 to 780, 640 to 360)) {
            for ((herramienta, area, propias) in casos) {
                ancho = w
                alto = h
                val entrada = ResultadosDePrueba.ejemplo(EntradaCmp(herramienta = herramienta, area = area))
                estado = EstadoCmp(entrada, SalidaCmp.Terminada(herramienta, area, ResultadosDePrueba.calcular(entrada, Contexto(), ContextoLimitado(Limites.Predeterminados)), 5))
                regla.waitForIdle()
                val donde = "${w}x$h, $herramienta $area"
                val marco = regla.onNodeWithTag("marco").getUnclippedBoundsInRoot()
                val dentro = DpRect(marco.left, marco.top, marco.left + w.dp, marco.top + h.dp)
                val etiquetas = listOf("cp_h_comparar", "cp_h_sensibilidad", "cp_h_convergencia", "cp_area_raices", "cp_area_edo", "cp_ejemplo") + propias + listOf("cp_calcular", "tarjeta_resultado_cp")
                for (tag in etiquetas) {
                    val nodo = regla.enFormulario(tag)
                    nodo.performScrollTo()
                    val r = nodo.getUnclippedBoundsInRoot()
                    assertTrue("$tag se sale del ancho en $donde: $r", r.left >= dentro.left - 0.5.dp && r.right <= dentro.right + 0.5.dp)
                    assertTrue("$tag no cabe en el marco en $donde: $r", masAltoQueElMarco(r, dentro) || r.top >= dentro.top - 0.5.dp && r.bottom - r.top > 5.dp)
                }
            }
        }
    }
}
