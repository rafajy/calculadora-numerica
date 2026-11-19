package es.rafael.calcnumerica.nativa.ui

import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.csv.CsvLector
import es.rafael.calcnumerica.core.csv.ResultadoCsv
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.expr.Interprete
import es.rafael.calcnumerica.nativa.ui.raices.Motivo

/**
 * Una lista de números escrita en un formulario (fases 17B y 17C): `1, -3, 2`, `[1, -3, 2]`, `1 -3 2`, `1; -3; 2`, expresiones (`sqrt(2), pi`) o el
 * nombre de una variable (un vector, una matriz de una fila o columna, o una tabla, de la que se toma la primera columna: la de un CSV importado). Se
 * evalúa sin tocar `Ans` ni las definiciones.
 */
object LecturaDatos {
    private val NOMBRE = Regex("[A-Za-z_][A-Za-z0-9_]*")

    /** `1, -3, 2` → `[1, -3, 2]`; un nombre o algo ya entre corchetes se evalúa tal cual. */
    private fun comoVector(texto: String): String {
        val t = texto.trim()
        if (t.startsWith("[") || NOMBRE.matches(t)) return t
        val partes = if (',' in t || ';' in t) t.split(',', ';') else t.split(Regex("\\s+"))
        return partes.map { it.trim() }.filter { it.isNotEmpty() }.joinToString(", ", "[", "]")
    }

    fun vector(texto: String, interprete: Interprete): Pair<DoubleArray?, Motivo?> {
        if (texto.isBlank()) return null to Motivo.Falta
        return when (val r = interprete.evaluar(comoVector(texto))) {
            is Resultado.Fallo -> null to Motivo.Texto(r.error.mensaje)
            is Resultado.Exito -> when (val v = r.valor) {
                is Valor.Vector -> DoubleArray(v.tamano) { v[it] } to null
                is Valor.Escalar -> doubleArrayOf(v.valor) to null
                is Valor.Matriz -> if (v.filas == 1 || v.columnas == 1) v.aArray() to null else null to Motivo.Texto("debe ser una lista de números, no una matriz ${v.filas}×${v.columnas}")
                is Valor.Tabla -> if (v.numFilas == 0) null to Motivo.Texto("la tabla está vacía") else DoubleArray(v.numFilas) { v[it, 0] } to null
                else -> null to Motivo.Texto("debe ser una lista de números reales")
            }
        }
    }

    /**
     * Una tabla de datos (fase 21J): el nombre de una variable (una tabla, p. ej. un CSV importado, o una matriz, cuyas columnas se llaman c1, c2…)
     * o el texto de un CSV escrito en el campo, una fila por línea (separador y decimal se detectan; con solo espacios entre los números también
     * vale; una primera fila con texto es la cabecera).
     */
    fun tabla(texto: String, interprete: Interprete): Pair<Valor.Tabla?, Motivo?> {
        val t = texto.trim()
        if (t.isEmpty()) return null to Motivo.Falta
        if (NOMBRE.matches(t)) {
            return when (val r = interprete.evaluar(t)) {
                is Resultado.Fallo -> null to Motivo.Texto(r.error.mensaje)
                is Resultado.Exito -> when (val v = r.valor) {
                    is Valor.Tabla -> if (v.numFilas == 0) null to Motivo.Texto("la tabla está vacía") else v to null
                    is Valor.Matriz -> Valor.Tabla(List(v.columnas) { "c${it + 1}" }, List(v.filas) { i -> DoubleArray(v.columnas) { j -> v[i, j] } }) to null
                    else -> null to Motivo.Texto("«$t» no es una tabla ni una matriz")
                }
            }
        }
        val lineas = t.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val conSeparador = lineas.any { l -> l.any { it == ';' || it == ',' || it == '\t' || it == '|' } }
        val csv = if (conSeparador) lineas.joinToString("\n") else lineas.joinToString("\n") { it.split(Regex("\\s+")).joinToString(";") }
        return when (val r = CsvLector.leer(csv)) {
            is ResultadoCsv.Ok -> r.valor to null
            is ResultadoCsv.Fallo -> null to Motivo.Texto(r.error.mensaje)
        }
    }
}
