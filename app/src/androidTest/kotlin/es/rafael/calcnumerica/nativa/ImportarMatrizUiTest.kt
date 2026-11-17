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
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.csv.MatrixMarket
import es.rafael.calcnumerica.core.csv.SimetriaMM
import es.rafael.calcnumerica.core.sparse.Dispersas
import es.rafael.calcnumerica.nativa.ui.dispersos.DispersosContenido
import es.rafael.calcnumerica.nativa.ui.dispersos.EntradaDispersa
import es.rafael.calcnumerica.nativa.ui.dispersos.EstadoDispersos
import es.rafael.calcnumerica.nativa.ui.dispersos.ArchivoDisperso
import es.rafael.calcnumerica.nativa.ui.dispersos.TipoEntradaDispersa
import es.rafael.calcnumerica.nativa.ui.matrices.DialogoImportarMatriz
import es.rafael.calcnumerica.nativa.ui.matrices.EntradaMatrices
import es.rafael.calcnumerica.nativa.ui.matrices.EstadoMatrices
import es.rafael.calcnumerica.nativa.ui.matrices.FormatoArchivoMatriz
import es.rafael.calcnumerica.nativa.ui.matrices.GrillaMatriz
import es.rafael.calcnumerica.nativa.ui.matrices.ImportarMatriz
import es.rafael.calcnumerica.nativa.ui.matrices.MatricesContenido
import es.rafael.calcnumerica.nativa.ui.matrices.MatrizLeida
import es.rafael.calcnumerica.nativa.ui.theme.CalculadoraTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Fase 21B: el diálogo de importar una matriz (vista previa, errores) y la matriz grande en modo lectura, en tres tamaños. */
@RunWith(AndroidJUnit4::class)
class ImportarMatrizUiTest {
    @get:Rule
    val regla = createComposeRule()

    private fun existe(etiqueta: String) = regla.onAllNodesWithTag(etiqueta).fetchSemanticsNodes().isNotEmpty()

    private fun cruza(a: DpRect, b: DpRect): Boolean {
        val t = 0.5.dp
        return a.left < b.right - t && b.left < a.right - t && a.top < b.bottom - t && b.top < a.bottom - t
    }

    @Test
    fun unMtxSimetricoSeVeConSuTamanoNoNulosYSimetriaYSeUsaComoDispersa() {
        val texto = MatrixMarket.escribir(Dispersas.poisson1D(48).csr!!, SimetriaMM.SIMETRICA)
        var aceptada: MatrizLeida? = null
        var cerrado = false
        regla.setContent {
            CalculadoraTheme {
                DialogoImportarMatriz(texto, dispersa = true, sugerencia = "", onAceptar = { m, _, fin -> aceptada = m; fin(null) }, onCerrar = { cerrado = true })
            }
        }
        regla.waitUntil(10_000) { existe("mi_resumen") }
        regla.onNodeWithTag("mi_formato").assertTextContains("Matrix Market", substring = true)
        regla.onNodeWithTag("mi_resumen").assertTextContains("48×48", substring = true).assertTextContains("142", substring = true)
        regla.onNodeWithTag("mi_simetria").assertTextContains("simétrica", substring = true)
        assertTrue("un .mtx no pide separador ni decimal", !existe("mi_sep_;"))
        assertTrue(!existe("mi_nombre"))
        regla.onNodeWithTag("mi_aceptar").assertIsEnabled().performClick()
        regla.waitForIdle()
        val d = aceptada as MatrizLeida.Dispersa
        assertEquals(142, d.csr.nnz)
        assertTrue(cerrado)
    }

    @Test
    fun unCsvMalFormadoSenalaSuFilaYNoSeAcepta() {
        regla.setContent {
            CalculadoraTheme {
                DialogoImportarMatriz("1;2\n3;4\n5\n", dispersa = false, sugerencia = "M", onAceptar = { _, _, _ -> }, onCerrar = {})
            }
        }
        regla.waitUntil(10_000) { existe("mi_error") }
        regla.onNodeWithTag("mi_error").assertTextContains("fila 3", substring = true)
        regla.onNodeWithTag("mi_aceptar").assertIsNotEnabled()
        assertTrue(existe("mi_nombre") && existe("mi_sep_;"))
    }

