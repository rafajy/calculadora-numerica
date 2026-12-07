package es.rafael.calcnumerica.core.csv

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.plataforma.textoDouble
import java.lang.Math
import es.rafael.calcnumerica.core.common.Traza
import es.rafael.calcnumerica.core.common.Valor

/** El BOM de UTF-8 (U+FEFF) que Excel pone al principio de un CSV. */
private val MARCA_BOM: Char = Char(0xFEFF)

/**
 * Cómo se lee o escribe un CSV (SPEC §15): [separador] de campos (`;` por defecto: con la coma decimal española la coma
 * no puede separar), [decimal] (`,` o `.`) y si la primera fila es la [cabecera] con los nombres de las columnas.
 */
data class OpcionesCsv(val separador: Char = ';', val decimal: Char = ',', val cabecera: Boolean = true) {
    init {
        require(separador != decimal) { "el separador de campos y el decimal no pueden ser el mismo carácter («$separador»)" }
        require(separador != '"' && separador != '\n' && separador != '\r') { "separador no válido" }
        require(decimal == ',' || decimal == '.') { "el decimal debe ser «,» o «.»" }
    }

    companion object {
        /** Los separadores de campo que se ofrecen y se detectan. */
        val SEPARADORES = listOf(';', ',', '\t', '|')
    }
}

/** Un fallo al leer un CSV, con su posición (filas y columnas desde 1, contando la cabecera). */
class ErrorCsv(val mensaje: String, val fila: Int? = null, val columna: Int? = null) {
    override fun toString() = mensaje
}

sealed interface ResultadoCsv<out T> {
    class Ok<out T>(val valor: T) : ResultadoCsv<T>
    class Fallo(val error: ErrorCsv) : ResultadoCsv<Nothing>
}

/** El CSV ya separado en campos, sin interpretar los números. */
class CsvCrudo(val filas: List<List<String>>) {
    val numFilas: Int get() = filas.size
}

/**
 * Lector de CSV (RFC 4180 con las costumbres de Excel en español): campos entre comillas (con `""` para una comilla y
 * separadores o saltos de línea dentro), final de línea `\n`, `\r\n` o `\r`, líneas en blanco ignoradas y BOM de UTF-8
 * (U+FEFF) al principio. Los números se leen con el decimal configurado; una celda vacía o no numérica es un error con
 * su fila y columna, nunca un NaN en silencio.
 */
object CsvLector {
    const val MAX_CELDAS = 2_000_000

    /** Separa en campos. Error si una comilla queda sin cerrar. */
    fun separar(texto: String, separador: Char): ResultadoCsv<CsvCrudo> {
        val filas = ArrayList<List<String>>()
        var fila = ArrayList<String>()
        val campo = StringBuilder()
        var entreComillas = false
        var campoConComillas = false
        var i = if (texto.startsWith(MARCA_BOM)) 1 else 0
        val n = texto.length
        var celdas = 0

        fun cerrarCampo() {
            fila.add(campo.toString())
            campo.setLength(0)
            campoConComillas = false
        }

        fun cerrarFila(): ErrorCsv? {
            cerrarCampo()
            val vacia = fila.size == 1 && fila[0].isBlank() // línea en blanco
            if (!vacia) {
                celdas += fila.size
                if (celdas > MAX_CELDAS) return ErrorCsv("el archivo tiene demasiadas celdas (más de $MAX_CELDAS)")
                filas.add(fila)
            }
            fila = ArrayList()
            return null
        }

        while (i < n) {
            val c = texto[i]
            when {
                entreComillas -> when {
                    c == '"' && i + 1 < n && texto[i + 1] == '"' -> {
                        campo.append('"')
                        i++
                    }
                    c == '"' -> entreComillas = false
                    else -> campo.append(c)
                }
                c == '"' && campo.isEmpty() && !campoConComillas -> {
                    entreComillas = true
                    campoConComillas = true
                }
                c == separador -> cerrarCampo()
                c == '\r' || c == '\n' -> {
                    if (c == '\r' && i + 1 < n && texto[i + 1] == '\n') i++
                    cerrarFila()?.let { return ResultadoCsv.Fallo(it) }
                }
                else -> campo.append(c)
            }
            i++
        }
        if (entreComillas) return ResultadoCsv.Fallo(ErrorCsv("hay unas comillas sin cerrar (la fila ${filas.size + 1} no termina)", filas.size + 1))
        if (campo.isNotEmpty() || fila.isNotEmpty() || campoConComillas) cerrarFila()?.let { return ResultadoCsv.Fallo(it) }
        return ResultadoCsv.Ok(CsvCrudo(filas))
    }

