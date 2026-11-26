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
import es.rafael.calcnumerica.core.physics.TipoFronteraTermica
import es.rafael.calcnumerica.nativa.ui.fisica.CalorFisicoContenido
import es.rafael.calcnumerica.nativa.ui.fisica.EjemploCalor
import es.rafael.calcnumerica.nativa.ui.fisica.EstadoCalor
import es.rafael.calcnumerica.nativa.ui.fisica.InterpreteCalor
import es.rafael.calcnumerica.nativa.ui.fisica.SalidaCalor
import es.rafael.calcnumerica.nativa.ui.theme.CalculadoraTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Diseño de «Calor físico» (fase 24B) en 320×640, 360×780 y horizontal: cada ejemplo con su resultado, el reproductor y los extremos de cada tipo. */
@RunWith(AndroidJUnit4::class)
class CalorFisicoDisenoTest {
    @get:Rule
    val regla = createComposeRule()

    @Test
    fun cadaEjemploYSuResultadoCabenEnTresTamanos() {
        var ancho by mutableStateOf(320)
        var alto by mutableStateOf(640)
        var estado by mutableStateOf(EstadoCalor())
        regla.setContent {
            val ventana = LocalWindowInfo.current.containerSize
            val actual = LocalDensity.current
            val densidad = minOf(ventana.width / ancho.toFloat(), ventana.height / alto.toFloat())
            CompositionLocalProvider(LocalDensity provides Density(densidad, actual.fontScale)) {
                CalculadoraTheme {
                    Box(Modifier.requiredSize(ancho.dp, alto.dp).consumeWindowInsets(WindowInsets.systemBars).testTag("marco")) {
                        CalorFisicoContenido(estado, {}, {}, {}, {}, {}, null, {})
                    }
                }
            }
        }
        val casos = EjemploCalor.entries.map { it.entrada } + EjemploCalor.BARRA.entrada.copy(izqTipo = TipoFronteraTermica.CONVECCION_RADIACION, derTipo = TipoFronteraTermica.FLUJO)
        val salidas = casos.map { e ->
            val (plan, _) = InterpreteCalor.planear(e, Contexto())
            val r = plan!!.ejecutar(ContextoLimitado(Limites.Predeterminados))
            e to SalidaCalor.Terminada(r, 7, (r as? Resultado.Exito)?.let { plan.presentar(it.valor) }, e)
        }
        for ((w, h) in listOf(320 to 640, 360 to 780, 640 to 360)) {
            for ((e, s) in salidas) {
                ancho = w
                alto = h
                estado = EstadoCalor(e, s)
                regla.waitForIdle()
                val donde = "${w}x$h, ${e.izqTipo}/${e.derTipo}"
                val marco = regla.onNodeWithTag("marco").getUnclippedBoundsInRoot()
                val dentro = DpRect(marco.left, marco.top, marco.left + w.dp, marco.top + h.dp)
                val etiquetas = mutableListOf(
                    "ca_materiales", "ca_l", "ca_k", "ca_rho", "ca_c", "ca_kelvin", "ca_inicial", "ca_fuente", "ca_tipos_izq", "ca_tipos_der", "enlace_ficha", "ca_implicito",
                    "ca_t_final", "ca_nx", "ca_nt", "ca_calcular", "ca_resumen", "ca_balance", "ca_media_final", "ca_instante", "ca_grafica_perfil",
                    "ca_reproducir", "ca_paso", "ca_velocidad", "ca_deslizador", "ca_grafica_energia", "ca_grafica_flujos", "ca_grafica_flujo_final", "tarjeta_resultado_ca",
                )
                for ((lado, tipo) in listOf("izq" to e.izqTipo, "der" to e.derTipo)) etiquetas += when (tipo) {
                    TipoFronteraTermica.TEMPERATURA, TipoFronteraTermica.FLUJO -> listOf("ca_${lado}_valor")
                    TipoFronteraTermica.AISLADO -> emptyList()
                    TipoFronteraTermica.CONVECCION -> listOf("ca_${lado}_h", "ca_${lado}_t_inf")
                    TipoFronteraTermica.RADIACION -> listOf("ca_${lado}_t_inf", "ca_${lado}_eps")
                    TipoFronteraTermica.CONVECCION_RADIACION -> listOf("ca_${lado}_h", "ca_${lado}_t_inf", "ca_${lado}_eps")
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
