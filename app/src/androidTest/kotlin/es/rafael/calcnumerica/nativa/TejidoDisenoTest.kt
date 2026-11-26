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
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.nativa.ui.bio.TejidoContenido
import es.rafael.calcnumerica.nativa.ui.bio.EjemploTej
import es.rafael.calcnumerica.nativa.ui.bio.EstadoTejido
import es.rafael.calcnumerica.nativa.ui.bio.InterpreteTej
import es.rafael.calcnumerica.nativa.ui.bio.SalidaTej
import es.rafael.calcnumerica.nativa.ui.theme.CalculadoraTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Diseño de «Autómatas y tejidos» (fases 24G y 24H) en 320×640, 360×780 y horizontal: cada ejemplo con su resultado. */
@RunWith(AndroidJUnit4::class)
class TejidoDisenoTest {
    @get:Rule
    val regla = createComposeRule()

    @Test
    fun cadaEjemploYSuResultadoCabenEnTresTamanos() {
        var ancho by mutableStateOf(320)
        var alto by mutableStateOf(640)
        var estado by mutableStateOf(EstadoTejido())
        regla.setContent {
            val ventana = LocalWindowInfo.current.containerSize
            val actual = LocalDensity.current
            val densidad = minOf(ventana.width / ancho.toFloat(), ventana.height / alto.toFloat())
            CompositionLocalProvider(LocalDensity provides Density(densidad, actual.fontScale)) {
                CalculadoraTheme {
                    Box(Modifier.requiredSize(ancho.dp, alto.dp).consumeWindowInsets(WindowInsets.systemBars).testTag("marco")) {
                        TejidoContenido(estado, {}, {}, {}, {}, null, {})
                    }
                }
            }
        }
        val salidas = EjemploTej.entries.map { it.entrada }.map { e ->
            val (plan, _) = InterpreteTej.planear(e, Contexto())
            val r = plan!!.ejecutar(ContextoLimitado(Limites.Predeterminados))
            e to SalidaTej.Terminada(e.operacion, r, 7, (r as? Resultado.Exito)?.let { plan.presentar(it.valor) }, e)
        }
        for ((w, h) in listOf(320 to 640, 360 to 780, 640 to 360)) {
            for ((e, s) in salidas) {
                ancho = w
                alto = h
                estado = EstadoTejido(e, s)
                regla.waitForIdle()
                val donde = "${w}x$h, ${e.operacion}"
                val marco = regla.onNodeWithTag("marco").getUnclippedBoundsInRoot()
                val dentro = DpRect(marco.left, marco.top, marco.left + w.dp, marco.top + h.dp)
                val etiquetas = mutableListOf("te_op_rejilla_automata", "enlace_ficha", "te_filas", "te_columnas", "te_pasos", "te_semilla", "te_periodico", "te_calcular",
                    "te_instante", "te_grafica_rejilla", "te_reproducir", "te_paso", "te_velocidad", "te_deslizador", "te_exportar_png", "te_grafica_recuentos", "te_tabla_recuentos", "tarjeta_resultado_te")
                etiquetas += if (e.operacion == MetodoId.REJILLA_AUTOMATA) listOf("te_regla", "te_densidad", "te_patrones", "te_von_neumann")
                else listOf("te_division_a", "te_muerte_b", "te_migracion", "te_fraccion_b", "te_radio", "te_j_aa", "te_j_ab", "te_j_medio", "te_temperatura", "te_resumen", "te_grafica_crecimiento", "te_grafica_forma", "te_grafica_grupos")
                for (tag in etiquetas) {
                    val nodo = regla.enFormulario(tag)
                    nodo.performScrollTo()
                    val b = nodo.getUnclippedBoundsInRoot()
                    val tabla = "tabla" in tag
                    assertTrue("$tag se sale del ancho en $donde: $b", b.left >= dentro.left - 0.5.dp && (tabla || b.right <= dentro.right + 0.5.dp))
                    assertTrue("$tag queda fuera del marco en $donde: $b", masAltoQueElMarco(b, dentro) || b.top >= dentro.top - 0.5.dp && b.top < dentro.bottom)
                }
            }
        }
    }
}