    /**
     * Adivina las opciones de un texto: el separador que más se repite y con el mismo número de veces en las primeras
     * filas (`;`, `,`, tabulador o `|`), el decimal (coma si los números tienen coma entre cifras y no hay punto) y si
     * la primera fila es una cabecera (tiene texto y las siguientes son todas numéricas).
     */
    fun detectar(texto: String): OpcionesCsv {
        val muestra = texto.removePrefix(MARCA_BOM.toString()).lineSequence().filter { it.isNotBlank() }.take(20).toList()
        // entre los separadores que aparecen las mismas veces en cada línea, el que deja más campos NUMÉRICOS (con «1,5;2,5» la coma también
        // es regular, pero parte los números; fase 21B), luego el que más se repite y, a igualdad, «;»
        val separador = OpcionesCsv.SEPARADORES.filter { s ->
            val cuentas = muestra.map { l -> contarFuera(l, s) }
            cuentas.isNotEmpty() && cuentas[0] > 0 && cuentas.all { it == cuentas[0] }
        }.maxWithOrNull(compareBy<Char>({ s -> fraccionNumerica(muestra, s) }, { s -> contarFuera(muestra[0], s) }, { s -> if (s == ';') 1 else 0 }))
            ?: ';'
        val separadas = (separar(texto, separador) as? ResultadoCsv.Ok)?.valor?.filas.orEmpty().take(20)
        val celdasDatos = separadas.flatten() // (una cabecera no tiene números con decimales, así que no estorba)
        val conComa = celdasDatos.count { REGEX_COMA_DECIMAL.matches(it.trim()) }
        val conPunto = celdasDatos.count { REGEX_PUNTO_DECIMAL.matches(it.trim()) }
        val decimal = if (separador == ',') '.' else if (conComa > 0 && conPunto == 0) ',' else if (conPunto > 0 && conComa == 0) '.' else ','
        val primera = separadas.firstOrNull()
        val cabecera = primera != null && primera.any { !esNumero(it, decimal) } &&
            (separadas.size < 2 || separadas.drop(1).all { f -> f.all { esNumero(it, decimal) } })
        return OpcionesCsv(separador, decimal, cabecera)
    }

    private val REGEX_COMA_DECIMAL = Regex("""[+-]?\d*,\d+([eE][+-]?\d+)?""")
    private val REGEX_PUNTO_DECIMAL = Regex("""[+-]?\d*\.\d+([eE][+-]?\d+)?""")
    private val REGEX_NUMERO = Regex("""[+-]?(\d+\.?\d*|\.\d+)([eE][+-]?\d+)?""")

    /** La fracción de campos de [muestra] (sin la primera línea, que puede ser la cabecera) que son números con punto o, si [s] no es la coma, con coma. */
    private fun fraccionNumerica(muestra: List<String>, s: Char): Double {
        val lineas = if (muestra.size > 1) muestra.drop(1) else muestra
        var total = 0
        var numericos = 0
        for (l in lineas) for (c in camposFuera(l, s)) {
            total++
            if (convertir(c, '.') != null || (s != ',' && convertir(c, ',') != null)) numericos++
        }
        return if (total == 0) 0.0 else numericos.toDouble() / total
    }

    private fun camposFuera(linea: String, s: Char): List<String> {
        val r = ArrayList<String>()
        val campo = StringBuilder()
        var dentro = false
        for (c in linea) {
            if (c == '"') dentro = !dentro else if (c == s && !dentro) { r.add(campo.toString()); campo.setLength(0) } else campo.append(c)
        }
        r.add(campo.toString())
        return r
    }

    private fun contarFuera(linea: String, s: Char): Int {
        var dentro = false
        var k = 0
        for (c in linea) {
            if (c == '"') dentro = !dentro else if (c == s && !dentro) k++
        }
        return k
    }

    private fun esNumero(campo: String, decimal: Char): Boolean = convertir(campo, decimal) != null

    /** `null` si [campo] no es un número finito con ese [decimal] (sin separador de miles, sin `NaN` ni infinitos). */
    fun convertir(campo: String, decimal: Char): Double? {
        val t = campo.trim()
        if (t.isEmpty()) return null
        val normal = if (decimal == ',') {
            if ('.' in t) return null
            t.replace(',', '.')
        } else {
            if (',' in t) return null
            t
        }
        if (!REGEX_NUMERO.matches(normal)) return null
        val v = normal.toDouble()
        return if (v.isFinite()) v else null
    }

