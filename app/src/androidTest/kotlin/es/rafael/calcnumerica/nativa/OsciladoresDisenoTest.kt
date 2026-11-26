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
import es.rafael.calcnumerica.nativa.ui.fisica.EjemploOsc
import es.rafael.calcnumerica.nativa.ui.fisica.EstadoOsciladores
import es.rafael.calcnumerica.nativa.ui.fisica.InterpreteOsc
import es.rafael.calcnumerica.nativa.ui.fisica.OsciladoresContenido
import es.rafael.calcnumerica.nativa.ui.fisica.SalidaOsc
import es.rafael.calcnumerica.nativa.ui.fisica.TipoSistemaOsc
import es.rafael.calcnumerica.nativa.ui.theme.CalculadoraTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Diseño de «Osciladores acoplados» (fase 23E) en 320×640, 360×780 y horizontal: cada ejemplo con su resultado, y la entrada por matrices. */
@RunWith(AndroidJUnit4::class)
class OsciladoresDisenoTest {
    @get:Rule
    val regla = createComposeRule()

    @Test
    fun cadaEjemploYSuResultadoCabenEnTresTamanos() {
        var ancho by mutableStateOf(320)
        var alto by mutableStateOf(640)
        var estado by mutableStateOf(EstadoOsciladores())
        regla.setContent {
            val ventana = LocalWindowInfo.current.containerSize
            val actual = LocalDensity.current
            val densidad = minOf(ventana.width / ancho.toFloat(), ventana.height / alto.toFloat())
            CompositionLocalProvider(LocalDensity provides Density(densidad, actual.fontScale)) {
                CalculadoraTheme {
                    Box(Modifier.requiredSize(ancho.dp, alto.dp).consumeWindowInsets(WindowInsets.systemBars).testTag("marco")) {
                        OsciladoresContenido(estado, {}, {}, {}, {}, null, {})
                    }
                }
            }
        }
        val casos = EjemploOsc.entries.map { it.entrada } + EjemploOsc.DOS_MASAS.entrada.copy(tipo = TipoSistemaOsc.MATRICES)
        val salidas = casos.map { e ->
            val (plan, _) = InterpreteOsc.planear(e, Contexto())
            val r = plan!!.ejecutar(ContextoLimitado(Limites.Predeterminados))
            e to SalidaOsc.Terminada(e.operacion, r, 7, (r as? Resultado.Exito)?.let { plan.presentar(it.valor) }, e)
        }
        for ((w, h) in listOf(320 to 640, 360 to 780, 640 to 360)) {
            for ((e, s) in salidas) {
                ancho = w
                alto = h
                estado = EstadoOsciladores(e, s)
                regla.waitForIdle()
                val donde = "${w}x$h, ${e.operacion}, ${e.tipo}"
                val marco = regla.onNodeWithTag("marco").getUnclippedBoundsInRoot()
                val dentro = DpRect(marco.left, marco.top, marco.left + w.dp, marco.top + h.dp)
                val etiquetas = mutableListOf("os_tipo_matrices", "os_op_fis_respuesta_frecuencia", "enlace_ficha", "os_calcular", "os_grafica", "tarjeta_resultado_os")
                etiquetas += if (e.tipo == TipoSistemaOsc.CADENA) listOf("os_masas", "os_resortes", "os_amortiguadores", "os_izquierda_fija", "os_derecha_fija") else listOf("os_m", "os_k", "os_c")
                etiquetas += when (e.operacion) {
                    MetodoId.FIS_RESPUESTA_OSCILADORES -> listOf("os_q0", "os_v0", "os_fuerzas", "os_t1", "os_paso", "os_integrador", "os_grafica_energia")
                    MetodoId.FIS_RESPUESTA_FRECUENCIA -> listOf("os_f0", "os_w_desde", "os_w_hasta", "os_puntos", "os_picos")
                    else -> listOf("os_tabla_modos", "os_ortogonalidad")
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
