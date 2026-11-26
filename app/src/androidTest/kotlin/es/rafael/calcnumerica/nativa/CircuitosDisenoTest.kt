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
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.nativa.ui.fisica.CircuitosContenido
import es.rafael.calcnumerica.nativa.ui.fisica.EjemploCirc
import es.rafael.calcnumerica.nativa.ui.fisica.EstadoCircuitos
import es.rafael.calcnumerica.nativa.ui.fisica.InterpreteCirc
import es.rafael.calcnumerica.nativa.ui.fisica.SalidaCirc
import es.rafael.calcnumerica.nativa.ui.theme.CalculadoraTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Diseño de «Circuitos» (fase 24A) en 320×640, 360×780 y horizontal: cada ejemplo (los cuatro análisis) con su resultado. */
@RunWith(AndroidJUnit4::class)
class CircuitosDisenoTest {
    @get:Rule
    val regla = createComposeRule()

    @Test
    fun cadaEjemploYSuResultadoCabenEnTresTamanos() {
        var ancho by mutableStateOf(320)
        var alto by mutableStateOf(640)
        var estado by mutableStateOf(EstadoCircuitos())
        regla.setContent {
            val ventana = LocalWindowInfo.current.containerSize
            val actual = LocalDensity.current
            val densidad = minOf(ventana.width / ancho.toFloat(), ventana.height / alto.toFloat())
            CompositionLocalProvider(LocalDensity provides Density(densidad, actual.fontScale)) {
                CalculadoraTheme {
                    Box(Modifier.requiredSize(ancho.dp, alto.dp).consumeWindowInsets(WindowInsets.systemBars).testTag("marco")) {
                        CircuitosContenido(estado, {}, {}, {}, {}, null, {})
                    }
                }
            }
        }
        val salidas = EjemploCirc.entries.map { it.entrada }.map { e ->
            val (plan, _) = InterpreteCirc.planear(e, Contexto())
            val r = plan!!.ejecutar(ContextoLimitado(Limites.Predeterminados))
            e to SalidaCirc.Terminada(e.operacion, r, 7, (r as? Resultado.Exito)?.let { plan.presentar(it.valor) }, e)
        }
        for ((w, h) in listOf(320 to 640, 360 to 780, 640 to 360)) {
            for ((e, s) in salidas) {
                ancho = w
                alto = h
                estado = EstadoCircuitos(e, s)
                regla.waitForIdle()
                val donde = "${w}x$h, ${e.operacion}"
                val marco = regla.onNodeWithTag("marco").getUnclippedBoundsInRoot()
                val dentro = DpRect(marco.left, marco.top, marco.left + w.dp, marco.top + h.dp)
                val etiquetas = mutableListOf("ci_netlist", "ci_op_circ_transitorio", "enlace_ficha", "ci_calcular", "tarjeta_resultado_ci")
                etiquetas += when (e.operacion) {
                    MetodoId.CIRC_ALTERNA -> listOf("ci_frecuencia", "ci_frecuencia_usada", "ci_impedancia", "ci_potencias", "ci_tabla_nodos", "ci_tabla_elementos")
                    MetodoId.CIRC_BODE -> listOf("ci_entrada", "ci_salida", "ci_f_min", "ci_f_max", "ci_puntos", "ci_pico", "ci_cortes", "ci_grafica_magnitud", "ci_grafica_fase")
                    MetodoId.CIRC_TRANSITORIO -> listOf("ci_t_final", "ci_paso", "ci_desde_continua", "ci_energia_texto", "ci_grafica_tensiones", "ci_grafica_corrientes", "ci_grafica_energia")
                    else -> listOf("ci_tabla_nodos", "ci_tabla_elementos")
                }
                for (tag in etiquetas) {
                    val nodo = regla.enFormulario(tag)
                    nodo.performScrollTo()
                    val b = nodo.getUnclippedBoundsInRoot()
                    val tabla = tag.startsWith("ci_tabla")
                    // las tablas se desplazan en horizontal: solo se exige que empiecen dentro
                    assertTrue("$tag se sale del ancho en $donde: $b", b.left >= dentro.left - 0.5.dp && (tabla || b.right <= dentro.right + 0.5.dp))
                    assertTrue("$tag queda fuera del marco en $donde: $b", masAltoQueElMarco(b, dentro) || b.top >= dentro.top - 0.5.dp && b.top < dentro.bottom)
                }
            }
        }
    }
}
