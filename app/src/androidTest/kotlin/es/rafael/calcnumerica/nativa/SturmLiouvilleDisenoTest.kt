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
import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.nativa.ui.contorno.TipoCondicion
import es.rafael.calcnumerica.nativa.ui.espectral.EjemploSturmLiouville
import es.rafael.calcnumerica.nativa.ui.espectral.EstadoSturmLiouville
import es.rafael.calcnumerica.nativa.ui.espectral.InterpreteSturmLiouville
import es.rafael.calcnumerica.nativa.ui.espectral.PresentacionSturmLiouville
import es.rafael.calcnumerica.nativa.ui.espectral.SalidaSturmLiouville
import es.rafael.calcnumerica.nativa.ui.espectral.SturmLiouvilleContenido
import es.rafael.calcnumerica.nativa.ui.theme.CalculadoraTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Diseño de «Sturm–Liouville» (fase 23B) en 320×640, 360×780 y horizontal: el formulario y el resultado (tabla y gráfica) de cada ejemplo. */
@RunWith(AndroidJUnit4::class)
class SturmLiouvilleDisenoTest {
    @get:Rule
    val regla = createComposeRule()

    @Test
    fun elFormularioYElResultadoDeCadaEjemploCabenEnTresTamanos() {
        var ancho by mutableStateOf(320)
        var alto by mutableStateOf(640)
        var estado by mutableStateOf(EstadoSturmLiouville())
        regla.setContent {
            val ventana = LocalWindowInfo.current.containerSize
            val actual = LocalDensity.current
            val densidad = minOf(ventana.width / ancho.toFloat(), ventana.height / alto.toFloat())
            CompositionLocalProvider(LocalDensity provides Density(densidad, actual.fontScale)) {
                CalculadoraTheme {
                    Box(Modifier.requiredSize(ancho.dp, alto.dp).consumeWindowInsets(WindowInsets.systemBars).testTag("marco")) {
                        SturmLiouvilleContenido(estado, {}, {}, {}, {}, null, {})
                    }
                }
            }
        }
        val salidas = EjemploSturmLiouville.entries.map { ej ->
            val (plan, _) = InterpreteSturmLiouville.planear(ej.entrada, Contexto())
            val r = plan!!.ejecutar(ContextoLimitado(Limites.Predeterminados))
            @Suppress("UNCHECKED_CAST")
            ej to SalidaSturmLiouville.Terminada(r as Resultado<ConSalidas>, 5, (r as? Resultado.Exito)?.let { plan.presentar(it.valor) } ?: PresentacionSturmLiouville(null), ej.entrada)
        }
        for ((w, h) in listOf(320 to 640, 360 to 780, 640 to 360)) {
            for ((ej, s) in salidas) {
                ancho = w
                alto = h
                estado = EstadoSturmLiouville(ej.entrada, s)
                regla.waitForIdle()
                val donde = "${w}x$h, $ej"
                val marco = regla.onNodeWithTag("marco").getUnclippedBoundsInRoot()
                val dentro = DpRect(marco.left, marco.top, marco.left + w.dp, marco.top + h.dp)
                val etiquetas = mutableListOf("sl_p", "sl_q", "sl_w", "sl_a", "sl_b", "sl_izq_dirichlet", "sl_der_robin", "sl_n", "sl_k", "enlace_ficha", "sl_calcular", "esp_tabla", "sl_ortogonalidad", "sl_grafica", "tarjeta_resultado_sl")
                if (ej.entrada.derecha.tipo == TipoCondicion.ROBIN) etiquetas += listOf("sl_der_cy", "sl_der_cd")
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
