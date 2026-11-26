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
import es.rafael.calcnumerica.nativa.ui.fisica.EjemploOrbital
import es.rafael.calcnumerica.nativa.ui.fisica.EstadoOrbital
import es.rafael.calcnumerica.nativa.ui.fisica.InterpreteOrbital
import es.rafael.calcnumerica.nativa.ui.fisica.OrbitalContenido
import es.rafael.calcnumerica.nativa.ui.fisica.SalidaOrbital
import es.rafael.calcnumerica.nativa.ui.theme.CalculadoraTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Diseño de «Mecánica orbital» (fase 23F) en 320×640, 360×780 y horizontal: cada ejemplo con su resultado (también el 3D y los eventos). */
@RunWith(AndroidJUnit4::class)
class OrbitalDisenoTest {
    @get:Rule
    val regla = createComposeRule()

    @Test
    fun cadaEjemploYSuResultadoCabenEnTresTamanos() {
        var ancho by mutableStateOf(320)
        var alto by mutableStateOf(640)
        var estado by mutableStateOf(EstadoOrbital())
        regla.setContent {
            val ventana = LocalWindowInfo.current.containerSize
            val actual = LocalDensity.current
            val densidad = minOf(ventana.width / ancho.toFloat(), ventana.height / alto.toFloat())
            CompositionLocalProvider(LocalDensity provides Density(densidad, actual.fontScale)) {
                CalculadoraTheme {
                    Box(Modifier.requiredSize(ancho.dp, alto.dp).consumeWindowInsets(WindowInsets.systemBars).testTag("marco")) {
                        OrbitalContenido(estado, {}, {}, {}, {}, null, {})
                    }
                }
            }
        }
        val salidas = EjemploOrbital.entries.map { ej ->
            val (plan, _) = InterpreteOrbital.planear(ej.entrada, Contexto())
            val r = plan!!.ejecutar(ContextoLimitado(Limites.Predeterminados))
            @Suppress("UNCHECKED_CAST")
            ej to SalidaOrbital.Terminada(r as Resultado<es.rafael.calcnumerica.core.common.ConSalidas>, 9, (r as? Resultado.Exito)?.let { plan.presentar(it.valor) }, ej.entrada)
        }
        for ((w, h) in listOf(320 to 640, 360 to 780, 640 to 360)) {
            for ((ej, s) in salidas) {
                ancho = w
                alto = h
                estado = EstadoOrbital(ej.entrada, s)
                regla.waitForIdle()
                val donde = "${w}x$h, $ej"
                val marco = regla.onNodeWithTag("marco").getUnclippedBoundsInRoot()
                val dentro = DpRect(marco.left, marco.top, marco.left + w.dp, marco.top + h.dp)
                val etiquetas = mutableListOf("ob_dim_3", "ob_cuerpos", "ob_g", "ob_suavizado", "ob_metodo_edo_yoshida4", "enlace_ficha", "ob_t1", "ob_calcular", "ob_energia", "ob_angular", "ob_grafica_conservacion", "ob_grafica", "tarjeta_resultado_ob")
                etiquetas += if (ej.entrada.metodo == MetodoId.EDO_RK45) listOf("ob_rtol", "ob_puntos") else listOf("ob_paso")
                if (ej == EjemploOrbital.INCLINADA) etiquetas += "ob_lienzo_3d"
                if (ej == EjemploOrbital.COLISION || ej == EjemploOrbital.ELIPTICA) etiquetas += "ob_eventos"
                if (ej == EjemploOrbital.KEPLER) etiquetas += "ob_elementos"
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
