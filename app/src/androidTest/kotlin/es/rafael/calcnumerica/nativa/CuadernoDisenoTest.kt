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
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.notebook.EstadoCelda
import es.rafael.calcnumerica.core.notebook.TipoCelda
import es.rafael.calcnumerica.nativa.ui.cuaderno.AccionesCuaderno
import es.rafael.calcnumerica.nativa.ui.cuaderno.CeldaVista
import es.rafael.calcnumerica.nativa.ui.cuaderno.CuadernoContenido
import es.rafael.calcnumerica.nativa.ui.cuaderno.EstadoCuaderno
import es.rafael.calcnumerica.nativa.ui.theme.CalculadoraTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Diseño del cuaderno: celdas con resultado, función, error largo, nota y una en edición caben en tres tamaños. */
@RunWith(AndroidJUnit4::class)
class CuadernoDisenoTest {
    @get:Rule
    val regla = createComposeRule()

    @Test
    fun lasCeldasCabenEnTresTamanos() {
        var ancho by mutableStateOf(320)
        var alto by mutableStateOf(640)
        var estado by mutableStateOf(EstadoCuaderno())
        regla.setContent {
            val ventana = LocalWindowInfo.current.containerSize
            val actual = LocalDensity.current
            val densidad = minOf(ventana.width / ancho.toFloat(), ventana.height / alto.toFloat())
            CompositionLocalProvider(LocalDensity provides Density(densidad, actual.fontScale)) {
                CalculadoraTheme {
                    Box(Modifier.requiredSize(ancho.dp, alto.dp).consumeWindowInsets(WindowInsets.systemBars).testTag("marco")) {
                        CuadernoContenido(estado, AccionesCuaderno(), null, {})
                    }
                }
            }
        }
        val celdas = listOf(
            CeldaVista(1, TipoCelda.NOTA, "Problema 3: una nota larga que ocupa varias líneas para ver que se reparte bien en una pantalla estrecha", EstadoCelda.Nota),
            CeldaVista(2, TipoCelda.EXPRESION, "masa_total = densidad * volumen_del_deposito_cilindrico", EstadoCelda.Calculada(Valor.Escalar(0.30000000000000004), "masa_total")),
            CeldaVista(3, TipoCelda.EXPRESION, "f(x, y) = x^2 + y^2", EstadoCelda.Funcion("f(x, y)")),
            CeldaVista(4, TipoCelda.EXPRESION, "a = b + 1", EstadoCelda.Fallida(ErrorNumerico.DependenciaCircular(listOf("a", "b", "a")))),
            CeldaVista(5, TipoCelda.EXPRESION, "[[1,2,3],[4,5,6]]", EstadoCelda.Calculada(Valor.Matriz(2, 3, doubleArrayOf(1.0, 2.0, 3.0, 4.0, 5.0, 6.0)), null)),
            CeldaVista(6, TipoCelda.EXPRESION, "", null),
        )
        for ((w, h) in listOf(320 to 640, 360 to 780, 640 to 360)) {
            for (editando in listOf(null, 2L)) {
                ancho = w
                alto = h
                estado = EstadoCuaderno(celdas, editando = editando, borrador = "masa_total = densidad * volumen", enCurso = editando != null, recalculadas = 3)
                regla.waitForIdle()
                val donde = "${w}x$h, editando $editando"
                val marco = regla.onNodeWithTag("marco").getUnclippedBoundsInRoot()
                val dentro = DpRect(marco.left, marco.top, marco.left + w.dp, marco.top + h.dp)
                val etiquetas = mutableListOf("cu_estado", "cu_celda_1", "cu_celda_2", "cu_resultado_3", "cu_error_4", "cu_resultado_5", "cu_texto_6", "cu_menu_2", "cu_anadir_expresion", "cu_anadir_nota", "cu_anadir_grafica", "cu_anadir_metodo", "cu_recalcular_todo", "cu_pdf")
                etiquetas += if (editando != null) listOf("cu_editor", "cu_aplicar", "cu_descartar", "cu_cancelar") else listOf("cu_resultado_2", "cu_texto_2")
                for (tag in etiquetas) {
                    regla.onNodeWithTag("cu_lista").performScrollToNode(hasTestTag(tag))
                    val r = regla.enFormulario(tag, useUnmergedTree = true).getUnclippedBoundsInRoot()
                    assertTrue("$tag se sale del ancho en $donde: $r", r.left >= dentro.left - 0.5.dp && r.right <= dentro.right + 0.5.dp)
                    assertTrue("$tag no cabe en el marco en $donde: $r", masAltoQueElMarco(r, dentro) || r.top >= dentro.top - 0.5.dp && r.bottom - r.top > 5.dp)
                }
            }
        }
    }
}
