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
import es.rafael.calcnumerica.nativa.ui.fem.EjemploEF
import es.rafael.calcnumerica.nativa.ui.fem.ElementosFinitosContenido
import es.rafael.calcnumerica.nativa.ui.fem.EstadoEF
import es.rafael.calcnumerica.nativa.ui.fem.InterpreteEF
import es.rafael.calcnumerica.nativa.ui.fem.SalidaEF
import es.rafael.calcnumerica.nativa.ui.theme.CalculadoraTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Diseño de «Elementos finitos» (fases 23G y 23H) en 320×640, 360×780 y horizontal: cada ejemplo (1D, 2D, modos, malla) con su resultado. */
@RunWith(AndroidJUnit4::class)
class ElementosFinitosDisenoTest {
    @get:Rule
    val regla = createComposeRule()

    @Test
    fun cadaEjemploYSuResultadoCabenEnTresTamanos() {
        var ancho by mutableStateOf(320)
        var alto by mutableStateOf(640)
        var estado by mutableStateOf(EstadoEF())
        regla.setContent {
            val ventana = LocalWindowInfo.current.containerSize
            val actual = LocalDensity.current
            val densidad = minOf(ventana.width / ancho.toFloat(), ventana.height / alto.toFloat())
            CompositionLocalProvider(LocalDensity provides Density(densidad, actual.fontScale)) {
                CalculadoraTheme {
                    Box(Modifier.requiredSize(ancho.dp, alto.dp).consumeWindowInsets(WindowInsets.systemBars).testTag("marco")) {
                        ElementosFinitosContenido(estado, {}, {}, {}, {}, null, {})
                    }
                }
            }
        }
        val salidas = EjemploEF.entries.map { ej ->
            val (plan, _) = InterpreteEF.planear(ej.entrada, Contexto())
            val r = plan!!.calcular(ContextoLimitado(Limites.Predeterminados))
            ej to SalidaEF.Terminada(plan.metodo, r, 9, (r as? Resultado.Exito)?.let { plan.presentar(it.valor) }, ej.entrada)
        }
        for ((w, h) in listOf(320 to 640, 360 to 780, 640 to 360)) {
            for ((ej, s) in salidas) {
                ancho = w
                alto = h
                estado = EstadoEF(ej.entrada, s)
                regla.waitForIdle()
                regla.abrirOpciones()
                val donde = "${w}x$h, $ej"
                val marco = regla.onNodeWithTag("marco").getUnclippedBoundsInRoot()
                val dentro = DpRect(marco.left, marco.top, marco.left + w.dp, marco.top + h.dp)
                val etiquetas = mutableListOf("ef_dim_1", "ef_dim_2", "enlace_ficha", "ef_calcular", "ef_grafica", "tarjeta_resultado_ef")
                val e = ej.entrada
                if (e.dimension == 2) etiquetas += listOf("ef_poligono", "ef_agujeros", "ef_area", "ef_angulo", "ef_op_malla_delaunay") else etiquetas += listOf("ef_a", "ef_b", "ef_elementos", "ef_izq_neumann", "ef_der_valor", "ef_error_l2")
                when (e.operacion) {
                    MetodoId.FEM_POISSON_2D -> etiquetas += listOf("ef_k", "ef_c", "ef_f", "ef_dirichlet", "ef_neumann", "ef_flujo", "ef_exacta", "ef_refinamientos", "ef_resumen", "ef_tabla_convergencia")
                    MetodoId.FEM_MODAL -> etiquetas += listOf("ef_k", "ef_modos", "ef_tabla_modos", "ef_selector_modo")
                    MetodoId.MALLA_DELAUNAY -> etiquetas += listOf("ef_datos_malla", "ef_histograma", "ef_grafica_calidad")
                    else -> etiquetas += listOf("ef_f", "ef_exacta")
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
