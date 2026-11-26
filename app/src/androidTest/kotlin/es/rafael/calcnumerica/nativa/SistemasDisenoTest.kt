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
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.ParametroId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.linalg.CompararSistemas
import es.rafael.calcnumerica.core.linalg.Generadores
import es.rafael.calcnumerica.core.linalg.Recomendador
import es.rafael.calcnumerica.nativa.ui.matrices.EntradaMatrices
import es.rafael.calcnumerica.nativa.ui.matrices.EstadoMatrices
import es.rafael.calcnumerica.nativa.ui.matrices.GrillaMatriz
import es.rafael.calcnumerica.nativa.ui.matrices.METODOS_SISTEMAS_PUBLICOS
import es.rafael.calcnumerica.nativa.ui.matrices.MatricesContenido
import es.rafael.calcnumerica.nativa.ui.matrices.SalidaMatrices
import es.rafael.calcnumerica.nativa.ui.theme.CalculadoraTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Diseño de «Sistemas de ecuaciones»: cada operación cabe en 320×640, 360×780 y horizontal, con sus campos y sin pisarse; la comparación y la recomendación también. */
@RunWith(AndroidJUnit4::class)
class SistemasDisenoTest {
    @get:Rule
    val regla = createComposeRule()

    private fun cruza(a: DpRect, b: DpRect): Boolean {
        val t = 0.5.dp
        return a.left < b.right - t && b.left < a.right - t && a.top < b.bottom - t && b.top < a.bottom - t
    }

    @Test
    fun cadaOperacionDeSistemasCabeEnTresTamanosConSusCamposYSusTablas() {
        var ancho by mutableStateOf(320)
        var alto by mutableStateOf(640)
        var estado by mutableStateOf(EstadoMatrices())
        regla.setContent {
            val ventana = LocalWindowInfo.current.containerSize
            val actual = LocalDensity.current
            val densidad = minOf(ventana.width / ancho.toFloat(), ventana.height / alto.toFloat())
            CompositionLocalProvider(LocalDensity provides Density(densidad, actual.fontScale)) {
                CalculadoraTheme {
                    Box(Modifier.requiredSize(ancho.dp, alto.dp).consumeWindowInsets(WindowInsets.systemBars).testTag("marco")) {
                        MatricesContenido(estado, emptyList(), {}, { _, _, _, _ -> }, { _, _, _ -> }, {}, { _, _ -> }, {}, {}, {}, {}, null, {}, operaciones = METODOS_SISTEMAS_PUBLICOS, titulo = R.string.ss_titulo, etiqueta = "pantalla_sistemas")
                    }
                }
            }
        }
        val a = Generadores.tridiagonal(5, -1.0, 2.0, -1.0)
        val b = DoubleArray(5) { 1.0 }
        val comparacion = CompararSistemas.de(a, b, 1.3) as Resultado.Exito<ConSalidas>
        val recomendacion = Recomendador.de(a) as Resultado.Exito<ConSalidas>
        for ((w, h) in listOf(320 to 640, 360 to 780, 640 to 360)) {
            for (op in METODOS_SISTEMAS_PUBLICOS) for (lado in listOf(2, 10)) {
                ancho = w
                alto = h
                val g = if (lado == 10) GrillaMatriz(10, 10, List(100) { "${it + 1}.5" }) else GrillaMatriz(5, 5, List(25) { "1" })
                val salida = when {
                    op == MetodoId.SISTEMAS_COMPARAR && lado == 2 -> SalidaMatrices.Terminada(op, comparacion, 2, a)
                    op == MetodoId.SISTEMAS_RECOMENDADOR && lado == 2 -> SalidaMatrices.Terminada(op, recomendacion, 2, a)
                    else -> SalidaMatrices.Nada
                }
                val entrada = EntradaMatrices(
                    operacion = op, a = g, b = GrillaMatriz(g.filas, 1, List(g.filas) { "1" }), c = GrillaMatriz(g.columnas, 1, List(g.columnas) { "0" }),
                )
                estado = EstadoMatrices(entrada, salida)
                regla.waitForIdle()
                regla.abrirOpciones() // fase 16D: las opciones van plegadas
                val donde = "${w}x$h, $op, ${lado}x$lado"
                val marco = regla.onNodeWithTag("marco").getUnclippedBoundsInRoot()
                val dentro = DpRect(marco.left, marco.top, marco.left + w.dp, marco.top + h.dp)
                val etiquetas = mutableListOf("mt_operacion", "mt_a_editor", "mt_a_generar", "mt_calcular")
                if (ParametroId.VECTOR_B in op.parametros) etiquetas += listOf("mt_b_editor", "mt_b_generar")
                if (ParametroId.VECTOR_X in op.parametros) etiquetas += listOf("mt_c_editor", "mt_c_generar", "mt_c_cargar", "mt_c_guardar")
                if (ParametroId.OMEGA in op.parametros) etiquetas += "mt_omega"
                if (ParametroId.TOLERANCIA_RELATIVA in op.parametros) etiquetas += "mt_tolerancia"
                if (ParametroId.MAX_ITERACIONES in op.parametros) etiquetas += "mt_max_iter"
                if (ParametroId.PERTURBACION in op.parametros) etiquetas += listOf("mt_epsilon", "mt_semilla")
                for (tag in etiquetas) {
                    val nodo = regla.enFormulario(tag)
                    nodo.performScrollTo()
                    val r = nodo.getUnclippedBoundsInRoot()
                    assertTrue("$tag se sale del ancho en $donde: $r", r.left >= dentro.left - 0.5.dp && r.right <= dentro.right + 0.5.dp)
                    if (!tag.endsWith("_editor")) assertTrue("$tag no cabe en el marco en $donde: $r", masAltoQueElMarco(r, dentro) || r.top >= dentro.top - 0.5.dp)
                }
                if (ParametroId.VECTOR_X in op.parametros) {
                    val acciones = listOf("mt_c_generar", "mt_c_cargar", "mt_c_guardar").map { regla.enFormulario(it).getUnclippedBoundsInRoot() }
                    for (i in acciones.indices) for (j in i + 1 until acciones.size) assertTrue("acciones de x $i y $j se pisan en $donde", !cruza(acciones[i], acciones[j]))
                }
                val visuales = when {
                    op == MetodoId.SISTEMAS_COMPARAR && lado == 2 -> listOf("sc_tabla")
                    op == MetodoId.SISTEMAS_RECOMENDADOR && lado == 2 -> listOf("rc_panel", "rc_razones")
                    else -> emptyList()
                }
                for (tag in visuales) {
                    val nodo = regla.enFormulario(tag)
                    nodo.performScrollTo()
                    val v = nodo.getUnclippedBoundsInRoot()
                    assertTrue("$tag se sale del ancho en $donde: $v", v.left >= dentro.left - 0.5.dp && v.right <= dentro.right + 0.5.dp && v.bottom - v.top > 10.dp)
                }
            }
        }
    }
}