    /** Lee el texto como tabla numérica: las columnas se llaman como la cabecera, o `c1, c2…` si no hay. */
    fun leer(texto: String, opciones: OpcionesCsv = detectar(texto)): ResultadoCsv<Valor.Tabla> {
        val crudo = when (val r = separar(texto, opciones.separador)) {
            is ResultadoCsv.Fallo -> return r
            is ResultadoCsv.Ok -> r.valor
        }
        if (crudo.filas.isEmpty()) return ResultadoCsv.Fallo(ErrorCsv("el archivo está vacío"))
        val anchura = crudo.filas[0].size
        val nombres = if (opciones.cabecera) crudo.filas[0].mapIndexed { j, s -> s.trim().ifEmpty { "c${j + 1}" } } else List(anchura) { "c${it + 1}" }
        val datos = if (opciones.cabecera) crudo.filas.drop(1) else crudo.filas
        if (datos.isEmpty()) return ResultadoCsv.Fallo(ErrorCsv("el archivo solo tiene la cabecera: faltan los datos"))
        val filas = ArrayList<DoubleArray>(datos.size)
        for ((k, f) in datos.withIndex()) {
            val numeroFila = k + 1 + if (opciones.cabecera) 1 else 0
            if (f.size != anchura) {
                return ResultadoCsv.Fallo(ErrorCsv("la fila $numeroFila tiene ${f.size} columnas y la primera tiene $anchura", numeroFila))
            }
            filas.add(
                DoubleArray(anchura) { j ->
                    convertir(f[j], opciones.decimal) ?: return ResultadoCsv.Fallo(
                        ErrorCsv(
                            if (f[j].isBlank()) "falta el dato en la fila $numeroFila, columna ${j + 1}" else "«${f[j].trim()}» no es un número (fila $numeroFila, columna ${j + 1}; decimal «${opciones.decimal}»)",
                            numeroFila, j + 1,
                        ),
                    )
                },
            )
        }
        return ResultadoCsv.Ok(Valor.Tabla(nombres, filas))
    }
}

/** Escritor de CSV: números a precisión completa (la representación más corta que recupera el mismo `double`). */
object CsvEscritor {
    fun numero(x: Double, decimal: Char): String {
        val t = if (x == Math.rint(x) && Math.abs(x) < 1e15) x.toLong().toString() else textoDouble(x)
        return if (decimal == ',') t.replace('.', ',') else t
    }

    private fun campo(texto: String, separador: Char): String =
        if (texto.any { it == separador || it == '"' || it == '\n' || it == '\r' }) "\"" + texto.replace("\"", "\"\"") + "\"" else texto

    /** [columnas] (si hay cabecera) y [filas]; fin de línea `\r\n`; con [bom] empieza por U+FEFF (Excel reconoce así el UTF-8). */
    fun escribir(columnas: List<String>?, filas: List<DoubleArray>, opciones: OpcionesCsv = OpcionesCsv(), bom: Boolean = false): String {
        val sb = StringBuilder()
        if (bom) sb.append(MARCA_BOM)
        if (opciones.cabecera && columnas != null) sb.append(columnas.joinToString(opciones.separador.toString()) { campo(it, opciones.separador) }).append("\r\n")
        for (f in filas) sb.append(f.joinToString(opciones.separador.toString()) { numero(it, opciones.decimal) }).append("\r\n")
        return sb.toString()
    }

    /**
     * Una tabla con celdas de texto y números (las de comparación: el nombre del método y sus cifras). Un `Double` se escribe a precisión
     * completa con el [OpcionesCsv.decimal] elegido; un número no finito o `null`, como campo vacío; lo demás, como texto entrecomillado
     * si hace falta.
     */
    fun escribirCeldas(columnas: List<String>?, filas: List<List<Any?>>, opciones: OpcionesCsv = OpcionesCsv(), bom: Boolean = false): String {
        val sb = StringBuilder()
        if (bom) sb.append(MARCA_BOM)
        val sep = opciones.separador.toString()
        if (opciones.cabecera && columnas != null) sb.append(columnas.joinToString(sep) { campo(it, opciones.separador) }).append("\r\n")
        for (f in filas) {
            sb.append(
                f.joinToString(sep) { c ->
                    when (c) {
                        null -> ""
                        is Double -> if (c.isFinite()) numero(c, opciones.decimal) else ""
                        is Int, is Long -> c.toString()
                        else -> campo(c.toString(), opciones.separador)
                    }
                },
            ).append("\r\n")
        }
        return sb.toString()
    }

