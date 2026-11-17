package es.rafael.calcnumerica.core.csv

import es.rafael.calcnumerica.core.common.Valor

/**
 * Una matriz densa como CSV numérico (fase 21B): una fila del archivo por fila de la matriz, con las opciones de la 2C (separador, coma o
 * punto decimal, cabecera opcional, BOM). Los números se escriben con la representación más corta que recupera el mismo `double` (como
 * mucho 17 cifras significativas), así que escribir y volver a leer da la matriz bit a bit, −0 incluido.
 *
 * El tamaño se comprueba ANTES de interpretar las celdas (R8): se cuentan las líneas y los campos de la primera, que no cuesta memoria.
 */
object MatrizCsv {
    /** El lado máximo de una matriz densa importada en Matrices y Sistemas. */
    const val MAX_LADO = 200

    /** Las celdas como mucho (200 × 200). */
    const val MAX_CELDAS = MAX_LADO * MAX_LADO

    /** Lee [texto] como una matriz; [opciones] por omisión las que se detectan. Un error lleva su fila y columna (contando la cabecera). */
    fun leer(texto: String, opciones: OpcionesCsv = CsvLector.detectar(texto), maxCeldas: Int = MAX_CELDAS, maxLado: Int = MAX_LADO): ResultadoCsv<Valor.Matriz> {
        tamanoExcesivo(texto, opciones, maxCeldas, maxLado)?.let { return ResultadoCsv.Fallo(it) }
        val tabla = when (val r = CsvLector.leer(texto, opciones)) {
            is ResultadoCsv.Fallo -> return r
            is ResultadoCsv.Ok -> r.valor
        }
        val f = tabla.numFilas
        val c = tabla.columnas.size
        return ResultadoCsv.Ok(Valor.Matriz(f, c, DoubleArray(f * c) { tabla[it / c, it % c] }))
    }

    /** La matriz como CSV, sin cabecera por omisión (con [OpcionesCsv.cabecera], las columnas se llaman c1, c2…); fin de línea `\r\n`. */
    fun escribir(m: Valor.Matriz, opciones: OpcionesCsv = OpcionesCsv(cabecera = false), bom: Boolean = false): String {
        val sb = StringBuilder()
        if (bom) sb.append(Char(0xFEFF))
        val sep = opciones.separador
        if (opciones.cabecera) {
            for (j in 0 until m.columnas) { if (j > 0) sb.append(sep); sb.append('c').append(j + 1) }
            sb.append("\r\n")
        }
        for (i in 0 until m.filas) {
            for (j in 0 until m.columnas) { if (j > 0) sb.append(sep); sb.append(numero(m[i, j], opciones.decimal)) }
            sb.append("\r\n")
        }
        return sb.toString()
    }

    /** Un número a precisión completa: entero sin decimales (y −0 como «-0»), si no la representación más corta que lo recupera. */
    fun numero(x: Double, decimal: Char): String =
        if (x == 0.0 && 1.0 / x < 0.0) "-0" else CsvEscritor.numero(x, decimal)

    /** El error de tamaño si el archivo tiene más filas, columnas o celdas de las admitidas; `null` si cabe. Sin separar los campos. */
    private fun tamanoExcesivo(texto: String, opciones: OpcionesCsv, maxCeldas: Int, maxLado: Int): ErrorCsv? {
        var filas = 0L
        var columnas = 0L
        for (linea in texto.lineSequence()) {
            if (linea.isBlank() || (linea.length == 1 && linea[0].code == 0xFEFF)) continue
            if (filas == 0L) columnas = contarCampos(linea, opciones.separador)
            filas++
        }
        if (opciones.cabecera && filas > 0) filas--
        if (filas > maxLado || columnas > maxLado || filas * columnas > maxCeldas) {
            return ErrorCsv(
                "la matriz tiene $filas filas y $columnas columnas (${filas * columnas} celdas): el límite es $maxLado×$maxLado " +
                    "y $maxCeldas celdas. Para matrices dispersas mayores usa Álgebra dispersa con un archivo Matrix Market (.mtx)",
            )
        }
        return null
    }

    private fun contarCampos(linea: String, separador: Char): Long {
        var dentro = false
        var k = 1L
        for (ch in linea) if (ch == '"') dentro = !dentro else if (ch == separador && !dentro) k++
        return k
    }
}
