package es.rafael.calcnumerica.nativa.informes

import java.lang.Math
import es.rafael.calcnumerica.core.csv.CsvEscritor
import es.rafael.calcnumerica.core.csv.OpcionesCsv
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.core.plot.PlotScene

/** Una tabla del resultado con celdas de texto o número (un `Double` se escribe a precisión completa en el CSV). */
class TablaResumen(val titulo: String, val columnas: List<String>, val filas: List<List<Any?>>, val columnasCsv: List<String> = columnas) {
    /** La tabla como CSV, con las opciones elegidas en el diálogo de exportar ([columnasCsv]: la cabecera, si debe ser otra que la de pantalla). */
    fun csv(opciones: OpcionesCsv, bom: Boolean): String = CsvEscritor.escribirCeldas(columnasCsv, filas, opciones, bom)

    /** Las celdas como texto (para el informe y Markdown); los enteros exactos sin «.0». */
    fun celdas(): List<List<String>> = filas.map { f -> f.map(::celda) }

    private fun celda(c: Any?): String = when (c) {
        null -> ""
        is Double -> if (c == Math.rint(c) && Math.abs(c) < 1e15) c.toLong().toString() else c.toString()
        else -> c.toString()
    }
}

/**
 * rft 3 (2026-12-05): el resultado de un módulo que lo dibuja a mano (Enteros, Coma flotante, Finanzas, Exacta, Química, Aplicaciones de la
 * integral, Gráficos), como datos: de aquí salen «Copiar» (LaTeX o Markdown), el «Informe PDF» y «Exportar CSV», las mismas acciones que en los
 * módulos con el armazón común. [titulo] es el nombre del módulo; [datos], lo que se escribió; [lineas], el resultado en pares «nombre: valor».
 */
class ResumenResultado(
    val titulo: String,
    val datos: List<Pair<String, String>> = emptyList(),
    val lineas: List<Pair<String, String>>,
    val tablas: List<TablaResumen> = emptyList(),
    val graficas: List<Pair<String, PlotScene>> = emptyList(),
) {
    /** En Markdown: «**nombre**: valor» por línea, los datos debajo y cada tabla como tabla de Markdown. */
    fun markdown(): String = buildString {
        for ((n, v) in lineas) append("**").append(n).append("**: ").append(v).append('\n')
        if (datos.isNotEmpty()) {
            append('\n')
            for ((n, v) in datos) append("**").append(n).append("**: ").append(v).append('\n')
        }
        for (t in tablas) {
            append('\n').append("**").append(t.titulo).append("**\n\n")
            append("| ").append(t.columnas.joinToString(" | ")).append(" |\n")
            append("|").append(t.columnas.joinToString("|") { "---" }).append("|\n")
            for (f in t.celdas()) append("| ").append(f.joinToString(" | ")).append(" |\n")
        }
    }.trimEnd()

    /** En LaTeX: una tabla de dos columnas (nombre y valor) en modo texto, con los caracteres especiales escapados. */
    fun latex(): String = buildString {
        append("\\begin{array}{ll}\n")
        append(lineas.joinToString(" \\\\\n") { (n, v) -> "\\text{${escapar(n)}} & \\text{${escapar(v)}}" })
        append("\n\\end{array}")
    }

    /** El informe PDF: datos del problema, el resultado, las tablas y las gráficas. */
    fun modelo(t: TextosInforme, fecha: String): ModeloInforme {
        val bloques = ArrayList<BloqueInforme>()
        if (datos.isNotEmpty()) {
            bloques += BloqueInforme.Seccion(t.texto(R.string.inf_datos))
            bloques += BloqueInforme.Datos(datos)
        }
        bloques += BloqueInforme.Seccion(t.texto(R.string.inf_resultado))
        bloques += BloqueInforme.Datos(lineas)
        for (tabla in tablas) bloques += BloqueInforme.Tabla(tabla.columnas, tabla.celdas(), tabla.titulo)
        for ((nombre, escena) in graficas) bloques += BloqueInforme.Grafico(escena, nombre)
        return ModeloInforme(
            titulo, fecha, t.texto(R.string.inf_pie, fecha), bloques,
            paginaDe = { a, b -> t.texto(R.string.inf_pagina, a, b) },
            continua = { if (it.isEmpty()) t.texto(R.string.inf_continua_sin_titulo) else t.texto(R.string.inf_continua, it) },
            columnasDe = { a, b, n -> t.texto(R.string.inf_columnas, a, b, n) },
        )
    }

    private companion object {
        val ESPECIALES = mapOf('\\' to "\\textbackslash{}", '%' to "\\%", '&' to "\\&", '_' to "\\_", '#' to "\\#", '$' to "\\$", '{' to "\\{", '}' to "\\}")

        fun escapar(s: String): String = buildString { for (c in s) append(ESPECIALES[c] ?: c) }
    }
}

/**
 * Las frases del resultado tal como salen en pantalla («Cuota: 512,30 €») como pares «nombre: valor» para [ResumenResultado]; una frase sin
 * «: » va con [nombre] (el título de la sección).
 */
fun paresDeFrases(frases: List<String>, nombre: String): List<Pair<String, String>> =
    frases.map { l -> if (": " in l) l.substringBefore(": ") to l.substringAfter(": ") else nombre to l }
