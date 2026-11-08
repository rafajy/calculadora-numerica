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
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.interp.ResultadoInterpolacion
import es.rafael.calcnumerica.nativa.ui.interpolacion.AccionesInterp
import es.rafael.calcnumerica.nativa.ui.interpolacion.EntradaInterp
import es.rafael.calcnumerica.nativa.ui.interpolacion.EstadoInterp
import es.rafael.calcnumerica.nativa.ui.interpolacion.FuenteDatos
import es.rafael.calcnumerica.nativa.ui.interpolacion.InterpolacionContenido
import es.rafael.calcnumerica.nativa.ui.interpolacion.METODOS_INTERPOLACION
import es.rafael.calcnumerica.nativa.ui.interpolacion.PlanInterp
import es.rafael.calcnumerica.nativa.ui.interpolacion.SalidaInterp
import es.rafael.calcnumerica.nativa.ui.theme.CalculadoraTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Diseño de «Interpolación»: cada método, con sus datos escritos o de una variable, cabe en 320×640, 360×780 y horizontal con su fórmula y su gráfica. */
@RunWith(AndroidJUnit4::class)
class InterpolacionDisenoTest {
    @get:Rule
    val regla = createComposeRule()

    @Test
    fun cadaMetodoCabeEnTresTamanosConSusCamposSuFormulaYSuGrafica() {
        var ancho by mutableStateOf(320)
        var alto by mutableStateOf(640)
        var estado by mutableStateOf(EstadoInterp())
        val acciones = AccionesInterp({}, { "p" }, { _, _ -> }, {})
        regla.setContent {
            val ventana = LocalWindowInfo.current.containerSize
            val actual = LocalDensity.current
            val densidad = minOf(ventana.width / ancho.toFloat(), ventana.height / alto.toFloat())
            CompositionLocalProvider(LocalDensity provides Density(densidad, actual.fontScale)) {
                CalculadoraTheme {
                    Box(Modifier.requiredSize(ancho.dp, alto.dp).consumeWindowInsets(WindowInsets.systemBars).testTag("marco")) {
                        InterpolacionContenido(estado, {}, {}, {}, {}, null, acciones, {})
                    }
                }
            }
        }
        val x = doubleArrayOf(0.0, 1.0, 2.0, 3.0, 4.0, 5.0)
        val y = DoubleArray(6) { Math.sin(x[it]) }
        val dy = DoubleArray(6) { Math.cos(x[it]) }
        val ctx = ContextoLimitado(Limites.Predeterminados)
        val salidas = METODOS_INTERPOLACION.associateWith { m ->
            val plan = PlanInterp(m, x, y, if (m == MetodoId.INTERP_HERMITE) dy else null, doubleArrayOf(2.5))
            @Suppress("UNCHECKED_CAST")
            val r = plan.ejecutar(ctx) as Resultado.Exito<ResultadoInterpolacion>
            SalidaInterp.Terminada(m, r, 3, plan.presentar(r.valor, ctx))
        }
        for ((w, h) in listOf(320 to 640, 360 to 780, 640 to 360)) {
            for (m in METODOS_INTERPOLACION) {
                for (fuente in FuenteDatos.entries) {
                    ancho = w
                    alto = h
                    estado = EstadoInterp(EntradaInterp(metodo = m, fuente = fuente, puntos = "0, 1\n1, 3\n2, 7"), checkNotNull(salidas[m]))
                    regla.waitForIdle()
                    val donde = "${w}x$h, $m, $fuente"
                    val marco = regla.onNodeWithTag("marco").getUnclippedBoundsInRoot()
                    val dentro = DpRect(marco.left, marco.top, marco.left + w.dp, marco.top + h.dp)
                    val etiquetas = mutableListOf("ip_metodo", "ip_ayuda", "ip_fuente_manual", "ip_fuente_variable", "ip_importar_csv", "ip_evaluar", "ip_calcular", "ip_ejemplo")
                    etiquetas += if (fuente == FuenteDatos.MANUAL) "ip_puntos" else "ip_variable"
                    etiquetas += listOf("tarjeta_resultado_ip", "ip_formula", "ip_copiar", "ip_guardar_funcion", "ip_grafica")
                    if (m == MetodoId.INTERP_SPLINE) etiquetas += "rz_tabla_traza"
                    for (tag in etiquetas) {
                        val nodo = regla.onNodeWithTag(tag)
                        nodo.performScrollTo()
                        val r = nodo.getUnclippedBoundsInRoot()
                        assertTrue("$tag se sale del ancho en $donde: $r", r.left >= dentro.left - 0.5.dp && r.right <= dentro.right + 0.5.dp)
                        assertTrue("$tag no cabe en el marco en $donde: $r", r.top >= dentro.top - 0.5.dp && r.bottom - r.top > 5.dp)
                    }
                }
            }
        }
    }
}
