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
import es.rafael.calcnumerica.nativa.ui.bio.EcologiaContenido
import es.rafael.calcnumerica.nativa.ui.bio.EjemploEco
import es.rafael.calcnumerica.nativa.ui.bio.EstadoEcologia
import es.rafael.calcnumerica.nativa.ui.bio.InterpreteEco
import es.rafael.calcnumerica.nativa.ui.bio.SalidaEco
import es.rafael.calcnumerica.nativa.ui.theme.CalculadoraTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Diseño de «Ecología» en 320×640, 360×780 y horizontal: cada ejemplo con su resultado. */
@RunWith(AndroidJUnit4::class)
class EcologiaDisenoTest {
    @get:Rule
    val regla = createComposeRule()

    @Test
    fun cadaEjemploYSuResultadoCabenEnTresTamanos() {
        var ancho by mutableStateOf(320)
        var alto by mutableStateOf(640)
        var estado by mutableStateOf(EstadoEcologia())
        regla.setContent {
            val ventana = LocalWindowInfo.current.containerSize
            val actual = LocalDensity.current
            val densidad = minOf(ventana.width / ancho.toFloat(), ventana.height / alto.toFloat())
            CompositionLocalProvider(LocalDensity provides Density(densidad, actual.fontScale)) {
                CalculadoraTheme {
                    Box(Modifier.requiredSize(ancho.dp, alto.dp).consumeWindowInsets(WindowInsets.systemBars).testTag("marco")) {
                        EcologiaContenido(estado, {}, {}, {}, {}, {}, null, {})
                    }
                }
            }
        }
        val salidas = EjemploEco.entries.map { it.entrada }.map { e ->
            val (plan, _) = InterpreteEco.planear(e, Contexto())
            val r = plan!!.ejecutar(ContextoLimitado(Limites.Predeterminados))
            e to SalidaEco.Terminada(e.operacion, r, 7, (r as? Resultado.Exito)?.let { plan.presentar(it.valor) }, e)
        }
        for ((w, h) in listOf(320 to 640, 360 to 780, 640 to 360)) {
            for ((e, s) in salidas) {
                ancho = w
                alto = h
                estado = EstadoEcologia(e, s)
                regla.waitForIdle()
                val donde = "${w}x$h, ${e.operacion}"
                val marco = regla.onNodeWithTag("marco").getUnclippedBoundsInRoot()
                val dentro = DpRect(marco.left, marco.top, marco.left + w.dp, marco.top + h.dp)
                val etiquetas = mutableListOf("ec_modelos", "ec_modelo_escrito", "ec_x0", "ec_t1", "ec_op_bio_ecologia_barrido", "enlace_ficha", "ec_calcular", "tarjeta_resultado_ec")
                etiquetas += if (e.operacion == MetodoId.BIO_ECOLOGIA_BARRIDO) listOf("ec_parametro_barrido", "ec_puntos", "ec_desde", "ec_hasta", "ec_medidas", "ec_grafica_barrido", "ec_tabla_barrido") else listOf("ec_parametros", "ec_formula", "ec_periodo", "ec_final", "ec_grafica_series", "ec_grafica_fases")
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
