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
import es.rafael.calcnumerica.nativa.ui.vectorial.EjemploVectorial
import es.rafael.calcnumerica.nativa.ui.vectorial.EstadoVectorial
import es.rafael.calcnumerica.nativa.ui.vectorial.InterpreteVectorial
import es.rafael.calcnumerica.nativa.ui.vectorial.OperacionVectorial
import es.rafael.calcnumerica.nativa.ui.vectorial.SalidaVectorial
import es.rafael.calcnumerica.nativa.ui.vectorial.VectorialContenido
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Diseño de «Cálculo vectorial» (fase 25B) en 320×640, 360×780 y horizontal: cada ejemplo con sus campos, su dibujo y su resultado. */
@RunWith(AndroidJUnit4::class)
class VectorialDisenoTest {
    @get:Rule
    val regla = createComposeRule()

    @Test
    fun cadaEjemploYSuResultadoCabenEnTresTamanos() {
        var ancho by mutableStateOf(320)
        var alto by mutableStateOf(640)
        var estado by mutableStateOf(EstadoVectorial())
        regla.setContent {
            val ventana = LocalWindowInfo.current.containerSize
            val actual = LocalDensity.current
            val densidad = minOf(ventana.width / ancho.toFloat(), ventana.height / alto.toFloat())
            CompositionLocalProvider(LocalDensity provides Density(densidad, actual.fontScale)) {
                CalculadoraTheme {
                    Box(Modifier.requiredSize(ancho.dp, alto.dp).consumeWindowInsets(WindowInsets.systemBars).testTag("marco")) {
                        VectorialContenido(estado, {}, {}, {}, {}, {}, null, {})
                    }
                }
            }
        }
        val salidas = EjemploVectorial.entries.map { ej ->
            val e = ej.entrada
            val (plan, _) = InterpreteVectorial.planear(e, Contexto())
            val r = plan!!.ejecutar(ContextoLimitado(Limites.Predeterminados))
            e to SalidaVectorial.Terminada(plan.metodo, r, 7, (r as? Resultado.Exito)?.let { plan.dibujar() }, e)
        }
        for ((w, h) in listOf(320 to 640, 360 to 780, 640 to 360)) {
            for ((e, s) in salidas) {
                ancho = w
                alto = h
                estado = EstadoVectorial(e, s)
                regla.waitForIdle()
                val op = e.operacion
                val donde = "${w}x$h, $op"
                val marco = regla.onNodeWithTag("marco").getUnclippedBoundsInRoot()
                val dentro = DpRect(marco.left, marco.top, marco.left + w.dp, marco.top + h.dp)
                val etiquetas = mutableListOf("cv_operaciones", "enlace_ficha", "cv_calcular", "cv_grafica", "tarjeta_resultado_cv")
                if (op.usaFuncion) etiquetas += "cv_funcion"
                if (op.usaCampo) etiquetas += "cv_campo"
                if (op.usaPunto) etiquetas += "cv_punto"
                if (op.usaCurva) etiquetas += listOf("cv_curva", "cv_t_a", "cv_t_b")
                if (op.usaSuperficie) etiquetas += listOf("cv_superficie", "cv_u_a", "cv_u_b", "cv_v_a", "cv_v_b")
                if (op.usaRegion) etiquetas += (1..op.dimensionRegion).flatMap { listOf("cv_lim${it}_a", "cv_lim${it}_b") }
                if (op.usaCaja) etiquetas += listOf("cv_caja_min", "cv_caja_max", "cv_conservativo")
                if (op == OperacionVectorial.GAUSS || op == OperacionVectorial.STOKES || op == OperacionVectorial.GREEN) etiquetas += "cv_teorema"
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
