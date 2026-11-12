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
import es.rafael.calcnumerica.core.plot.GraficosPoli
import es.rafael.calcnumerica.core.poly.OperacionPolinomio
import es.rafael.calcnumerica.core.poly.Polinomio
import es.rafael.calcnumerica.core.poly.RaicesPolinomio
import es.rafael.calcnumerica.nativa.ui.polinomios.EntradaPolinomios
import es.rafael.calcnumerica.nativa.ui.polinomios.EstadoPolinomios
import es.rafael.calcnumerica.nativa.ui.polinomios.GraficoPoli
import es.rafael.calcnumerica.nativa.ui.polinomios.PolinomiosContenido
import es.rafael.calcnumerica.nativa.ui.polinomios.SalidaPolinomios
import es.rafael.calcnumerica.nativa.ui.theme.CalculadoraTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Diseño del módulo Polinomios (fase 17B): cada operación, con y sin resultado, cabe en 320×640, 360×780 y horizontal. */
@RunWith(AndroidJUnit4::class)
class PolinomiosDisenoTest {
    @get:Rule
    val regla = createComposeRule()

    private fun cruza(a: DpRect, b: DpRect): Boolean {
        val t = 0.5.dp
        return a.left < b.right - t && b.left < a.right - t && a.top < b.bottom - t && b.top < a.bottom - t
    }

    @Test
    fun cadaOperacionCabeEnTresTamanos() {
        var ancho by mutableStateOf(320)
        var alto by mutableStateOf(640)
        var estado by mutableStateOf(EstadoPolinomios())
        regla.setContent {
            val ventana = LocalWindowInfo.current.containerSize
            val actual = LocalDensity.current
            val densidad = minOf(ventana.width / ancho.toFloat(), ventana.height / alto.toFloat())
            CompositionLocalProvider(LocalDensity provides Density(densidad, actual.fontScale)) {
                CalculadoraTheme {
                    Box(Modifier.requiredSize(ancho.dp, alto.dp).consumeWindowInsets(WindowInsets.systemBars).testTag("marco")) {
                        PolinomiosContenido(estado, {}, {}, {}, {}, null, {})
                    }
                }
            }
        }
        val p = Polinomio.deDescendentes(doubleArrayOf(1.0, -1.0, -1.0, -15.0)) // −1 ± 2i y 3
        val r = RaicesPolinomio.calcular(p)
        val raices = (r as es.rafael.calcnumerica.core.common.Resultado.Exito).valor
        val graficos = listOf(
            GraficoPoli(es.rafael.calcnumerica.nativa.R.string.pl_grafica_funcion, GraficosPoli.funcion(p, raices.distintasRe, raices.distintasIm)!!, "pl_grafica_funcion"),
            GraficoPoli(es.rafael.calcnumerica.nativa.R.string.pl_grafica_plano, GraficosPoli.planoComplejo(raices.distintasRe, raices.distintasIm)!!, "pl_grafica_plano"),
        )
        @Suppress("UNCHECKED_CAST")
        val conResultado = SalidaPolinomios.Terminada(OperacionPolinomio.RAICES, r as es.rafael.calcnumerica.core.common.Resultado<es.rafael.calcnumerica.core.common.ConSalidas>, 3, graficos)
        for ((w, h) in listOf(320 to 640, 360 to 780, 640 to 360)) {
            for (op in OperacionPolinomio.entries) for (salida in listOf(SalidaPolinomios.Nada, if (op == OperacionPolinomio.RAICES) conResultado else SalidaPolinomios.Nada)) {
                ancho = w
                alto = h
                estado = EstadoPolinomios(EntradaPolinomios(operacion = op, p = "1, -1, -1, -15"), salida)
                regla.waitForIdle()
                val donde = "${w}x$h, $op, ${salida::class.simpleName}"
                val marco = regla.onNodeWithTag("marco").getUnclippedBoundsInRoot()
                val dentro = DpRect(marco.left, marco.top, marco.left + w.dp, marco.top + h.dp)
                val etiquetas = listOf("pl_p", "pl_q", "pl_x", "pl_op_${op.name.lowercase()}", "pl_ayuda", "pl_calcular", "pl_ejemplo") +
                    if (salida !== SalidaPolinomios.Nada) listOf("tarjeta_resultado_pl", "rz_tabla_traza", "pl_grafica_funcion", "pl_grafica_plano") else emptyList()
                for (tag in etiquetas) {
                    val nodo = regla.onNodeWithTag(tag)
                    nodo.performScrollTo()
                    nodo.assertExists()
                    val b = nodo.getUnclippedBoundsInRoot()
                    // la tabla se desplaza en horizontal; lo demás no puede salirse del ancho
                    if (tag != "rz_tabla_traza") assertTrue("$tag se sale del ancho en $donde: $b", b.left >= dentro.left - 0.5.dp && b.right <= dentro.right + 0.5.dp)
                }
                val a = regla.onNodeWithTag("pl_calcular").getUnclippedBoundsInRoot()
                val b = regla.onNodeWithTag("pl_ejemplo").getUnclippedBoundsInRoot()
                assertTrue("Calcular y Ejemplo se pisan en $donde", !cruza(a, b))
            }
        }
    }
}
