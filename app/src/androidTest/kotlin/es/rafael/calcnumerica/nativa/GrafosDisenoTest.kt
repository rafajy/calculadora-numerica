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
import es.rafael.calcnumerica.nativa.ui.theme.CalculadoraTheme
import es.rafael.calcnumerica.nativa.ui.grafos.EjemploGrafo
import es.rafael.calcnumerica.nativa.ui.grafos.EstadoGrafo
import es.rafael.calcnumerica.nativa.ui.grafos.GrafosContenido
import es.rafael.calcnumerica.nativa.ui.grafos.InterpreteGrafo
import es.rafael.calcnumerica.nativa.ui.grafos.OperacionGrafo
import es.rafael.calcnumerica.nativa.ui.grafos.SalidaGrafo
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Diseño de «Grafos y Markov» (fase 25E) en 320×640, 360×780 y horizontal: cada ejemplo con sus campos, su dibujo y su resultado. */
@RunWith(AndroidJUnit4::class)
class GrafosDisenoTest {
    @get:Rule
    val regla = createComposeRule()

    @Test
    fun cadaEjemploYSuResultadoCabenEnTresTamanos() {
        var ancho by mutableStateOf(320)
        var alto by mutableStateOf(640)
        var estado by mutableStateOf(EstadoGrafo())
        regla.setContent {
            val ventana = LocalWindowInfo.current.containerSize
            val actual = LocalDensity.current
            val densidad = minOf(ventana.width / ancho.toFloat(), ventana.height / alto.toFloat())
            CompositionLocalProvider(LocalDensity provides Density(densidad, actual.fontScale)) {
                CalculadoraTheme {
                    Box(Modifier.requiredSize(ancho.dp, alto.dp).consumeWindowInsets(WindowInsets.systemBars).testTag("marco")) {
                        GrafosContenido(estado, {}, {}, {}, {}, null, {})
                    }
                }
            }
        }
        val casos = EjemploGrafo.entries.map { it.entrada } + OperacionGrafo.entries.map { EjemploGrafo.DIJKSTRA.entrada.copy(operacion = it) }
        val salidas = casos.map { e ->
            val (plan, _) = InterpreteGrafo.planear(e, Contexto())
            val r = plan!!.ejecutar()
            e to SalidaGrafo.Terminada(plan.metodo, r, 7, (r as? Resultado.Exito)?.let { plan.dibujar(it.valor) }, plan.nombres, e)
        }
        for ((w, h) in listOf(320 to 640, 360 to 780, 640 to 360)) {
            for ((e, s) in salidas) {
                ancho = w
                alto = h
                estado = EstadoGrafo(e, s)
                regla.waitForIdle()
                val op = e.operacion
                val donde = "${w}x$h, $op"
                val marco = regla.onNodeWithTag("marco").getUnclippedBoundsInRoot()
                val dentro = DpRect(marco.left, marco.top, marco.left + w.dp, marco.top + h.dp)
                val etiquetas = mutableListOf("gr_operaciones", "enlace_ficha", "gr_calcular", "tarjeta_resultado_gr")
                if (s.resultado is Resultado.Exito) etiquetas += "gr_grafica"
                if (op.esMarkov) {
                    etiquetas += "gr_matriz"
                    if (op == OperacionGrafo.MARKOV_PASOS) etiquetas += listOf("gr_inicial", "gr_pasos")
                } else {
                    etiquetas += listOf("gr_aristas", "gr_dirigido", "gr_no_dirigido")
                    if (op.usaOrigen) etiquetas += listOf("gr_origen", "gr_destino")
                }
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