    @Test
    fun unaMatrizDe200SeVeEnModoLecturaYCabeEnTresTamanos() {
        val m = Valor.Matriz(200, 200, DoubleArray(40_000) { (it % 997) * 1.0e-3 + it / 200 })
        val grilla = GrillaMatriz.deValor(m, "Big")!!
        assertTrue(grilla.soloLectura)
        var ancho by mutableStateOf(320)
        var alto by mutableStateOf(640)
        regla.setContent {
            val ventana = LocalWindowInfo.current.containerSize
            val actual = LocalDensity.current
            val densidad = minOf(ventana.width / ancho.toFloat(), ventana.height / alto.toFloat())
            CompositionLocalProvider(LocalDensity provides Density(densidad, actual.fontScale)) {
                CalculadoraTheme {
                    Box(Modifier.requiredSize(ancho.dp, alto.dp).consumeWindowInsets(WindowInsets.systemBars).testTag("marco")) {
                        MatricesContenido(EstadoMatrices(EntradaMatrices(a = grilla)), emptyList(), {}, { _, _, _, _ -> }, { _, _, _ -> }, {}, { _, _ -> }, {}, {}, {}, {}, null, {})
                    }
                }
            }
        }
        for ((w, h) in listOf(320 to 640, 360 to 780, 640 to 360)) {
            ancho = w
            alto = h
            regla.waitForIdle()
            val donde = "${w}x$h"
            val marco = regla.onNodeWithTag("marco").getUnclippedBoundsInRoot()
            regla.onNodeWithTag("mt_a_solo_lectura").assertTextContains("Big", substring = true).assertTextContains("200×200", substring = true)
            assertTrue("sin contadores en modo lectura", !existe("mt_a_filas_mas"))
            for (tag in listOf("mt_a_lectura", "mt_a_generar", "mt_a_cargar", "mt_a_guardar", "mt_a_importar", "mt_a_exportar")) {
                regla.onNodeWithTag(tag).performScrollTo()
                val b = regla.onNodeWithTag(tag).getUnclippedBoundsInRoot()
                assertTrue("$tag se sale del ancho en $donde: $b", b.left >= marco.left - 0.5.dp && b.right <= marco.left + w.dp + 0.5.dp)
            }
            val lectura = regla.onNodeWithTag("mt_a_lectura").getUnclippedBoundsInRoot()
            assertTrue("la matriz se desplaza dentro de su caja, no alarga la página ($donde): $lectura", lectura.bottom - lectura.top <= 262.dp)
            val botones = listOf("mt_a_generar", "mt_a_cargar", "mt_a_guardar", "mt_a_importar", "mt_a_exportar").map { regla.onNodeWithTag(it).getUnclippedBoundsInRoot() }
            for (i in botones.indices) for (j in i + 1 until botones.size) assertTrue("los botones $i y $j se pisan en $donde", !cruza(botones[i], botones[j]))
            // la última fila se alcanza desplazando la lista
            regla.onNodeWithTag("mt_a_lectura").performScrollToIndex(199)
            assertTrue(existe("mt_a_lectura_fila_199"))
            regla.onNodeWithTag("mt_a_lectura").performScrollToIndex(0)
        }
    }

    @Test
    fun laEntradaArchivoDeAlgebraDispersaMuestraElArchivoYCabeEnTresTamanos() {
        val csr = Dispersas.poisson2D(30).csr!!
        val vista = ImportarMatriz.vista(csr, FormatoArchivoMatriz.MATRIX_MARKET, null)
        var ancho by mutableStateOf(320)
        var alto by mutableStateOf(640)
        var estado by mutableStateOf(EstadoDispersos(EntradaDispersa(tipoEntrada = TipoEntradaDispersa.ARCHIVO)))
        regla.setContent {
            val ventana = LocalWindowInfo.current.containerSize
            val actual = LocalDensity.current
            val densidad = minOf(ventana.width / ancho.toFloat(), ventana.height / alto.toFloat())
            CompositionLocalProvider(LocalDensity provides Density(densidad, actual.fontScale)) {
                CalculadoraTheme {
                    Box(Modifier.requiredSize(ancho.dp, alto.dp).consumeWindowInsets(WindowInsets.systemBars).testTag("marco")) {
                        DispersosContenido(estado, {}, {}, {}, {}, null, avisoArchivo = if (estado.archivo == null) null else "Prueba de aviso largo de un archivo que no se pudo leer bien")
                    }
                }
            }
        }
        regla.waitForIdle()
        assertTrue(existe("dp_archivo_ninguno") && existe("dp_archivo_elegir"))
        estado = EstadoDispersos(EntradaDispersa(tipoEntrada = TipoEntradaDispersa.ARCHIVO, nombreArchivo = "una_matriz_con_un_nombre_largo_de_archivo.mtx"), archivo = ArchivoDisperso("una_matriz_con_un_nombre_largo_de_archivo.mtx", csr, vista))
        for ((w, h) in listOf(320 to 640, 360 to 780, 640 to 360)) {
            ancho = w
            alto = h
            regla.waitForIdle()
            val donde = "${w}x$h"
            val marco = regla.onNodeWithTag("marco").getUnclippedBoundsInRoot()
            regla.onNodeWithTag("dp_archivo_resumen").assertTextContains("900×900", substring = true)
            regla.onNodeWithTag("dp_archivo_simetria").assertTextContains("simétrica", substring = true)
            for (tag in listOf("dp_archivo_nombre", "dp_archivo_resumen", "dp_archivo_simetria", "dp_archivo_elegir", "dp_exportar_mtx", "dp_aviso_archivo", "dp_calcular")) {
                regla.onNodeWithTag(tag).performScrollTo()
                val b = regla.onNodeWithTag(tag).getUnclippedBoundsInRoot()
                assertTrue("$tag se sale del ancho en $donde: $b", b.left >= marco.left - 0.5.dp && b.right <= marco.left + w.dp + 0.5.dp)
            }
            assertTrue(!cruza(regla.onNodeWithTag("dp_archivo_elegir").getUnclippedBoundsInRoot(), regla.onNodeWithTag("dp_exportar_mtx").getUnclippedBoundsInRoot()))
        }
    }
}
