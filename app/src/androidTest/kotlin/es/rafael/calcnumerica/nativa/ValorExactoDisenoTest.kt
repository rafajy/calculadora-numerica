package es.rafael.calcnumerica.nativa

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorEstimado
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.OrigenError
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Salida
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.nativa.sesion.SesionCalculo
import es.rafael.calcnumerica.nativa.ui.componentes.LocalValoresExactos
import es.rafael.calcnumerica.nativa.ui.componentes.ResultadoCard
import es.rafael.calcnumerica.nativa.ui.theme.CalculadoraTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Fase 19B: la comparación con el valor exacto cabe en la tarjeta en 320×640, 360×780 y horizontal, con el aviso y con un error largo. */
@RunWith(AndroidJUnit4::class)
class ValorExactoDisenoTest {
    @get:Rule
    val regla = createComposeRule()

    private class DosSalidas : ConSalidas {
        override fun salidas() = listOf(Salida("x del mínimo", Valor.Vector(doubleArrayOf(1.0000001, 2.0))), Salida("f(mínimo)", Valor.Escalar(1e-14)))
    }

    private fun cruza(a: DpRect, b: DpRect): Boolean {
        val t = 0.5.dp
        return a.left < b.right - t && b.left < a.right - t && a.top < b.bottom - t && b.top < a.bottom - t
    }

    @Test
    fun laComparacionCabeEnTresTamanos() {
        val exactos = SesionCalculo().valoresExactos
        val resultado = Resultado.exito(DosSalidas(), CriterioParada.Exacto, MetodoId.OPT_BFGS, errorEstimado = ErrorEstimado(1e-9, null, OrigenError.PASO_SUCESIVO))
        exactos.aplicar("_s", "[1, 2]") // aplicado antes de mostrar la tarjeta: la sección sale abierta
        var ancho by mutableStateOf(320)
        var alto by mutableStateOf(640)
        regla.setContent {
            val ventana = LocalWindowInfo.current.containerSize
            val actual = LocalDensity.current
            val densidad = minOf(ventana.width / ancho.toFloat(), ventana.height / alto.toFloat())
            CompositionLocalProvider(LocalDensity provides Density(densidad, actual.fontScale), LocalValoresExactos provides exactos) {
                CalculadoraTheme {
                    Box(Modifier.requiredSize(ancho.dp, alto.dp).consumeWindowInsets(WindowInsets.systemBars).testTag("marco")) {
                        Box(Modifier.verticalScroll(rememberScrollState())) { ResultadoCard(resultado, 12, sufijo = "_s", desplazarAlAparecer = false) }
                    }
                }
            }
        }
        // con el aviso (el real es 100 veces el estimado) y con un exacto de otra forma (mensaje largo)
        for (exacto in listOf("[1, 2]", "[[1, 2, 3], [4, 5, 6]]")) for ((w, h) in listOf(320 to 640, 360 to 780, 640 to 360)) {
            ancho = w
            alto = h
            exactos.aplicar("_s", exacto)
            regla.waitForIdle()
            val esperado = if (exacto == "[1, 2]") "aviso_exacto_s" else "error_exacto_s"
            regla.waitUntil(10_000) { regla.onAllNodesWithTag(esperado, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
            val donde = "${w}x$h, $exacto"
            val marco = regla.onNodeWithTag("marco").getUnclippedBoundsInRoot()
            val dentro = DpRect(marco.left, marco.top, marco.left + w.dp, marco.top + h.dp)
            val etiquetas = listOf("campo_exacto_s", "boton_exacto_s", "quitar_exacto_s", esperado) + if (esperado == "aviso_exacto_s") listOf("dato_error_real_s") else emptyList()
            for (tag in etiquetas) {
                val nodo = regla.onNodeWithTag(tag, useUnmergedTree = true)
                nodo.performScrollTo()
                nodo.assertIsDisplayed()
                val b = nodo.getUnclippedBoundsInRoot()
                assertTrue("$tag se sale del ancho en $donde: $b", b.left >= dentro.left - 0.5.dp && b.right <= dentro.right + 0.5.dp)
            }
            val a = regla.onNodeWithTag("boton_exacto_s").getUnclippedBoundsInRoot()
            val b = regla.onNodeWithTag("quitar_exacto_s").getUnclippedBoundsInRoot()
            assertTrue("«Comparar» y «Quitar» se pisan en $donde", !cruza(a, b))
        }
    }
}
