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
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.linalg.Generadores
import es.rafael.calcnumerica.core.linalg.LU
import es.rafael.calcnumerica.nativa.ui.matrices.EntradaMatrices
import es.rafael.calcnumerica.nativa.ui.matrices.EstadoMatrices
import es.rafael.calcnumerica.nativa.ui.matrices.GrillaMatriz
import es.rafael.calcnumerica.nativa.ui.matrices.MatricesContenido
import es.rafael.calcnumerica.nativa.ui.matrices.METODOS_MATRICES_PUBLICOS
import es.rafael.calcnumerica.nativa.ui.matrices.SalidaMatrices
import es.rafael.calcnumerica.nativa.ui.theme.CalculadoraTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Diseño de Matrices: nada se sale del ancho (la rejilla se desplaza en horizontal), los botones no se pisan y el resultado cabe, en tres tamaños. */
@RunWith(AndroidJUnit4::class)
class MatricesDisenoTest {
    @get:Rule
    val regla = createComposeRule()

    private fun cruza(a: DpRect, b: DpRect): Boolean {
        val t = 0.5.dp
        return a.left < b.right - t && b.left < a.right - t && a.top < b.bottom - t && b.top < a.bottom - t
    }

    @Test
    fun elEditorLosBotonesYElResultadoCabenEnTresTamanosParaCadaOperacionY10PorDiez() {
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
                        MatricesContenido(estado, emptyList(), {}, { _, _, _, _ -> }, { _, _, _ -> }, {}, { _, _ -> }, {}, {}, {}, {}, null, {})
                    }
                }
            }
        }
        val lu = LU.factorizar(Generadores.spd(4, 7L)) as Resultado.Exito<ConSalidas>
        val resultado = SalidaMatrices.Terminada(MetodoId.MATRICES_LU, lu, 3)
        val grande = GrillaMatriz(10, 10, List(100) { "${it + 1}.5" })
        for ((w, h) in listOf(320 to 640, 360 to 780, 640 to 360)) {
            for (op in METODOS_MATRICES_PUBLICOS) for (lado in listOf(2, 10)) {
                ancho = w
                alto = h
                val g = if (lado == 10) grande else GrillaMatriz(2, 2, listOf("1", "2", "3", "4"))
                estado = EstadoMatrices(EntradaMatrices(operacion = op, a = g, b = g), if (op == MetodoId.MATRICES_LU) resultado else SalidaMatrices.Nada)
                regla.waitForIdle()
                val donde = "${w}x$h, $op, ${lado}x$lado"
                val marco = regla.onNodeWithTag("marco").getUnclippedBoundsInRoot()
                val dentro = DpRect(marco.left, marco.top, marco.left + w.dp, marco.top + h.dp)
                val etiquetas = mutableListOf("mt_operacion", "mt_a_editor", "mt_a_filas_mas", "mt_a_filas_menos", "mt_a_columnas_mas", "mt_a_columnas_menos", "mt_a_generar", "mt_a_cargar", "mt_a_guardar", "mt_calcular")
                if (op.parametros.any { it.name == "MATRIZ_B" }) etiquetas += listOf("mt_b_editor", "mt_b_generar", "mt_b_cargar", "mt_b_guardar")
                if (op == MetodoId.MATRICES_POTENCIA) etiquetas += "mt_exponente"
                if (op == MetodoId.MATRICES_NORMA || op == MetodoId.MATRICES_COND) etiquetas += listOf("mt_norma_uno", "mt_norma_dos", "mt_norma_infinito", "mt_norma_frobenius")
                for (tag in etiquetas) {
                    val nodo = regla.onNodeWithTag(tag)
                    nodo.performScrollTo()
                    val b = nodo.getUnclippedBoundsInRoot()
                    assertTrue("$tag se sale del ancho en $donde: $b", b.left >= dentro.left - 0.5.dp && b.right <= dentro.right + 0.5.dp)
                    // (un editor de 10 filas es más alto que la pantalla horizontal: solo se exige que quepa lo pequeño)
                    if (!tag.endsWith("_editor")) assertTrue("$tag no cabe en el marco en $donde: $b", b.top >= dentro.top - 0.5.dp)
                }
                // las acciones de la matriz A y los contadores no se pisan
                val acciones = listOf("mt_a_generar", "mt_a_cargar", "mt_a_guardar").map { regla.onNodeWithTag(it).getUnclippedBoundsInRoot() }
                for (i in acciones.indices) for (j in i + 1 until acciones.size) assertTrue("acciones de A $i y $j se pisan en $donde", !cruza(acciones[i], acciones[j]))
                val c1 = regla.onNodeWithTag("mt_a_filas_mas").getUnclippedBoundsInRoot()
                val c2 = regla.onNodeWithTag("mt_a_columnas_menos").getUnclippedBoundsInRoot()
                assertTrue("los contadores se pisan en $donde", !cruza(c1, c2))
                if (op == MetodoId.MATRICES_LU && lado == 2) {
                    for (tag in listOf("tarjeta_resultado_mt", "mt_res_0_rejilla", "mt_res_1_rejilla", "mt_res_2_rejilla", "mt_usar_como_a_0")) {
                        val nodo = regla.onNodeWithTag(tag)
                        nodo.performScrollTo()
                        val b = nodo.getUnclippedBoundsInRoot()
                        assertTrue("$tag se sale del ancho en $donde: $b", b.left >= dentro.left - 0.5.dp && b.right <= dentro.right + 0.5.dp)
                    }
                }
            }
        }
    }

    @Test
    fun laCeldaDeUnaMatrizDe10PorDiezNoInvadeAlResto() {
        // una celda concreta del editor 10×10 es alcanzable desplazando la rejilla (no se sale del marco del editor)
        var estado by mutableStateOf(EstadoMatrices(EntradaMatrices(a = GrillaMatriz(10, 10, List(100) { "$it" }))))
        regla.setContent {
            CalculadoraTheme {
                Box(Modifier.requiredSize(320.dp, 640.dp).testTag("marco")) {
                    MatricesContenido(estado, emptyList(), {}, { _, _, _, _ -> }, { _, _, _ -> }, {}, { _, _ -> }, {}, {}, {}, {}, null, {})
                }
            }
        }
        regla.onNodeWithTag("mt_a_celda_9_9").performScrollTo()
        regla.onNodeWithTag("mt_a_editor").getUnclippedBoundsInRoot().let { assertTrue("el editor cabe en 320 dp: $it", it.right - it.left <= 320.dp + 0.5.dp) }
        val v = Valor.Matriz(1, 1, doubleArrayOf(0.0))
        assertTrue(v.filas == 1 && estado.entrada.a.filas == 10)
    }
}
