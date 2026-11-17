package es.rafael.calcnumerica.nativa.ui.matrices

import es.rafael.calcnumerica.core.csv.OpcionesCsv
import es.rafael.calcnumerica.core.csv.ResultadoCsv
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** Fase 21B: leer una matriz de un archivo (CSV o Matrix Market) con su vista previa. */
class ImportarMatrizTest {
    private fun <T> ok(r: ResultadoCsv<T>): T = assertIs<ResultadoCsv.Ok<T>>(r, (r as? ResultadoCsv.Fallo)?.error?.mensaje).valor

    @Test
    fun `un CSV de 12 por 12 con coma decimal da la matriz, sus no nulos, su simetria y la esquina de 5 por 6`() {
        val texto = (0 until 12).joinToString("\r\n") { i -> (0 until 12).joinToString(";") { j -> if (i == j) "2,5" else if (kotlin.math.abs(i - j) == 1) "-1" else "0" } }
        val opciones = ImportarMatriz.opcionesDetectadas(texto)
        assertEquals(';', opciones.separador)
        assertEquals(',', opciones.decimal)
        val d = ok(ImportarMatriz.densa(texto, opciones))
        assertEquals(FormatoArchivoMatriz.CSV, d.vista.formato)
        assertEquals(12 to 12, d.vista.filas to d.vista.columnas)
        assertEquals(12L + 22L, d.vista.nnz)
        assertEquals(SimetriaVista.SIMETRICA, d.vista.simetria)
        assertEquals(5, d.vista.primeras.size)
        assertEquals(listOf(2.5, -1.0, 0.0, 0.0, 0.0, 0.0), d.vista.primeras[0])
        assertEquals(2.5, d.matriz[11, 11], 0.0)
        // la misma, como dispersa
        val s = ok(ImportarMatriz.dispersa(texto, opciones))
        assertEquals(34, s.csr.nnz)
    }

    @Test
    fun `un mtx se reconoce solo y da la simetria declarada, tambien como densa`() {
        val texto = "%%MatrixMarket matrix coordinate real skew-symmetric\n3 3 2\n2 1 5\n3 1 -1\n"
        assertEquals(FormatoArchivoMatriz.MATRIX_MARKET, ImportarMatriz.formato(texto))
        val s = ok(ImportarMatriz.dispersa(texto, OpcionesCsv()))
        assertEquals(SimetriaVista.ANTISIMETRICA, s.vista.simetria)
        assertEquals(4L, s.vista.nnz)
        val d = ok(ImportarMatriz.densa(texto, OpcionesCsv()))
        assertEquals(-5.0, d.matriz[0, 1], 0.0)
        assertEquals(SimetriaVista.ANTISIMETRICA, d.vista.simetria)
        // una general no simétrica
        assertEquals(SimetriaVista.GENERAL, ok(ImportarMatriz.densa("1;2\n3;4\n", OpcionesCsv(';', ',', false))).vista.simetria)
    }

    @Test
    fun `los errores del archivo llegan con su linea y el tamano se limita segun el destino`() {
        val malo = assertIs<ResultadoCsv.Fallo>(ImportarMatriz.dispersa("%%MatrixMarket matrix coordinate real general\n2 2 1\n3 1 1\n", OpcionesCsv()))
        assertTrue(malo.error.mensaje.startsWith("línea 3"), malo.error.mensaje)
        val grande = "%%MatrixMarket matrix coordinate real general\n300 300 1\n1 1 1\n"
        assertIs<ResultadoCsv.Fallo>(ImportarMatriz.densa(grande, OpcionesCsv()), "300×300 no es una densa de Matrices")
        assertEquals(300, ok(ImportarMatriz.dispersa(grande, OpcionesCsv())).csr.filas)
    }
}
