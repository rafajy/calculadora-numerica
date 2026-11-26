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
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.nativa.ui.simplificacion.EntradaSimplificacion
import es.rafael.calcnumerica.nativa.ui.simplificacion.EstadoSimplificacion
import es.rafael.calcnumerica.nativa.ui.simplificacion.InterpreteSimplificacion
import es.rafael.calcnumerica.nativa.ui.simplificacion.SimplificacionContenido
import es.rafael.calcnumerica.nativa.ui.simplificacion.SimplificacionViewModel
import es.rafael.calcnumerica.nativa.ui.theme.CalculadoraTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Diseño de «Simplificación» (fase 22B) en 320×640, 360×780 y horizontal: el formulario y el resultado de cada ejemplo, con los pasos abiertos. */
@RunWith(AndroidJUnit4::class)
class SimplificacionDisenoTest {
    @get:Rule
    val regla = createComposeRule()

    @Test
    fun elFormularioYElResultadoDeCadaEjemploCabenEnTresTamanos() {
        var ancho by mutableStateOf(320)
        var alto by mutableStateOf(640)
        var estado by mutableStateOf(EstadoSimplificacion())
        regla.setContent {
            val ventana = LocalWindowInfo.current.containerSize
            val actual = LocalDensity.current
            val densidad = minOf(ventana.width / ancho.toFloat(), ventana.height / alto.toFloat())
            CompositionLocalProvider(LocalDensity provides Density(densidad, actual.fontScale)) {
                CalculadoraTheme {
                    Box(Modifier.requiredSize(ancho.dp, alto.dp).consumeWindowInsets(WindowInsets.systemBars).testTag("marco")) {
                        SimplificacionContenido(estado, {}, {}, {}, {}, null, { _, _ -> }, {})
                    }
                }
            }
        }
        val salidas = SimplificacionViewModel.EJEMPLOS.map { e: EntradaSimplificacion -> e to InterpreteSimplificacion.calcular(e, Contexto(), ContextoLimitado(Limites.Predeterminados)) }
        for ((w, h) in listOf(320 to 640, 360 to 780, 640 to 360)) {
            for ((e, s) in salidas) {
                ancho = w
                alto = h
                estado = EstadoSimplificacion(e, s)
                regla.waitForIdle()
                regla.onNodeWithTag("sp_ver_pasos").let { n -> runCatching { n.performScrollTo().performClick() } }
                regla.waitForIdle()
                val donde = "${w}x$h, ${e.expresion}"
                val marco = regla.onNodeWithTag("marco").getUnclippedBoundsInRoot()
                val dentro = DpRect(marco.left, marco.top, marco.left + w.dp, marco.top + h.dp)
                for (tag in listOf("sp_expresion", "sp_positivas", "sp_no_nulas", "sp_formato_factorizado", "enlace_ficha", "sp_calcular", "sp_ejemplo", "sp_despues", "sp_condiciones", "sp_comprobacion", "sp_guardar_funcion", "tarjeta_resultado_sp")) {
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
