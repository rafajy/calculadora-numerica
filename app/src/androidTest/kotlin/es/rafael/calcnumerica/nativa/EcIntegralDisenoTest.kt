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
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.nativa.ui.theme.CalculadoraTheme
import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.nativa.ui.integralesecuaciones.EjemploEcIntegral
import es.rafael.calcnumerica.nativa.ui.integralesecuaciones.EstadoEcIntegral
import es.rafael.calcnumerica.nativa.ui.integralesecuaciones.InterpreteEcIntegral
import es.rafael.calcnumerica.nativa.ui.integralesecuaciones.EcIntegralContenido
import es.rafael.calcnumerica.nativa.ui.integralesecuaciones.SalidaEcIntegral
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Diseño de «Ecuaciones integrales» (fase 27D) en 320×640, 360×780 y horizontal: cada ejemplo con sus campos, su dibujo y su resultado. */
@RunWith(AndroidJUnit4::class)
class EcIntegralDisenoTest {
    @get:Rule
    val regla = createComposeRule()

    @Test
    fun cadaEjemploYSuResultadoCabenEnTresTamanos() {
        var ancho by mutableStateOf(320)
        var alto by mutableStateOf(640)
        var estado by mutableStateOf(EstadoEcIntegral())
        regla.setContent {
            val ventana = LocalWindowInfo.current.containerSize
            val actual = LocalDensity.current
            val densidad = minOf(ventana.width / ancho.toFloat(), ventana.height / alto.toFloat())
            CompositionLocalProvider(LocalDensity provides Density(densidad, actual.fontScale)) {
                CalculadoraTheme {
                    Box(Modifier.requiredSize(ancho.dp, alto.dp).consumeWindowInsets(WindowInsets.systemBars).testTag("marco")) {
                        EcIntegralContenido(estado, {}, {}, {}, null, {})
                    }
                }
            }
        }
        val casos = EjemploEcIntegral.entries.map { it.entrada }
        val salidas = casos.map { e ->
            val (plan, _) = InterpreteEcIntegral.planear(e, Contexto())
            val r = plan!!.ejecutar(ContextoLimitado(Limites.Predeterminados))
            e to SalidaEcIntegral.Terminada(r, 7, (r as? Resultado.Exito)?.let { plan.grafica(it.valor) }, e)
        }
        for ((w, h) in listOf(320 to 640, 360 to 780, 640 to 360)) {
            for ((e, s) in salidas) {
                ancho = w
                alto = h
                estado = EstadoEcIntegral(e, s)
                regla.waitForIdle()
                val donde = "${w}x$h, ${e.operacion} ${e.nucleo}"
                val marco = regla.onNodeWithTag("marco").getUnclippedBoundsInRoot()
                val dentro = DpRect(marco.left, marco.top, marco.left + w.dp, marco.top + h.dp)
                val etiquetas = mutableListOf("ei_operaciones", "ei_nucleo", "ei_a", "ei_b", "enlace_ficha", "ei_calcular", "tarjeta_resultado_ei")
                if (s.resultado is Resultado.Exito) etiquetas += if (e.operacion == es.rafael.calcnumerica.nativa.ui.integralesecuaciones.OperacionEcIntegral.VALORES) listOf("ei_valores") else listOf("ei_f", "ei_lambda", "ei_grafica")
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
