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
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.deriv.CampoVectorial
import es.rafael.calcnumerica.core.nonlinear.CampoParametrico
import es.rafael.calcnumerica.core.nonlinear.CompararNoLineales
import es.rafael.calcnumerica.core.nonlinear.Continuacion
import es.rafael.calcnumerica.nativa.ui.nolineales.EntradaNoLineal
import es.rafael.calcnumerica.nativa.ui.nolineales.EstadoNoLineales
import es.rafael.calcnumerica.nativa.ui.nolineales.METODOS_NO_LINEALES_PUBLICOS
import es.rafael.calcnumerica.nativa.ui.nolineales.NoLinealesContenido
import es.rafael.calcnumerica.nativa.ui.nolineales.SalidaNoLineal
import es.rafael.calcnumerica.nativa.ui.theme.CalculadoraTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Diseño de «Sistemas no lineales»: cada operación cabe en 320×640, 360×780 y horizontal, con sus campos, la tabla de comparación y la rama. */
@RunWith(AndroidJUnit4::class)
class NoLinealesDisenoTest {
    @get:Rule
    val regla = createComposeRule()

    @Test
    fun cadaOperacionCabeEnTresTamanosConSusCamposSuTablaYSuRama() {
        var ancho by mutableStateOf(320)
        var alto by mutableStateOf(640)
        var estado by mutableStateOf(EstadoNoLineales())
        regla.setContent {
            val ventana = LocalWindowInfo.current.containerSize
            val actual = LocalDensity.current
            val densidad = minOf(ventana.width / ancho.toFloat(), ventana.height / alto.toFloat())
            CompositionLocalProvider(LocalDensity provides Density(densidad, actual.fontScale)) {
                CalculadoraTheme {
                    Box(Modifier.requiredSize(ancho.dp, alto.dp).consumeWindowInsets(WindowInsets.systemBars).testTag("marco")) {
                        NoLinealesContenido(estado, {}, {}, {}, {}, {}, null)
                    }
                }
            }
        }
        val f = CampoVectorial { v -> doubleArrayOf(v[0] * v[0] + v[1] * v[1] - 4.0, v[0] - v[1]) }
        val comparacion = CompararNoLineales.de(f, doubleArrayOf(1.0, 0.5)) as Resultado.Exito<ConSalidas>
        val rama = Continuacion.seguir(CampoParametrico { x, l -> doubleArrayOf(x[0] * x[0] - l) }, doubleArrayOf(1.0), 1.0, 4.0) as Resultado.Exito<ConSalidas>
        for ((w, h) in listOf(320 to 640, 360 to 780, 640 to 360)) {
            for (op in METODOS_NO_LINEALES_PUBLICOS) {
                ancho = w
                alto = h
                val salida = when (op) {
                    MetodoId.NOLINEAL_COMPARAR -> SalidaNoLineal.Terminada(op, comparacion, 3)
                    MetodoId.NOLINEAL_CONTINUACION -> SalidaNoLineal.Terminada(op, rama, 3)
                    else -> SalidaNoLineal.Nada
                }
                val entrada = if (op == MetodoId.NOLINEAL_CONTINUACION) EntradaNoLineal(operacion = op, ecuaciones = "x^2 - l", variables = "x", punto = "1") else EntradaNoLineal(operacion = op)
                estado = EstadoNoLineales(entrada, salida)
                regla.waitForIdle()
                regla.abrirOpciones() // fase 16D: las opciones van plegadas
                val donde = "${w}x$h, $op"
                val marco = regla.onNodeWithTag("marco").getUnclippedBoundsInRoot()
                val dentro = DpRect(marco.left, marco.top, marco.left + w.dp, marco.top + h.dp)
                val etiquetas = mutableListOf("nl_operacion", "seccion_ejemplos", "nl_ecuaciones", "nl_variables", "nl_punto", "nl_tolerancia", "nl_calcular")
                if (op == MetodoId.NOLINEAL_CONTINUACION) etiquetas += listOf("nl_parametro", "nl_lambda0", "nl_lambda1", "nl_pasos") else etiquetas += "nl_max_iter"
                if (op == MetodoId.NOLINEAL_COMPARAR) etiquetas += "nl_tabla"
                if (op == MetodoId.NOLINEAL_CONTINUACION) etiquetas += "nl_rama"
                for (tag in etiquetas) {
                    val nodo = regla.enFormulario(tag)
                    nodo.performScrollTo()
                    val r = nodo.getUnclippedBoundsInRoot()
                    assertTrue("$tag se sale del ancho en $donde: $r", r.left >= dentro.left - 0.5.dp && r.right <= dentro.right + 0.5.dp)
                    assertTrue("$tag no cabe en el marco en $donde: $r", masAltoQueElMarco(r, dentro) || r.top >= dentro.top - 0.5.dp && r.bottom - r.top > 5.dp)
                }
            }
        }
    }
}
