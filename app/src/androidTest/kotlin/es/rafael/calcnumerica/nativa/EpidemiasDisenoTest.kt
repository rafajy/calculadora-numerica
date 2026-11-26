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
import es.rafael.calcnumerica.nativa.ui.bio.EpidemiasContenido
import es.rafael.calcnumerica.nativa.ui.bio.EjemploEpi
import es.rafael.calcnumerica.nativa.ui.bio.EstadoEpidemias
import es.rafael.calcnumerica.nativa.ui.bio.InterpreteEpi
import es.rafael.calcnumerica.nativa.ui.bio.SalidaEpi
import es.rafael.calcnumerica.nativa.ui.theme.CalculadoraTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Diseño de «Epidemias» en 320×640, 360×780 y horizontal: cada ejemplo con su resultado. */
@RunWith(AndroidJUnit4::class)
class EpidemiasDisenoTest {
    @get:Rule
    val regla = createComposeRule()

    @Test
    fun cadaEjemploYSuResultadoCabenEnTresTamanos() {
        var ancho by mutableStateOf(320)
        var alto by mutableStateOf(640)
        var estado by mutableStateOf(EstadoEpidemias())
        regla.setContent {
            val ventana = LocalWindowInfo.current.containerSize
            val actual = LocalDensity.current
            val densidad = minOf(ventana.width / ancho.toFloat(), ventana.height / alto.toFloat())
            CompositionLocalProvider(LocalDensity provides Density(densidad, actual.fontScale)) {
                CalculadoraTheme {
                    Box(Modifier.requiredSize(ancho.dp, alto.dp).consumeWindowInsets(WindowInsets.systemBars).testTag("marco")) {
                        EpidemiasContenido(estado, {}, {}, {}, {}, {}, {}, null, {})
                    }
                }
            }
        }
        val salidas = EjemploEpi.entries.map { it.entrada }.map { e ->
            val (plan, _) = InterpreteEpi.planear(e, Contexto())
            val r = plan!!.ejecutar(ContextoLimitado(Limites.Predeterminados))
            e to SalidaEpi.Terminada(e.operacion, r, 7, (r as? Resultado.Exito)?.let { plan.presentar(it.valor) }, e)
        }
        for ((w, h) in listOf(320 to 640, 360 to 780, 640 to 360)) {
            for ((e, s) in salidas) {
                ancho = w
                alto = h
                estado = EstadoEpidemias(e, s)
                regla.waitForIdle()
                val donde = "${w}x$h, ${e.operacion}"
                val marco = regla.onNodeWithTag("marco").getUnclippedBoundsInRoot()
                val dentro = DpRect(marco.left, marco.top, marco.left + w.dp, marco.top + h.dp)
                val etiquetas = mutableListOf("ep_aviso", "ep_modelos", "ep_modelo_escrito", "ep_vital", "ep_parametros", "ep_n", "ep_t1", "ep_iniciales", "ep_intervenciones", "ep_op_reac_tau_leaping", "enlace_ficha", "ep_calcular", "tarjeta_resultado_ep")
                etiquetas += when (e.operacion) {
                    MetodoId.BIO_EPIDEMIA_BARRIDO -> listOf("ep_parametro_barrido", "ep_puntos", "ep_desde", "ep_hasta", "ep_medidas", "ep_grafica_barrido", "ep_tabla_barrido")
                    MetodoId.REAC_GILLESPIE, MetodoId.REAC_TAU_LEAPING -> listOf("ep_realizaciones", "ep_semilla", "ep_extinguidas", "ep_grafica_principal", "ep_grafica_susceptibles")
                    else -> listOfNotNull("ep_pico", "ep_tamano", "ep_grafica_principal", "ep_grafica_incidencia", "ep_r0", "ep_grafica_rt")
                }
                for (tag in etiquetas) {
                    val nodo = regla.enFormulario(tag)
                    nodo.performScrollTo()
                    val b = nodo.getUnclippedBoundsInRoot()
                    val tabla = "tabla" in tag
                    assertTrue("$tag se sale del ancho en $donde: $b", b.left >= dentro.left - 0.5.dp && (tabla || b.right <= dentro.right + 0.5.dp))
                    assertTrue("$tag queda fuera del marco en $donde: $b", masAltoQueElMarco(b, dentro) || b.top >= dentro.top - 0.5.dp && b.top < dentro.bottom)
                }
            }
        }
    }
}
