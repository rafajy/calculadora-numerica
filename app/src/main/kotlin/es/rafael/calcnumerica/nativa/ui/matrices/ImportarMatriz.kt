package es.rafael.calcnumerica.nativa.ui.matrices

import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.csv.CsvLector
import es.rafael.calcnumerica.core.csv.MatrixMarket
import es.rafael.calcnumerica.core.csv.MatrizCsv
import es.rafael.calcnumerica.core.csv.OpcionesCsv
import es.rafael.calcnumerica.core.csv.ResultadoCsv
import es.rafael.calcnumerica.core.csv.SimetriaMM
import es.rafael.calcnumerica.core.sparse.Csr

/** El tipo de archivo de una matriz: un CSV numérico o un Matrix Market (`.mtx`), que se reconoce por su primera línea. */
enum class FormatoArchivoMatriz { CSV, MATRIX_MARKET }

/** La simetría que se enseña en la vista previa: la declarada en un `.mtx` o, si no, la comprobada (exacta). */
enum class SimetriaVista { GENERAL, SIMETRICA, ANTISIMETRICA }

/** Lo que se ve antes de importar (fase 21B): tamaño, no nulos, simetría y la esquina superior izquierda. */
data class VistaPreviaMatriz(val formato: FormatoArchivoMatriz, val filas: Int, val columnas: Int, val nnz: Long, val simetria: SimetriaVista, val primeras: List<List<Double>>)

/** Una matriz leída de un archivo: densa (Matrices y Sistemas) o en CSR (Álgebra dispersa), con su vista previa. */
sealed interface MatrizLeida {
    val vista: VistaPreviaMatriz

    class Densa(val matriz: Valor.Matriz, override val vista: VistaPreviaMatriz) : MatrizLeida
    class Dispersa(val csr: Csr, override val vista: VistaPreviaMatriz) : MatrizLeida
}

/**
 * Leer una matriz de un archivo de texto (fase 21B): CSV numérico (separador, decimal y cabecera de la 2C) o Matrix Market. Para Matrices y
 * Sistemas, una densa de hasta 200×200; para Álgebra dispersa, directamente CSR (un `.mtx` no pasa por la densa) de hasta 10⁶ entradas.
 */
object ImportarMatriz {
    /** Filas y columnas de la vista previa. */
    const val FILAS_VISTA = 5
    const val COLUMNAS_VISTA = 6

    fun formato(texto: String): FormatoArchivoMatriz = if (MatrixMarket.esMatrixMarket(texto)) FormatoArchivoMatriz.MATRIX_MARKET else FormatoArchivoMatriz.CSV

    /** Las opciones de CSV que se adivinan (solo cuentan si el formato es CSV). */
    fun opcionesDetectadas(texto: String): OpcionesCsv = CsvLector.detectar(texto)

    fun densa(texto: String, opciones: OpcionesCsv): ResultadoCsv<MatrizLeida.Densa> {
        val f = formato(texto)
        val r = if (f == FormatoArchivoMatriz.MATRIX_MARKET) MatrixMarket.leerDensa(texto) else MatrizCsv.leer(texto, opciones)
        return when (r) {
            is ResultadoCsv.Fallo -> r
            is ResultadoCsv.Ok -> ResultadoCsv.Ok(MatrizLeida.Densa(r.valor, vista(r.valor, f, declarada(texto, f))))
        }
    }

    fun dispersa(texto: String, opciones: OpcionesCsv, ctx: ContextoCalculo = ContextoLimitado(Limites.Predeterminados)): ResultadoCsv<MatrizLeida.Dispersa> {
        val f = formato(texto)
        if (f == FormatoArchivoMatriz.MATRIX_MARKET) {
            return when (val r = MatrixMarket.leer(texto, ctx = ctx)) {
                is ResultadoCsv.Fallo -> r
                is ResultadoCsv.Ok -> ResultadoCsv.Ok(MatrizLeida.Dispersa(r.valor.csr, vista(r.valor.csr, f, declarada(r.valor.cabecera.simetria))))
            }
        }
        return when (val r = MatrizCsv.leer(texto, opciones)) {
            is ResultadoCsv.Fallo -> r
            is ResultadoCsv.Ok -> Csr.deDensa(r.valor).let { ResultadoCsv.Ok(MatrizLeida.Dispersa(it, vista(it, f, null))) }
        }
    }

    private fun declarada(s: SimetriaMM): SimetriaVista? = when (s) {
        SimetriaMM.GENERAL -> null
        SimetriaMM.SIMETRICA -> SimetriaVista.SIMETRICA
        SimetriaMM.ANTISIMETRICA -> SimetriaVista.ANTISIMETRICA
    }

    private fun declarada(texto: String, f: FormatoArchivoMatriz): SimetriaVista? =
        if (f != FormatoArchivoMatriz.MATRIX_MARKET) null else (MatrixMarket.cabecera(texto) as? ResultadoCsv.Ok)?.valor?.simetria?.let(::declarada)

    fun vista(m: Valor.Matriz, f: FormatoArchivoMatriz, declarada: SimetriaVista?): VistaPreviaMatriz {
        var nnz = 0L
        for (i in 0 until m.filas) for (j in 0 until m.columnas) if (m[i, j] != 0.0) nnz++
        val simetria = declarada ?: simetriaExacta(m.filas, m.columnas) { i, j -> m[i, j] }
        return VistaPreviaMatriz(f, m.filas, m.columnas, nnz, simetria, esquina(m.filas, m.columnas) { i, j -> m[i, j] })
    }

    fun vista(a: Csr, f: FormatoArchivoMatriz, declarada: SimetriaVista?): VistaPreviaMatriz {
        val simetria = declarada ?: when {
            a.esSimetrica(0.0) -> SimetriaVista.SIMETRICA
            a.filas == a.columnas && esAntisimetrica(a) -> SimetriaVista.ANTISIMETRICA
            else -> SimetriaVista.GENERAL
        }
        return VistaPreviaMatriz(f, a.filas, a.columnas, a.nnz.toLong(), simetria, esquina(a.filas, a.columnas) { i, j -> a[i, j] })
    }

    private fun esquina(filas: Int, columnas: Int, a: (Int, Int) -> Double): List<List<Double>> =
        List(minOf(FILAS_VISTA, filas)) { i -> List(minOf(COLUMNAS_VISTA, columnas)) { j -> a(i, j) } }

    private fun simetriaExacta(filas: Int, columnas: Int, a: (Int, Int) -> Double): SimetriaVista {
        if (filas != columnas) return SimetriaVista.GENERAL
        var sim = true
        var anti = true
        for (i in 0 until filas) for (j in 0..i) {
            val x = a(i, j)
            val y = a(j, i)
            if (x != y) sim = false
            if (x != -y || (i == j && x != 0.0)) anti = false
            if (!sim && !anti) return SimetriaVista.GENERAL
        }
        return if (sim) SimetriaVista.SIMETRICA else SimetriaVista.ANTISIMETRICA
    }

    private fun esAntisimetrica(a: Csr): Boolean {
        for (i in 0 until a.filas) for (p in a.ptrFila[i] until a.ptrFila[i + 1]) {
            val j = a.colInd[p]
            if (a.valores[p] != -a[j, i]) return false
        }
        return a.nnz > 0
    }
}
