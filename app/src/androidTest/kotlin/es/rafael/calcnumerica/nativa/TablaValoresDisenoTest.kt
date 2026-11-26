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
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.core.plot.TablaDeValores
import es.rafael.calcnumerica.core.plot.TablaValores
import es.rafael.calcnumerica.nativa.ui.tabla.EntradaTabla
import es.rafael.calcnumerica.nativa.ui.tabla.EstadoTabla
import es.rafael.calcnumerica.nativa.ui.tabla.InterpreteTabla
import es.rafael.calcnumerica.nativa.ui.tabla.ModoPaso
import es.rafael.calcnumerica.nativa.ui.tabla.SalidaTabla
import es.rafael.calcnumerica.nativa.ui.tabla.TablaValoresContenido
import es.rafael.calcnumerica.nativa.ui.theme.CalculadoraTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Diseño del módulo Tabla de valores (fase 19C) en 320×640, 360×780 y horizontal: el formulario con 1 y 4 funciones y el resultado con huecos. */
@RunWith(AndroidJUnit4::class)
class TablaValoresDisenoTest {
    @get:Rule
    val regla = createComposeRule()

    private fun terminada(e: EntradaTabla): SalidaTabla.Terminada {
        val plan = InterpreteTabla.planear(e, Contexto()).first!!
        @Suppress("UNCHECKED_CAST")
        val r = TablaValores.tabular(plan.columnas, plan.xs) as Resultado<ConSalidas>
        val escena = ((r as Resultado.Exito).valor as TablaDeValores).let { TablaValores.escena(it) }
        return SalidaTabla.Terminada(r, 12, escena, e)
    }

    @Test
    fun elFormularioYElResultadoCabenEnTresTamanos() {
        var ancho by mutableStateOf(320)
        var alto by mutableStateOf(640)
        var estado by mutableStateOf(EstadoTabla())
        regla.setContent {
            val ventana = LocalWindowInfo.current.containerSize
            val actual = LocalDensity.current
            val densidad = minOf(ventana.width / ancho.toFloat(), ventana.height / alto.toFloat())
            CompositionLocalProvider(LocalDensity provides Density(densidad, actual.fontScale)) {
                CalculadoraTheme {
                    Box(Modifier.requiredSize(ancho.dp, alto.dp).consumeWindowInsets(WindowInsets.systemBars).testTag("marco")) {
                        TablaValoresContenido(estado, {}, {}, {}, {}, {}, {}, null, {}, {})
                    }
                }
            }
        }
        val cuatro = EntradaTabla(funciones = listOf("x^2", "ln(x)", "sqrt(1 - x^2)/(x - 0.5)", "exp(-x)*sin(10*x)"), desde = "-1", hasta = "2", paso = "0.25")
        val casos = listOf(
            EstadoTabla() to listOf("tv_funcion_0", "tv_anadir", "tv_desde", "tv_hasta", "tv_modo_paso", "tv_modo_puntos", "tv_paso", "tv_calcular", "tv_ejemplo"),
            EstadoTabla(cuatro.copy(modo = ModoPaso.PUNTOS)) to listOf("tv_funcion_3", "tv_quitar_0", "tv_quitar_3", "tv_puntos"),
            EstadoTabla(cuatro, terminada(cuatro)) to listOf("tarjeta_resultado_tv", "rz_tabla_traza", "boton_csv_traza", "tv_hueco_0", "tv_grafica", "tv_abrir_graficos"),
        )
        for ((w, h) in listOf(320 to 640, 360 to 780, 640 to 360)) {
            for ((k, caso) in casos.withIndex()) {
                ancho = w
                alto = h
                estado = caso.first
                regla.waitForIdle()
                val donde = "${w}x$h, caso $k"
                val marco = regla.onNodeWithTag("marco").getUnclippedBoundsInRoot()
                val dentro = DpRect(marco.left, marco.top, marco.left + w.dp, marco.top + h.dp)
                for (tag in caso.second) {
                    val nodo = regla.enFormulario(tag, useUnmergedTree = true)
                    nodo.performScrollTo()
                    val b = nodo.getUnclippedBoundsInRoot()
                    // la tabla se desplaza en horizontal: su contenedor cabe, sus columnas no tienen por qué
                    assertTrue("$tag se sale del ancho en $donde: $b", b.left >= dentro.left - 0.5.dp && (tag == "rz_tabla_traza" || b.right <= dentro.right + 0.5.dp))
                    assertTrue("$tag queda fuera del marco en $donde: $b", masAltoQueElMarco(b, dentro) || b.top >= dentro.top - 0.5.dp && (b.bottom <= dentro.bottom + 0.5.dp || b.bottom - b.top > h.dp))
                }
            }
        }
    }
}
