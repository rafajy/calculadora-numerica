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
import es.rafael.calcnumerica.core.deriv.BarridoH
import es.rafael.calcnumerica.core.deriv.ParametrosDerivada
import es.rafael.calcnumerica.core.deriv.ResultadoBarrido
import es.rafael.calcnumerica.core.plot.GraficosDeriv
import es.rafael.calcnumerica.core.roots.FuncionEscalar
import es.rafael.calcnumerica.nativa.ui.derivadas.DerivadasContenido
import es.rafael.calcnumerica.nativa.ui.derivadas.EntradaDeriv
import es.rafael.calcnumerica.nativa.ui.derivadas.EstadoDeriv
import es.rafael.calcnumerica.nativa.ui.derivadas.GraficoDeriv
import es.rafael.calcnumerica.nativa.ui.derivadas.METODOS_DERIVACION
import es.rafael.calcnumerica.nativa.ui.derivadas.SalidaDeriv
import es.rafael.calcnumerica.nativa.ui.theme.CalculadoraTheme
import org.junit.Assert.assertTrue
import kotlinx.coroutines.flow.first
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Diseño de Derivadas: nada se sale del ancho, los campos hermanos no se pisan y las tablas y gráficas caben, en tres tamaños. */
@RunWith(AndroidJUnit4::class)
class DerivadasDisenoTest {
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
        var estado by mutableStateOf(EstadoDeriv())
        regla.setContent {
            val ventana = LocalWindowInfo.current.containerSize
            val actual = LocalDensity.current
            val densidad = minOf(ventana.width / ancho.toFloat(), ventana.height / alto.toFloat())
            CompositionLocalProvider(LocalDensity provides Density(densidad, actual.fontScale)) {
                CalculadoraTheme {
                    Box(Modifier.requiredSize(ancho.dp, alto.dp).consumeWindowInsets(WindowInsets.systemBars).testTag("marco")) {
                        DerivadasContenido(estado, {}, {}, {}, {}, null, {})
                    }
                }
            }
        }
        val resultado = BarridoH.barrer(FuncionEscalar { Math.sin(it) }, 1.0, ParametrosDerivada(), ContextoLimitado(Limites.Predeterminados))
        val barrido = (resultado as Resultado.Exito<ResultadoBarrido>).valor
        val grafico = GraficoDeriv(es.rafael.calcnumerica.nativa.R.string.dv_grafica_barrido, GraficosDeriv.barrido(barrido)!!, "dv_grafica_barrido")
        val conResultado = SalidaDeriv.Terminada(MetodoId.DERIV_BARRIDO_H, resultado, 5, listOf(grafico))
        val parejas = listOf("dv_orden" to "dv_precision", "dv_calcular" to "dv_ejemplo")
        for ((w, h) in listOf(320 to 640, 360 to 780, 640 to 360)) {
            for (metodo in METODOS_DERIVACION) for (salida in listOf(SalidaDeriv.Nada, if (metodo == MetodoId.DERIV_BARRIDO_H) conResultado else SalidaDeriv.Nada)) {
                ancho = w
                alto = h
                estado = EstadoDeriv(EntradaDeriv(metodo = metodo), salida)
                regla.waitForIdle()
                regla.abrirOpciones() // fase 16D: las opciones van plegadas
                val donde = "${w}x$h, $metodo, ${salida::class.simpleName}"
                val marco = regla.onNodeWithTag("marco").getUnclippedBoundsInRoot()
                val dentro = DpRect(marco.left, marco.top, marco.left + w.dp, marco.top + h.dp)
                val etiquetas = if (metodo == MetodoId.DERIV_DATOS) listOf("dv_metodo", "dv_tabla", "dv_orden", "dv_grado", "dv_ventana", "dv_calcular", "dv_ejemplo")
                else listOf("dv_metodo", "dv_funcion", "dv_variables", "dv_punto", "dv_respecto", "dv_orden", "dv_precision", "dv_esquema", "dv_h", "dv_niveles", "dv_calcular", "dv_ejemplo")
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
                for ((p, q) in if (metodo == MetodoId.DERIV_DATOS) listOf("dv_orden" to "dv_grado", "dv_calcular" to "dv_ejemplo") else parejas) {
                    val a = regla.enFormulario(p).getUnclippedBoundsInRoot()
                    val b = regla.enFormulario(q).getUnclippedBoundsInRoot()
                    assertTrue("$p y $q se pisan en $donde: $a $b", !cruza(a, b))
                }
                if (salida !== SalidaDeriv.Nada) {
                    for (tag in listOf("rz_tabla_traza", "dv_grafica_barrido")) {
                        val nodo = regla.enFormulario(tag)
                        nodo.performScrollTo()
                        val b = nodo.getUnclippedBoundsInRoot()
                        assertTrue("$tag se sale del ancho en $donde: $b", b.left >= dentro.left - 0.5.dp && b.right <= dentro.right + 0.5.dp && b.bottom - b.top > 40.dp)
                    }
                }
            }
        }
    }

    /** Fase 22C: el resultado de la derivada simbólica (fórmula larga, condiciones, «Guardar como función» y la gráfica de f y f′) cabe. */
    @Test
    fun laDerivadaSimbolicaCabeEnTresTamanos() {
        var ancho by mutableStateOf(320)
        var alto by mutableStateOf(640)
        var estado by mutableStateOf(EstadoDeriv())
        regla.setContent {
            val ventana = LocalWindowInfo.current.containerSize
            val actual = LocalDensity.current
            val densidad = minOf(ventana.width / ancho.toFloat(), ventana.height / alto.toFloat())
            CompositionLocalProvider(LocalDensity provides Density(densidad, actual.fontScale)) {
                CalculadoraTheme {
                    Box(Modifier.requiredSize(ancho.dp, alto.dp).consumeWindowInsets(WindowInsets.systemBars).testTag("marco")) {
                        DerivadasContenido(estado, {}, {}, {}, {}, null, {}, onGuardarFuncion = { _, _ -> })
                    }
                }
            }
        }
        val vm = es.rafael.calcnumerica.nativa.ui.derivadas.DerivadasViewModel(es.rafael.calcnumerica.nativa.sesion.SesionCalculo())
        vm.cambiar(es.rafael.calcnumerica.nativa.ui.derivadas.EntradaDeriv(MetodoId.DERIV_SIMBOLICA, "abs(x)*exp(-x^2/2)*sin(3x)/(1 + x^2)^2", "x", "0.7", orden = "2"))
        vm.calcular()
        val conResultado = kotlinx.coroutines.runBlocking {
            kotlinx.coroutines.withTimeout(30_000) { vm.estado.first { !it.enCurso && it.salida is SalidaDeriv.Terminada } }
        }
        for ((w, h) in listOf(320 to 640, 360 to 780, 640 to 360)) {
            ancho = w
            alto = h
            estado = conResultado
            regla.waitForIdle()
            val marco = regla.onNodeWithTag("marco").getUnclippedBoundsInRoot()
            val dentro = DpRect(marco.left, marco.top, marco.left + w.dp, marco.top + h.dp)
            for (tag in listOf("enlace_ficha", "dv_formula", "dv_condiciones", "dv_guardar_funcion", "tarjeta_resultado_dv", "dv_grafica_simbolica")) {
                val nodo = regla.enFormulario(tag)
                nodo.performScrollTo()
                val b = nodo.getUnclippedBoundsInRoot()
                assertTrue("$tag se sale del ancho en ${w}x$h: $b", b.left >= dentro.left - 0.5.dp && b.right <= dentro.right + 0.5.dp)
                assertTrue("$tag queda fuera del marco en ${w}x$h: $b", masAltoQueElMarco(b, dentro) || b.top >= dentro.top - 0.5.dp && b.top < dentro.bottom)
            }
        }
    }
}
