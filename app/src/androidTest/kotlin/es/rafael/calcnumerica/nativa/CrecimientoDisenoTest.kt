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
import es.rafael.calcnumerica.nativa.ui.bio.CrecimientoContenido
import es.rafael.calcnumerica.nativa.ui.bio.EjemploCrec
import es.rafael.calcnumerica.nativa.ui.bio.EstadoCrecimiento
import es.rafael.calcnumerica.nativa.ui.bio.InterpreteCrec
import es.rafael.calcnumerica.nativa.ui.bio.SalidaCrec
import es.rafael.calcnumerica.nativa.ui.theme.CalculadoraTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Diseño de «Crecimiento poblacional» (fase 24C) en 320×640, 360×780 y horizontal: cada ejemplo (simulación y ajuste) con su resultado. */
@RunWith(AndroidJUnit4::class)
class CrecimientoDisenoTest {
    @get:Rule
    val regla = createComposeRule()

    @Test
    fun cadaEjemploYSuResultadoCabenEnTresTamanos() {
        var ancho by mutableStateOf(320)
        var alto by mutableStateOf(640)
        var estado by mutableStateOf(EstadoCrecimiento())
        regla.setContent {
            val ventana = LocalWindowInfo.current.containerSize
            val actual = LocalDensity.current
            val densidad = minOf(ventana.width / ancho.toFloat(), ventana.height / alto.toFloat())
            CompositionLocalProvider(LocalDensity provides Density(densidad, actual.fontScale)) {
                CalculadoraTheme {
                    Box(Modifier.requiredSize(ancho.dp, alto.dp).consumeWindowInsets(WindowInsets.systemBars).testTag("marco")) {
                        CrecimientoContenido(estado, {}, {}, {}, {}, {}, null, null, {})
                    }
                }
            }
        }
        val salidas = EjemploCrec.entries.map { it.entrada }.map { e ->
            val (plan, _) = InterpreteCrec.planear(e, Contexto())
            val r = plan!!.ejecutar(ContextoLimitado(Limites.Predeterminados))
            e to SalidaCrec.Terminada(e.operacion, r, 7, (r as? Resultado.Exito)?.let { plan.presentar(it.valor) }, e)
        }
        for ((w, h) in listOf(320 to 640, 360 to 780, 640 to 360)) {
            for ((e, s) in salidas) {
                ancho = w
                alto = h
                estado = EstadoCrecimiento(e, s)
                regla.waitForIdle()
                val donde = "${w}x$h, ${e.operacion}"
                val marco = regla.onNodeWithTag("marco").getUnclippedBoundsInRoot()
                val dentro = DpRect(marco.left, marco.top, marco.left + w.dp, marco.top + h.dp)
                val etiquetas = mutableListOf("cr_op_bio_crecimiento_ajuste", "cr_op_bio_leslie", "enlace_ficha", "cr_calcular", "tarjeta_resultado_cr")
                if (e.operacion != MetodoId.BIO_LESLIE) etiquetas += listOf("cr_modelos", "cr_modelo_richards")
                etiquetas += if (e.operacion == MetodoId.BIO_LESLIE) listOf(
                    // fase 26B
                    "cr_leslie_ayuda", "cr_fecundidades", "cr_supervivencias", "cr_matriz_l", "cr_poblacion", "cr_generaciones", "cr_leslie_lambda", "cr_leslie_ritmo",
                    "cr_tabla_leslie", "cr_tabla_elasticidades", "cr_grafica_proporciones", "cr_grafica_distancia",
                ) else if (e.operacion == MetodoId.BIO_CRECIMIENTO_AJUSTE) listOf("cr_datos", "cr_importar_csv", "cr_variable", "cr_nivel", "cr_mejor", "cr_tabla_parametros", "cr_tabla_comparacion", "cr_grafica_ajuste", "cr_grafica_residuos")
                else listOf("cr_n0", "cr_r", "cr_k", "cr_nu", "cr_t_final", "cr_puntos", "cr_tabla_simulacion", "cr_grafica_curvas", "cr_grafica_tasa")
                for (tag in etiquetas) {
                    val nodo = regla.enFormulario(tag)
                    nodo.performScrollTo()
                    val b = nodo.getUnclippedBoundsInRoot()
                    val tabla = tag.startsWith("cr_tabla")
                    assertTrue("$tag se sale del ancho en $donde: $b", b.left >= dentro.left - 0.5.dp && (tabla || b.right <= dentro.right + 0.5.dp))
                    assertTrue("$tag queda fuera del marco en $donde: $b", masAltoQueElMarco(b, dentro) || b.top >= dentro.top - 0.5.dp && b.top < dentro.bottom)
                }
            }
        }
    }
}
