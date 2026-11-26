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
import es.rafael.calcnumerica.core.common.ParametroId
import es.rafael.calcnumerica.core.plot.GraficosInteg
import es.rafael.calcnumerica.core.quad.Compuestas
import es.rafael.calcnumerica.core.roots.FuncionEscalar
import es.rafael.calcnumerica.nativa.ui.integrales.EntradaInteg
import es.rafael.calcnumerica.nativa.ui.integrales.EstadoInteg
import es.rafael.calcnumerica.nativa.ui.integrales.GraficoInteg
import es.rafael.calcnumerica.nativa.ui.integrales.IntegralesContenido
import es.rafael.calcnumerica.nativa.ui.integrales.METODOS_INTEGRACION
import es.rafael.calcnumerica.nativa.ui.integrales.REGLAS_INTEGRACION
import es.rafael.calcnumerica.nativa.ui.integrales.SalidaInteg
import es.rafael.calcnumerica.nativa.ui.theme.CalculadoraTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Diseño de Integrales: nada se sale del ancho, los campos hermanos no se pisan y la tabla y la gráfica caben, en tres tamaños. */
@RunWith(AndroidJUnit4::class)
class IntegralesDisenoTest {
    @get:Rule
    val regla = createComposeRule()

    private fun cruza(a: DpRect, b: DpRect): Boolean {
        val t = 0.5.dp
        return a.left < b.right - t && b.left < a.right - t && a.top < b.bottom - t && b.top < a.bottom - t
    }

    @Test
    fun losCamposLaTablaYLasGraficasCabenEnTresTamanosParaCadaMetodo() {
        var ancho by mutableStateOf(320)
        var alto by mutableStateOf(640)
        var estado by mutableStateOf(EstadoInteg())
        regla.setContent {
            val ventana = LocalWindowInfo.current.containerSize
            val actual = LocalDensity.current
            val densidad = minOf(ventana.width / ancho.toFloat(), ventana.height / alto.toFloat())
            CompositionLocalProvider(LocalDensity provides Density(densidad, actual.fontScale)) {
                CalculadoraTheme {
                    Box(Modifier.requiredSize(ancho.dp, alto.dp).consumeWindowInsets(WindowInsets.systemBars).testTag("marco")) {
                        IntegralesContenido(estado, {}, {}, {}, {}, null, {})
                    }
                }
            }
        }
        val g = FuncionEscalar { Math.exp(-it * it) }
        val resultado = Compuestas.integrar(MetodoId.INTEG_TRAPECIO, g, 0.0, 1.0, 8, ContextoLimitado(Limites.Predeterminados))
        val traza = (resultado as es.rafael.calcnumerica.core.common.Resultado.Exito).traza
        val grafico = GraficoInteg(es.rafael.calcnumerica.nativa.R.string.ig_grafica_convergencia, GraficosInteg.convergencia(MetodoId.INTEG_TRAPECIO, traza)!!, "ig_grafica_convergencia")
        val conResultado = SalidaInteg.Terminada(MetodoId.INTEG_TRAPECIO, resultado, 5, listOf(grafico))
        val comunes = listOf("ig_metodo", "ig_funcion", "ig_a", "ig_b", "ig_n", "ig_omega", "ig_singular", "ig_puntos_especiales", "ig_puntos_salida", "ig_tol_abs", "ig_tol_rel", "ig_max_sub", "ig_niveles", "ig_calcular", "ig_ejemplo")
        val parejasComunes = listOf("ig_a" to "ig_b", "ig_tol_abs" to "ig_tol_rel", "ig_calcular" to "ig_ejemplo")
        for ((w, h) in listOf(320 to 640, 360 to 780, 640 to 360)) {
            for (metodo in METODOS_INTEGRACION) for (salida in listOf(SalidaInteg.Nada, if (metodo == MetodoId.INTEG_TRAPECIO) conResultado else SalidaInteg.Nada)) {
                ancho = w
                alto = h
                estado = EstadoInteg(EntradaInteg(metodo = metodo), salida)
                regla.waitForIdle()
                regla.abrirOpciones() // fase 16D: las opciones van plegadas
                val donde = "${w}x$h, $metodo, ${salida::class.simpleName}"
                // el tipo seno/coseno solo en Filon; la elección simple/compuesta solo en las reglas (fase 16D)
                val oscila = ParametroId.TIPO_OSCILACION in metodo.parametros
                val esRegla = metodo in REGLAS_INTEGRACION
                // fase 28B: con Gauss con peso el intervalo lo fija el peso y en lugar de a y b va su explicación
                val intervalo = ParametroId.INTERVALO in metodo.parametros
                val base = if (intervalo) comunes else comunes - setOf("ig_a", "ig_b") + "ig_dominio_peso"
                val etiquetas = base + (if (oscila) listOf("ig_tipo_seno", "ig_tipo_coseno") else listOf("ig_tipo_motivo")) + (if (esRegla) listOf("ig_regla_simple", "ig_regla_compuesta") else emptyList())
                val parejas = parejasComunes.filter { intervalo || it.first != "ig_a" } + (if (oscila) listOf("ig_tipo_seno" to "ig_tipo_coseno") else emptyList()) + (if (esRegla) listOf("ig_regla_simple" to "ig_regla_compuesta") else emptyList())
                val marco = regla.onNodeWithTag("marco").getUnclippedBoundsInRoot()
                val dentro = DpRect(marco.left, marco.top, marco.left + w.dp, marco.top + h.dp)
                for (tag in etiquetas) {
                    val nodo = regla.enFormulario(tag)
                    nodo.performScrollTo()
                    // con la ventana real más baja que el marco (API 24), lo último del desplazamiento queda bajo la barra del sistema y assertIsDisplayed
                    // falla sin que el diseño esté mal (fase 5B): se comprueba que el nodo cae dentro del marco
                    nodo.assertExists()
                    val v = nodo.getUnclippedBoundsInRoot()
                    assertTrue("$tag queda fuera del marco en $donde: $v", masAltoQueElMarco(v, dentro) || v.top >= dentro.top - 0.5.dp && v.bottom <= dentro.bottom + 0.5.dp)
                    val b = nodo.getUnclippedBoundsInRoot()
                    assertTrue("$tag se sale del ancho en $donde: $b", b.left >= dentro.left - 0.5.dp && b.right <= dentro.right + 0.5.dp)
                }
                for ((p, q) in parejas) {
                    val a = regla.enFormulario(p).getUnclippedBoundsInRoot()
                    val b = regla.enFormulario(q).getUnclippedBoundsInRoot()
                    assertTrue("$p y $q se pisan en $donde: $a $b", !cruza(a, b))
                }
                if (salida !== SalidaInteg.Nada) {
                    for (tag in listOf("rz_tabla_traza", "ig_grafica_convergencia")) {
                        val nodo = regla.enFormulario(tag)
                        nodo.performScrollTo()
                        val b = nodo.getUnclippedBoundsInRoot()
                        assertTrue("$tag se sale del ancho en $donde: $b", b.left >= dentro.left - 0.5.dp && b.right <= dentro.right + 0.5.dp && b.bottom - b.top > 40.dp)
                    }
                }
            }
        }
    }
}