    /** Una [Traza] (tabla de iteraciones, de convergencia, de sensibilidad…) como CSV; los NaN (sin dato) quedan vacíos. */
    fun deTraza(t: Traza, opciones: OpcionesCsv = OpcionesCsv(), bom: Boolean = false): String =
        escribirCeldas(t.columnas, t.filas.map { f -> f.map { it } }, opciones, bom)

    /** Un [Valor] tabular como CSV (tabla, vector, matriz o función tabulada); `null` si no es tabular. */
    fun deValor(v: Valor, opciones: OpcionesCsv = OpcionesCsv(), bom: Boolean = false): String? = when (v) {
        is Valor.Tabla -> escribir(v.columnas, List(v.numFilas) { v.fila(it) }, opciones, bom)
        is Valor.Vector -> escribir(listOf("x"), List(v.tamano) { doubleArrayOf(v[it]) }, opciones, bom)
        is Valor.Matriz -> escribir(List(v.columnas) { "c${it + 1}" }, List(v.filas) { i -> DoubleArray(v.columnas) { j -> v[i, j] } }, opciones, bom)
        is Valor.FuncionTabulada -> {
            val xs = v.xs()
            val ys = v.ys()
            escribir(listOf("x", "y"), List(xs.size) { doubleArrayOf(xs[it], ys[it]) }, opciones, bom)
        }
        else -> null
    }
}

/** Qué se hace con un CSV al importarlo (SPEC §3 y §15). */
sealed interface ModoImportacion {
    /** Una tabla con todas las columnas (variable de tipo tabla). */
    data object Tabla : ModoImportacion

    /** Una función tabulada (interpolación lineal por tramos): [columnaX] y [columnaY] (desde 1) de la tabla. */
    data class FuncionTabulada(val columnaX: Int = 1, val columnaY: Int = 2) : ModoImportacion
}

/**
 * Convierte un CSV en el [Valor] que se guarda en una variable: una tabla, o una función tabulada de dos de sus columnas.
 * Una función tabulada exige abscisas estrictamente crecientes y al menos 2 puntos (dominio explícito: fuera de
 * [primera x, última x] no hay valor); si no se cumple, el error dice en qué fila falla. No se reordena en silencio.
 */
object ImportadorCsv {
    fun importar(texto: String, opciones: OpcionesCsv, modo: ModoImportacion): ResultadoCsv<Valor> {
        val tabla = when (val r = CsvLector.leer(texto, opciones)) {
            is ResultadoCsv.Fallo -> return r
            is ResultadoCsv.Ok -> r.valor
        }
        return when (modo) {
            ModoImportacion.Tabla -> ResultadoCsv.Ok(tabla)
            is ModoImportacion.FuncionTabulada -> {
                val columnas = tabla.columnas.size
                if (modo.columnaX !in 1..columnas || modo.columnaY !in 1..columnas || modo.columnaX == modo.columnaY) {
                    return ResultadoCsv.Fallo(ErrorCsv("las columnas de x e y deben ser dos columnas distintas entre 1 y $columnas"))
                }
                val xs = DoubleArray(tabla.numFilas) { tabla[it, modo.columnaX - 1] }
                val ys = DoubleArray(tabla.numFilas) { tabla[it, modo.columnaY - 1] }
                val primeraFila = if (opciones.cabecera) 2 else 1
                for (i in 1 until xs.size) {
                    if (xs[i] <= xs[i - 1]) {
                        return ResultadoCsv.Fallo(ErrorCsv("las abscisas deben ser estrictamente crecientes: fallan en la fila ${i + primeraFila} (${CsvEscritor.numero(xs[i], opciones.decimal)} no es mayor que ${CsvEscritor.numero(xs[i - 1], opciones.decimal)})", i + primeraFila))
                    }
                }
                if (xs.size < 2) return ResultadoCsv.Fallo(ErrorCsv("una función tabulada necesita al menos 2 puntos"))
                ResultadoCsv.Ok(Valor.FuncionTabulada(xs, ys))
            }
        }
    }
}
