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
import es.rafael.calcnumerica.core.teaching.Dificultad
import es.rafael.calcnumerica.core.teaching.GeneradorPracticas
import es.rafael.calcnumerica.core.teaching.Tema
import es.rafael.calcnumerica.nativa.ui.practicas.AccionesPracticas
import es.rafael.calcnumerica.nativa.ui.practicas.EstadoPracticas
import es.rafael.calcnumerica.nativa.ui.practicas.PracticasContenido
import es.rafael.calcnumerica.nativa.ui.practicas.RespuestaUi
import es.rafael.calcnumerica.nativa.ui.theme.CalculadoraTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Diseño de «Prácticas»: la configuración y una práctica difícil con respuestas, pistas y soluciones caben en tres tamaños. */
@RunWith(AndroidJUnit4::class)
class PracticasDisenoTest {
    @get:Rule
    val regla = createComposeRule()

    @Test
    fun laConfiguracionYLaPracticaCabenEnTresTamanos() {
        var ancho by mutableStateOf(320)
        var alto by mutableStateOf(640)
        val p = GeneradorPracticas.generar(7, Dificultad.DIFICIL, Tema.entries, 8)
        val respuestas = mapOf((0 to 0) to RespuestaUi("1,5", true, null, 2, true), (0 to 1) to RespuestaUi("x", false, "la respuesta no se entiende", 0, false))
        val estado = EstadoPracticas(practica = p, respuestas = respuestas, pistas = mapOf(0 to 3))
        regla.setContent {
            val ventana = LocalWindowInfo.current.containerSize
            val actual = LocalDensity.current
            val densidad = minOf(ventana.width / ancho.toFloat(), ventana.height / alto.toFloat())
            CompositionLocalProvider(LocalDensity provides Density(densidad, actual.fontScale)) {
                CalculadoraTheme {
                    Box(Modifier.requiredSize(ancho.dp, alto.dp).consumeWindowInsets(WindowInsets.systemBars).testTag("marco")) {
                        PracticasContenido(estado, AccionesPracticas(), {})
                    }
                }
            }
        }
        val etiquetas = listOf(
            "pr_semilla", "pr_nueva_semilla", "pr_dif_dificil", "pr_tema_matrices", "pr_ejercicios", "pr_generar", "pr_resumen", "pr_pdf", "pr_pdf_soluciones",
            "pr_reiniciar", "pr_ejercicio_0", "pr_enunciado_0", "pr_resp_0_0", "pr_comprobar_0_0", "pr_fb_0_0", "pr_solucion_0_0", "pr_fb_0_1",
            "pr_ver_solucion_0_1", "pr_pistas_0", "pr_ejercicio_7", "pr_resp_7_0", "pr_pista_7",
        )
        for ((w, h) in listOf(320 to 640, 360 to 780, 640 to 360)) {
            ancho = w
            alto = h
            regla.waitForIdle()
            val marco = regla.onNodeWithTag("marco").getUnclippedBoundsInRoot()
            val dentro = DpRect(marco.left, marco.top, marco.left + w.dp, marco.top + h.dp)
            for (tag in etiquetas) {
                val nodo = regla.onNodeWithTag(tag)
                nodo.performScrollTo()
                val r = nodo.getUnclippedBoundsInRoot()
                assertTrue("$tag se sale del ancho en ${w}x$h: $r", r.left >= dentro.left - 0.5.dp && r.right <= dentro.right + 0.5.dp)
                assertTrue("$tag no cabe en ${w}x$h: $r", r.top >= dentro.top - 0.5.dp && r.bottom - r.top > 5.dp)
            }
        }
    }
}
