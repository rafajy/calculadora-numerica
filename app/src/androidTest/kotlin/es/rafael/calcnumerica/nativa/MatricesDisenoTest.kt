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
import es.rafael.calcnumerica.core.linalg.CompararDescomposiciones
import es.rafael.calcnumerica.core.linalg.Estadisticas
import es.rafael.calcnumerica.core.linalg.Generadores
import es.rafael.calcnumerica.core.linalg.LU
import es.rafael.calcnumerica.nativa.ui.matrices.EntradaMatrices
import es.rafael.calcnumerica.nativa.ui.matrices.EstadoMatrices
import es.rafael.calcnumerica.nativa.ui.matrices.GrillaMatriz
import es.rafael.calcnumerica.nativa.ui.matrices.MatricesContenido
import es.rafael.calcnumerica.nativa.ui.matrices.METODOS_ALGEBRA_MAS_PUBLICOS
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
        var operaciones by mutableStateOf(METODOS_MATRICES_PUBLICOS)
        regla.setContent {
            val ventana = LocalWindowInfo.current.containerSize
            val actual = LocalDensity.current
            val densidad = minOf(ventana.width / ancho.toFloat(), ventana.height / alto.toFloat())
            CompositionLocalProvider(LocalDensity provides Density(densidad, actual.fontScale)) {
                CalculadoraTheme {
                    Box(Modifier.requiredSize(ancho.dp, alto.dp).consumeWindowInsets(WindowInsets.systemBars).testTag("marco")) {
                        MatricesContenido(estado, emptyList(), {}, { _, _, _, _ -> }, { _, _, _ -> }, {}, { _, _ -> }, {}, {}, {}, {}, null, {}, operaciones = operaciones)
                    }
                }
            }
        }
        val lu = LU.factorizar(Generadores.spd(4, 7L)) as Resultado.Exito<ConSalidas>
        val resultado = SalidaMatrices.Terminada(MetodoId.MATRICES_LU, lu, 3)
        val grande = GrillaMatriz(10, 10, List(100) { "${it + 1}.5" })
        val spd = Generadores.spd(4, 3L)
        val estadisticas = Estadisticas.de(Generadores.tridiagonal(8, -1.0, 2.0, -1.0), MetodoId.MATRICES_MAPA_CALOR) as Resultado.Exito<ConSalidas>
        val patron = Estadisticas.de(Generadores.tridiagonal(8, -1.0, 2.0, -1.0), MetodoId.MATRICES_PATRON) as Resultado.Exito<ConSalidas>
        val comparacion = CompararDescomposiciones.de(spd) as Resultado.Exito<ConSalidas>
        val tridiagonal = Generadores.tridiagonal(8, -1.0, 2.0, -1.0)
        for ((w, h) in listOf(320 to 640, 360 to 780, 640 to 360)) {
            for ((lista, op) in METODOS_MATRICES_PUBLICOS.map { METODOS_MATRICES_PUBLICOS to it } + METODOS_ALGEBRA_MAS_PUBLICOS.map { METODOS_ALGEBRA_MAS_PUBLICOS to it }) for (lado in listOf(2, 10)) {
                ancho = w
                alto = h
                operaciones = lista
                val vector = op.parametros.any { it.name == "VECTOR_B" }
                val g = if (lado == 10) grande else GrillaMatriz(2, 2, listOf("1", "2", "3", "4"))
                val b = if (vector) GrillaMatriz(g.filas, 1, List(g.filas) { "1" }) else g
                val salida = when {
                    op == MetodoId.MATRICES_LU && lado == 2 -> resultado
                    op == MetodoId.MATRICES_MAPA_CALOR && lado == 2 -> SalidaMatrices.Terminada(op, estadisticas, 2, tridiagonal)
                    op == MetodoId.MATRICES_PATRON && lado == 2 -> SalidaMatrices.Terminada(op, patron, 2, tridiagonal)
                    op == MetodoId.MATRICES_COMPARAR && lado == 2 -> SalidaMatrices.Terminada(op, comparacion, 2, spd)
                    else -> SalidaMatrices.Nada
                }
                estado = EstadoMatrices(EntradaMatrices(operacion = op, a = g, b = b), salida)
                regla.waitForIdle()
                val donde = "${w}x$h, $op, ${lado}x$lado"
                val marco = regla.onNodeWithTag("marco").getUnclippedBoundsInRoot()
                val dentro = DpRect(marco.left, marco.top, marco.left + w.dp, marco.top + h.dp)
                val etiquetas = mutableListOf("mt_operacion", "mt_a_editor", "mt_a_filas_mas", "mt_a_filas_menos", "mt_a_columnas_mas", "mt_a_columnas_menos", "mt_a_generar", "mt_a_cargar", "mt_a_guardar", "mt_calcular")
                if (op.parametros.any { it.name == "MATRIZ_B" || it.name == "VECTOR_B" }) etiquetas += listOf("mt_b_editor", "mt_b_generar", "mt_b_cargar", "mt_b_guardar")
                if (op.parametros.any { it.name == "PERTURBACION" }) etiquetas += listOf("mt_epsilon", "mt_semilla")
                if (op.parametros.any { it.name == "VARIABLE_FUENTE" }) etiquetas += "mt_variable_fuente"
                if (op == MetodoId.MATRICES_POTENCIA) etiquetas += "mt_exponente"
                if (op == MetodoId.MATRICES_NORMA || op == MetodoId.MATRICES_COND) etiquetas += listOf("mt_norma_uno", "mt_norma_dos", "mt_norma_infinito", "mt_norma_frobenius")
                for (tag in etiquetas) {
                    val nodo = regla.enFormulario(tag)
                    nodo.performScrollTo()
                    val b = nodo.getUnclippedBoundsInRoot()
                    assertTrue("$tag se sale del ancho en $donde: $b", b.left >= dentro.left - 0.5.dp && b.right <= dentro.right + 0.5.dp)
                    // (un editor de 10 filas es más alto que la pantalla horizontal: solo se exige que quepa lo pequeño)
                    if (!tag.endsWith("_editor")) assertTrue("$tag no cabe en el marco en $donde: $b", masAltoQueElMarco(b, dentro) || b.top >= dentro.top - 0.5.dp)
                }
                // las acciones de la matriz A y los contadores no se pisan
                val acciones = listOf("mt_a_generar", "mt_a_cargar", "mt_a_guardar").map { regla.enFormulario(it).getUnclippedBoundsInRoot() }
                for (i in acciones.indices) for (j in i + 1 until acciones.size) assertTrue("acciones de A $i y $j se pisan en $donde", !cruza(acciones[i], acciones[j]))
                val c1 = regla.onNodeWithTag("mt_a_filas_mas").getUnclippedBoundsInRoot()
                val c2 = regla.onNodeWithTag("mt_a_columnas_menos").getUnclippedBoundsInRoot()
                assertTrue("los contadores se pisan en $donde", !cruza(c1, c2))
                val visuales = when {
                    op == MetodoId.MATRICES_MAPA_CALOR && lado == 2 -> listOf("mt_mapa_lienzo", "mt_mapa_leyenda")
                    op == MetodoId.MATRICES_PATRON && lado == 2 -> listOf("mt_patron_lienzo", "mt_patron_leyenda")
                    op == MetodoId.MATRICES_COMPARAR && lado == 2 -> listOf("cmp_tabla")
                    else -> emptyList()
                }
                for (tag in visuales) {
                    val nodo = regla.enFormulario(tag)
                    nodo.performScrollTo()
                    val v = nodo.getUnclippedBoundsInRoot()
                    assertTrue("$tag se sale del ancho en $donde: $v", v.left >= dentro.left - 0.5.dp && v.right <= dentro.right + 0.5.dp && v.bottom - v.top > 10.dp)
                }
                if (op == MetodoId.MATRICES_LU && lado == 2) {
                    for (tag in listOf("tarjeta_resultado_mt", "mt_res_0_rejilla", "mt_res_1_rejilla", "mt_res_2_rejilla", "mt_usar_como_a_0")) {
                        val nodo = regla.enFormulario(tag)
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
        regla.enFormulario("mt_a_celda_9_9").performScrollTo()
        regla.onNodeWithTag("mt_a_editor").getUnclippedBoundsInRoot().let { assertTrue("el editor cabe en 320 dp: $it", it.right - it.left <= 320.dp + 0.5.dp) }
        val v = Valor.Matriz(1, 1, doubleArrayOf(0.0))
        assertTrue(v.filas == 1 && estado.entrada.a.filas == 10)
    }
}
