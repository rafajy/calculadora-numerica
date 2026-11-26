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
import es.rafael.calcnumerica.nativa.ui.caos.CaosContenido
import es.rafael.calcnumerica.nativa.ui.caos.EjemploCaos
import es.rafael.calcnumerica.nativa.ui.caos.EstadoCaos
import es.rafael.calcnumerica.nativa.ui.caos.InterpreteCaos
import es.rafael.calcnumerica.nativa.ui.caos.OperacionCaos
import es.rafael.calcnumerica.nativa.ui.caos.SalidaCaos
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Diseño de «Caos y fractales» (fase 25G) en 320×640, 360×780 y horizontal: cada ejemplo con sus campos, su dibujo y su resultado. */
@RunWith(AndroidJUnit4::class)
class CaosDisenoTest {
    @get:Rule
    val regla = createComposeRule()

    @Test
    fun cadaEjemploYSuResultadoCabenEnTresTamanos() {
        var ancho by mutableStateOf(320)
        var alto by mutableStateOf(640)
        var estado by mutableStateOf(EstadoCaos())
        regla.setContent {
            val ventana = LocalWindowInfo.current.containerSize
            val actual = LocalDensity.current
            val densidad = minOf(ventana.width / ancho.toFloat(), ventana.height / alto.toFloat())
            CompositionLocalProvider(LocalDensity provides Density(densidad, actual.fontScale)) {
                CalculadoraTheme {
                    Box(Modifier.requiredSize(ancho.dp, alto.dp).consumeWindowInsets(WindowInsets.systemBars).testTag("marco")) {
                        CaosContenido(estado, {}, {}, {}, {}, null, {})
                    }
                }
            }
        }
        val casos = EjemploCaos.entries.map { it.entrada.copy(tiempo = "20", resolucion = "40", iteraciones = "2000") }
        val salidas = casos.map { e ->
            val (plan, _) = InterpreteCaos.planear(e, Contexto())
            val r = plan!!.ejecutar(ContextoLimitado(Limites.Predeterminados))
            e to SalidaCaos.Terminada(plan.metodo, r, 7, (r as? Resultado.Exito)?.let { plan.dibujar(it.valor) }, plan.nombres, e)
        }
        for ((w, h) in listOf(320 to 640, 360 to 780, 640 to 360)) {
            for ((e, s) in salidas) {
                ancho = w
                alto = h
                estado = EstadoCaos(e, s)
                regla.waitForIdle()
                val op = e.operacion
                val donde = "${w}x$h, $op"
                val marco = regla.onNodeWithTag("marco").getUnclippedBoundsInRoot()
                val dentro = DpRect(marco.left, marco.top, marco.left + w.dp, marco.top + h.dp)
                val etiquetas = mutableListOf("ca2_operaciones", "enlace_ficha", "ca2_calcular", "ca2_resumen", "ca2_grafica", "tarjeta_resultado_ca2")
                when {
                    op.usaEdo -> {
                        etiquetas += listOf("ca2_estados", "ca2_ecuaciones", "ca2_inicial", "ca2_paso", "ca2_tiempo")
                        if (op == OperacionCaos.LYAPUNOV) etiquetas += "ca2_transitorio" else etiquetas += listOf("ca2_plano", "ca2_valor_plano")
                    }
                    op == OperacionCaos.HENON -> etiquetas += listOf("ca2_a", "ca2_b", "ca2_iteraciones")
                    else -> {
                        etiquetas += listOf("ca2_x0", "ca2_x1", "ca2_y0", "ca2_y1", "ca2_resolucion")
                        if (op != OperacionCaos.NEWTON) etiquetas += "ca2_max_iter"
                        if (op == OperacionCaos.JULIA) etiquetas += "ca2_c"
                        if (op == OperacionCaos.NEWTON) etiquetas += "ca2_polinomio"
                    }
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
