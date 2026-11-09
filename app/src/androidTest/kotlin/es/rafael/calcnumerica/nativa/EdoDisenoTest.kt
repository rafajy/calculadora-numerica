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
import es.rafael.calcnumerica.core.ode.OpcionesEdo
import es.rafael.calcnumerica.core.ode.SistemaEdo
import es.rafael.calcnumerica.core.ode.SolucionEdo
import es.rafael.calcnumerica.nativa.ui.edo.EdoContenido
import es.rafael.calcnumerica.nativa.ui.edo.EjemploEdo
import es.rafael.calcnumerica.nativa.ui.edo.EntradaEdo
import es.rafael.calcnumerica.nativa.ui.edo.EstadoEdo
import es.rafael.calcnumerica.nativa.ui.edo.METODOS_EDO
import es.rafael.calcnumerica.nativa.ui.edo.PlanEdo
import es.rafael.calcnumerica.nativa.ui.edo.SalidaEdo
import es.rafael.calcnumerica.nativa.ui.edo.esPasoFijo
import es.rafael.calcnumerica.nativa.ui.theme.CalculadoraTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Diseño de «EDO de valor inicial»: cada método cabe en 320×640, 360×780 y horizontal con sus campos, la leyenda, la gráfica y la tabla. */
@RunWith(AndroidJUnit4::class)
class EdoDisenoTest {
    @get:Rule
    val regla = createComposeRule()

    @Test
    fun cadaMetodoCabeEnTresTamanosConSusCamposLaGraficaYLaTabla() {
        var ancho by mutableStateOf(320)
        var alto by mutableStateOf(640)
        var estado by mutableStateOf(EstadoEdo())
        regla.setContent {
            val ventana = LocalWindowInfo.current.containerSize
            val actual = LocalDensity.current
            val densidad = minOf(ventana.width / ancho.toFloat(), ventana.height / alto.toFloat())
            CompositionLocalProvider(LocalDensity provides Density(densidad, actual.fontScale)) {
                CalculadoraTheme {
                    Box(Modifier.requiredSize(ancho.dp, alto.dp).consumeWindowInsets(WindowInsets.systemBars).testTag("marco")) {
                        EdoContenido(estado, {}, {}, {}, { _: EjemploEdo -> }, null, {})
                    }
                }
            }
        }
        val sistema = SistemaEdo(listOf("x", "x′", "y")) { t, y, dy -> dy[0] = y[1]; dy[1] = -y[0]; dy[2] = y[0] - y[2] + 0 * t }
        val ctx = ContextoLimitado(Limites.Predeterminados)
        val salidas = METODOS_EDO.associateWith { m ->
            val plan = PlanEdo(m, sistema, 0.0, 10.0, doubleArrayOf(1.0, 0.0, 0.0), if (m.esPasoFijo()) OpcionesEdo(paso = 0.01) else OpcionesEdo())
            @Suppress("UNCHECKED_CAST")
            val r = plan.ejecutar(ctx) as Resultado.Exito<SolucionEdo>
            SalidaEdo.Terminada(m, r as Resultado<ConSalidas>, 3, plan.presentar(r.valor))
        }
        for ((w, h) in listOf(320 to 640, 360 to 780, 640 to 360)) {
            for (m in METODOS_EDO) {
                ancho = w
                alto = h
                estado = EstadoEdo(EntradaEdo(metodo = m, ecuaciones = "x'' = -x\ny' = x - y"), checkNotNull(salidas[m]), estados = listOf("x", "x′", "y"))
                regla.waitForIdle()
                val donde = "${w}x$h, $m"
                val marco = regla.onNodeWithTag("marco").getUnclippedBoundsInRoot()
                val dentro = DpRect(marco.left, marco.top, marco.left + w.dp, marco.top + h.dp)
                val etiquetas = mutableListOf("ed_metodo", "ed_ayuda", "ed_ej_exponencial", "ed_ej_van_der_pol", "ed_ecuaciones", "ed_iniciales", "ed_t0", "ed_t1", "ed_calcular")
                etiquetas += if (m.esPasoFijo()) listOf("ed_paso") else listOf("ed_rtol", "ed_atol", "ed_puntos")
                etiquetas += listOf("tarjeta_resultado_ed", "ed_pasos", "ed_leyenda", "ed_grafica", "ed_tabla")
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
