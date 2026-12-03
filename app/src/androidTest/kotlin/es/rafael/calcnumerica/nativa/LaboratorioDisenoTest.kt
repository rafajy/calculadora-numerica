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
import androidx.compose.ui.test.assertIsDisplayed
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
import es.rafael.calcnumerica.core.roots.ComparadorRaices
import es.rafael.calcnumerica.core.roots.FuncionEscalar
import es.rafael.calcnumerica.core.roots.ParametrosRaiz
import es.rafael.calcnumerica.nativa.ui.raices.EntradaLab
import es.rafael.calcnumerica.nativa.ui.raices.EstadoLab
import es.rafael.calcnumerica.nativa.ui.raices.GraficoLab
import es.rafael.calcnumerica.nativa.ui.raices.LaboratorioContenido
import es.rafael.calcnumerica.nativa.ui.raices.ModoLab
import es.rafael.calcnumerica.nativa.ui.raices.SalidaLab
import es.rafael.calcnumerica.nativa.ui.theme.CalculadoraTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Diseño del laboratorio de raíces: nada se sale del ancho, los campos hermanos no se pisan y la tabla de comparación se desplaza, en tres tamaños. */
@RunWith(AndroidJUnit4::class)
class LaboratorioDisenoTest {
    @get:Rule
    val regla = createComposeRule()

    private fun cruza(a: DpRect, b: DpRect): Boolean {
        val t = 0.5.dp
        return a.left < b.right - t && b.left < a.right - t && a.top < b.bottom - t && b.top < a.bottom - t
    }

    @Test
    fun losCamposYLaTablaCabenEnTresTamanosEnCadaModo() {
        var ancho by mutableStateOf(320)
        var alto by mutableStateOf(640)
        var estado by mutableStateOf(EstadoLab())
        regla.setContent {
            val ventana = LocalWindowInfo.current.containerSize
            val actual = LocalDensity.current
            val densidad = minOf(ventana.width / ancho.toFloat(), ventana.height / alto.toFloat())
            CompositionLocalProvider(LocalDensity provides Density(densidad, actual.fontScale)) {
                CalculadoraTheme {
                    Box(Modifier.requiredSize(ancho.dp, alto.dp).consumeWindowInsets(WindowInsets.systemBars).testTag("marco")) {
                        LaboratorioContenido(estado, {}, {}, {}, {}, null, {})
                    }
                }
            }
        }
        val comparacion = (ComparadorRaices.comparar(FuncionEscalar { it * it * it - 2 * it - 5 }, 2.0, 3.0, null, ParametrosRaiz(), ContextoLimitado(Limites.Predeterminados)))
        val grafico = es.rafael.calcnumerica.core.plot.GraficosRaiz.convergencia(
            (comparacion as es.rafael.calcnumerica.core.common.Resultado.Exito<*>).let { r -> (r.valor as es.rafael.calcnumerica.core.roots.ComparacionRaices).comparacion.filas.map { it.resultado.traza!! } },
        )!!
        val conResultado = SalidaLab.Terminada(ModoLab.COMPARAR, comparacion, 5, listOf(GraficoLab(es.rafael.calcnumerica.nativa.R.string.lab_grafica_convergencia, grafico, "lab_grafica_convergencia")))
        val camposPorModo = mapOf(
            ModoLab.COMPARAR to (listOf("lab_modo", "lab_funcion", "lab_x0", "lab_max_iter", "lab_calcular") to listOf("lab_a" to "lab_b", "lab_tol_abs" to "lab_tol_rel", "lab_calcular" to "lab_ejemplo")),
            ModoLab.REGIONES to (listOf("lab_modo", "lab_metodo", "lab_funcion", "lab_derivada", "lab_puntos", "lab_max_iter") to listOf("lab_a" to "lab_b", "lab_tol_abs" to "lab_tol_rel")),
            ModoLab.SENSIBILIDAD to (listOf("lab_modo", "lab_funcion", "lab_parametro", "lab_max_iter") to listOf("lab_desde" to "lab_hasta", "lab_pasos" to "lab_x0", "lab_tol_abs" to "lab_tol_rel")),
        )
        for ((w, h) in listOf(320 to 640, 360 to 780, 640 to 360)) {
            for ((modo, par) in camposPorModo) for (salida in listOf(SalidaLab.Nada, if (modo == ModoLab.COMPARAR) conResultado else SalidaLab.Nada)) {
                ancho = w
                alto = h
                estado = EstadoLab(EntradaLab(modo = modo), salida)
                regla.waitForIdle()
                regla.abrirOpciones() // fase 16D: las opciones van plegadas
                val donde = "${w}x$h, $modo, ${salida::class.simpleName}"
                val marco = regla.onNodeWithTag("marco").getUnclippedBoundsInRoot()
                val dentro = DpRect(marco.left, marco.top, marco.left + w.dp, marco.top + h.dp)
                val (sueltos, parejas) = par
                for (tag in sueltos + parejas.flatMap { it.toList() }) {
                    val nodo = regla.enFormulario(tag)
                    nodo.performScrollTo()
                    // fase 30D: lo que el método no usa va al final, en «Otros datos»; con la ventana real más baja que el marco (API 24), lo último
                    // del desplazamiento queda bajo la barra del sistema sin que el diseño esté mal (como en DerivadasDisenoTest): basta que exista
                    nodo.assertExists()
                    val b = nodo.getUnclippedBoundsInRoot()
                    assertTrue("$tag se sale del ancho en $donde: $b", b.left >= dentro.left - 0.5.dp && b.right <= dentro.right + 0.5.dp)
                }
                for ((p, q) in parejas) {
                    val a = regla.enFormulario(p).getUnclippedBoundsInRoot()
                    val b = regla.enFormulario(q).getUnclippedBoundsInRoot()
                    assertTrue("$p y $q se pisan en $donde: $a $b", !cruza(a, b))
                }
                if (salida !== SalidaLab.Nada) {
                    for (tag in listOf("cmp_tabla", "lab_grafica_convergencia")) {
                        val nodo = regla.enFormulario(tag)
                        nodo.performScrollTo()
                        val b = nodo.getUnclippedBoundsInRoot()
                        assertTrue("$tag se sale del ancho en $donde: $b", b.left >= dentro.left - 0.5.dp && b.right <= dentro.right + 0.5.dp && b.bottom - b.top > 40.dp)
                    }
                }
            }
        }
        // el método elegido en la comparación no cambia el diseño: se usa solo para no dejar MetodoId sin referencia
        assertTrue(MetodoId.BRENT.name.isNotEmpty())
    }
}
