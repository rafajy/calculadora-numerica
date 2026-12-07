package es.rafael.calcnumerica.core.csv

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.plataforma.ExcepcionLigera
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.linalg.contextoPorOmision
import es.rafael.calcnumerica.core.sparse.Coo
import es.rafael.calcnumerica.core.sparse.Csr

/** Cómo se guardan los datos en un `.mtx`: por coordenadas (`coordinate`, dispersa) o todos por columnas (`array`, densa). */
enum class FormatoMM(val palabra: String) { COORDENADAS("coordinate"), DENSO("array") }

/** El tipo de los valores: `real`, `integer` o `pattern` (solo la posición; el valor es 1). Los complejos no se admiten. */
enum class CampoMM(val palabra: String) { REAL("real"), ENTERO("integer"), PATRON("pattern") }

/** La simetría declarada: `general`, `symmetric` (aᵢⱼ = aⱼᵢ) o `skew-symmetric` (aᵢⱼ = −aⱼᵢ); en las dos últimas solo se escribe el triángulo inferior. */
enum class SimetriaMM(val palabra: String) { GENERAL("general"), SIMETRICA("symmetric"), ANTISIMETRICA("skew-symmetric") }

/** La cabecera de un `.mtx`: formato, campo, simetría, dimensiones y [entradas] escritas en el archivo (antes de desplegar la simetría). */
class CabeceraMM(val formato: FormatoMM, val campo: CampoMM, val simetria: SimetriaMM, val filas: Int, val columnas: Int, val entradas: Long) {
    /** Cota de los elementos que se guardan al desplegar la simetría (el doble de las escritas en una simétrica o antisimétrica). */
    val entradasMaximas: Long get() = if (simetria == SimetriaMM.GENERAL) entradas else 2L * entradas

    /** La línea del tamaño (para saltar a las entradas) y la primera que queda por leer. */
    internal var siguienteLinea: Int = 0
}

/** Una matriz leída de un `.mtx` como CSR, con su cabecera. */
class MatrizMM(val cabecera: CabeceraMM, val csr: Csr)

/**
 * **Matrix Market** (Boisvert, Pozo y Remington, *The Matrix Market Exchange Formats: Initial Design*, NIST IR 5935, 1996), el formato de
 * texto de las colecciones de matrices de prueba (NIST, SuiteSparse): una cabecera `%%MatrixMarket matrix <formato> <campo> <simetría>`,
 * comentarios que empiezan por `%`, la línea del tamaño (`m n nnz` o `m n`) y las entradas, con índices desde 1. En `coordinate` cada línea
 * es «fila columna [valor]»; en `array` los valores van por COLUMNAS (en las simétricas, el triángulo inferior por columnas).
 *
 * Se lee directamente a CSR (sin pasar por una densa: la memoria es proporcional a los no nulos) o, con [leerDensa], a una matriz densa.
 * El tamaño se comprueba con la cabecera, ANTES de leer las entradas (R8). Una entrada repetida se suma (como al ensamblar elementos
 * finitos; también lo hace SciPy). Todo error lleva su línea.
 */
object MatrixMarket {
    /** Entradas como mucho (tras desplegar la simetría) en Álgebra dispersa. */
    const val MAX_ENTRADAS = 1_000_000

    private const val MARCA = "%%MatrixMarket"
    private val REGEX_REAL = Regex("""[+-]?(\d+\.?\d*|\.\d+)([eE][+-]?\d+)?""")
    private val REGEX_ENTERO = Regex("""[+-]?\d+""")
    private val ESPACIOS = Regex("""\s+""")

    fun esMatrixMarket(texto: String): Boolean = texto.trimStart().startsWith(MARCA, ignoreCase = true)

    private class FalloMM(val error: ErrorCsv) : ExcepcionLigera(null)

    private fun fallo(mensaje: String, linea: Int? = null): Nothing = throw FalloMM(ErrorCsv(if (linea != null) "línea $linea: $mensaje" else mensaje, linea))

    /** Las líneas del texto (sin el BOM ni el fin de línea), numeradas desde 1 por su posición en la lista + 1. */
    private fun lineas(texto: String): List<String> = texto.removePrefix(Char(0xFEFF).toString()).lines()

    /** Lee solo la cabecera y la línea del tamaño. */
    fun cabecera(texto: String): ResultadoCsv<CabeceraMM> = try {
        ResultadoCsv.Ok(cabecera(lineas(texto)))
    } catch (f: FalloMM) {
        ResultadoCsv.Fallo(f.error)
    }

    private fun cabecera(ls: List<String>): CabeceraMM {
        var k = 0
        while (k < ls.size && ls[k].isBlank()) k++
        if (k >= ls.size || !ls[k].trimStart().startsWith(MARCA, ignoreCase = true)) {
            fallo("no es un archivo Matrix Market: la primera línea debe ser «%%MatrixMarket matrix coordinate real general» (o parecida)")
        }
        val p = ls[k].trim().split(ESPACIOS).map { it.lowercase() }
        val nLinea = k + 1
        if (p.size != 5) fallo("la cabecera debe tener cinco palabras («%%MatrixMarket matrix coordinate real general») y tiene ${p.size}", nLinea)
        if (p[1] != "matrix") fallo("solo se leen matrices («matrix»), no «${p[1]}» (un «vector» se importa como CSV de una columna)", nLinea)
        val formato = FormatoMM.entries.firstOrNull { it.palabra == p[2] } ?: fallo("el formato «${p[2]}» no existe: debe ser «coordinate» o «array»", nLinea)
        val campo = when (p[3]) {
            "complex" -> fallo("la matriz es compleja («complex»): la app solo importa matrices reales", nLinea)
            else -> CampoMM.entries.firstOrNull { it.palabra == p[3] } ?: fallo("el campo «${p[3]}» no existe: debe ser «real», «integer» o «pattern»", nLinea)
        }
        val simetria = when (p[4]) {
            "hermitian" -> fallo("«hermitian» es una simetría de matrices complejas, que la app no importa", nLinea)
            else -> SimetriaMM.entries.firstOrNull { it.palabra == p[4] } ?: fallo("la simetría «${p[4]}» no existe: debe ser «general», «symmetric» o «skew-symmetric»", nLinea)
        }
        if (campo == CampoMM.PATRON && formato == FormatoMM.DENSO) fallo("un «pattern» solo puede ser «coordinate»", nLinea)
        k++
        while (k < ls.size && (ls[k].isBlank() || ls[k].trimStart().startsWith("%"))) k++
        if (k >= ls.size) fallo("falta la línea del tamaño («filas columnas entradas»)")
        val t = ls[k].trim().split(ESPACIOS)
        val lt = k + 1
        val esperados = if (formato == FormatoMM.COORDENADAS) 3 else 2
        if (t.size != esperados) fallo(if (esperados == 3) "la línea del tamaño debe ser «filas columnas entradas»" else "la línea del tamaño de un «array» debe ser «filas columnas»", lt)
        val filas = t[0].toIntOrNull()?.takeIf { it >= 1 } ?: fallo("«${t[0]}» no es un número de filas válido", lt)
        val columnas = t[1].toIntOrNull()?.takeIf { it >= 1 } ?: fallo("«${t[1]}» no es un número de columnas válido", lt)
        if (simetria != SimetriaMM.GENERAL && filas != columnas) fallo("una matriz «${simetria.palabra}» debe ser cuadrada y es de $filas×$columnas", lt)
        val n = filas.toLong()
        val entradas = if (formato == FormatoMM.COORDENADAS) {
            t[2].toLongOrNull()?.takeIf { it >= 0 } ?: fallo("«${t[2]}» no es un número de entradas válido", lt)
        } else when (simetria) {
            SimetriaMM.GENERAL -> n * columnas
            SimetriaMM.SIMETRICA -> n * (n + 1) / 2
            SimetriaMM.ANTISIMETRICA -> n * (n - 1) / 2
        }
        return CabeceraMM(formato, campo, simetria, filas, columnas, entradas).also { it.siguienteLinea = k + 1 }
    }

    private fun real(texto: String, campo: CampoMM, linea: Int): Double {
        val ok = if (campo == CampoMM.ENTERO) REGEX_ENTERO.matches(texto) else REGEX_REAL.matches(texto)
        if (!ok) fallo(if (campo == CampoMM.ENTERO) "«$texto» no es un número entero (el campo es «integer»)" else "«$texto» no es un número", linea)
        val v = texto.toDouble()
        if (!v.isFinite()) fallo("«$texto» no es un número finito", linea)
        return v
    }

    /**
     * Recorre las entradas llamando a [poner] con (fila, columna, valor), índices desde 0 y la simetría YA desplegada. Comprueba rangos,
     * triángulo, número de entradas y valores.
     */
    private fun recorrer(ls: List<String>, c: CabeceraMM, ctx: ContextoCalculo, poner: (Int, Int, Double) -> Unit) {
        var leidas = 0L
        var k = c.siguienteLinea
        // posición de la siguiente entrada de un «array» (por columnas)
        var ia = if (c.simetria == SimetriaMM.ANTISIMETRICA) 1 else 0
        var ja = 0
        while (k < ls.size) {
            val linea = ls[k]
            val numLinea = k + 1
            k++
            if (linea.isBlank() || linea.trimStart().startsWith("%")) continue
            if (leidas >= c.entradas) fallo("sobran entradas: la cabecera anuncia ${c.entradas}", numLinea)
            if ((leidas and 0xFFFL) == 0L) ctx.punto()
            val t = linea.trim().split(ESPACIOS)
            val i: Int
            val j: Int
            val v: Double
            if (c.formato == FormatoMM.COORDENADAS) {
                val esperados = if (c.campo == CampoMM.PATRON) 2 else 3
                if (t.size != esperados) fallo(if (esperados == 2) "una entrada de un «pattern» es «fila columna»" else "una entrada es «fila columna valor» y aquí hay ${t.size} datos", numLinea)
                i = (t[0].toIntOrNull() ?: fallo("la fila «${t[0]}» no es un entero", numLinea)) - 1
                j = (t[1].toIntOrNull() ?: fallo("la columna «${t[1]}» no es un entero", numLinea)) - 1
                if (i !in 0 until c.filas || j !in 0 until c.columnas) fallo("la posición (${i + 1}, ${j + 1}) está fuera de la matriz de ${c.filas}×${c.columnas}", numLinea)
                when (c.simetria) {
                    SimetriaMM.GENERAL -> {}
                    SimetriaMM.SIMETRICA -> if (j > i) fallo("en una matriz simétrica solo se escribe el triángulo inferior (fila ≥ columna) y aquí la posición es (${i + 1}, ${j + 1})", numLinea)
                    SimetriaMM.ANTISIMETRICA -> if (j >= i) fallo("en una matriz antisimétrica solo se escribe el triángulo inferior estricto (fila > columna; la diagonal es 0) y aquí la posición es (${i + 1}, ${j + 1})", numLinea)
                }
                v = if (c.campo == CampoMM.PATRON) 1.0 else real(t[2], c.campo, numLinea)
            } else {
                if (t.size != 1) fallo("en un «array» va un valor por línea y aquí hay ${t.size}", numLinea)
                i = ia
                j = ja
                v = real(t[0], c.campo, numLinea)
                ia++
                if (ia >= c.filas) {
                    ja++
                    ia = when (c.simetria) { SimetriaMM.GENERAL -> 0; SimetriaMM.SIMETRICA -> ja; SimetriaMM.ANTISIMETRICA -> ja + 1 }
                }
            }
            poner(i, j, v)
            if (i != j) when (c.simetria) {
                SimetriaMM.GENERAL -> {}
                SimetriaMM.SIMETRICA -> poner(j, i, v)
                SimetriaMM.ANTISIMETRICA -> poner(j, i, -v)
            }
            leidas++
        }
        if (leidas < c.entradas) fallo("faltan entradas: la cabecera anuncia ${c.entradas} y el archivo tiene $leidas")
    }

    /** Lee el `.mtx` como CSR. Más de [maxEntradas] (tras desplegar la simetría) se rechaza por la cabecera. */
    fun leer(texto: String, maxEntradas: Int = MAX_ENTRADAS, ctx: ContextoCalculo = contextoPorOmision()): ResultadoCsv<MatrizMM> = try {
        val ls = lineas(texto)
        val c = cabecera(ls)
        if (c.entradasMaximas > maxEntradas) {
            fallo("la matriz tiene ${c.entradas} entradas en el archivo${if (c.simetria != SimetriaMM.GENERAL) " (hasta ${c.entradasMaximas} al desplegar la simetría)" else ""}: el límite es $maxEntradas")
        }
        val m = c.entradasMaximas.toInt()
        ctx.reservarCeldas(3L * m)
        val fi = IntArray(m)
        val co = IntArray(m)
        val va = DoubleArray(m)
        var n = 0
        val densa = c.formato == FormatoMM.DENSO
        recorrer(ls, c, ctx) { i, j, v ->
            if (!(densa && v == 0.0)) { fi[n] = i; co[n] = j; va[n] = v; n++ }
        }
        val construida = Coo(c.filas, c.columnas, fi.copyOf(n), co.copyOf(n), va.copyOf(n)).aCsr(ctx)
        val csr = construida.csr ?: fallo(construida.error?.mensaje ?: "no se pudo construir la matriz")
        ResultadoCsv.Ok(MatrizMM(c, csr))
    } catch (f: FalloMM) {
        ResultadoCsv.Fallo(f.error)
    }

    /** Lee el `.mtx` (cualquier formato) como matriz densa, de lado ≤ [maxLado] y ≤ [maxCeldas] celdas (comprobado por la cabecera). */
    fun leerDensa(texto: String, maxCeldas: Int = MatrizCsv.MAX_CELDAS, maxLado: Int = MatrizCsv.MAX_LADO): ResultadoCsv<Valor.Matriz> = try {
        val ls = lineas(texto)
        val c = cabecera(ls)
        val celdas = c.filas.toLong() * c.columnas
        if (c.filas > maxLado || c.columnas > maxLado || celdas > maxCeldas) {
            fallo("la matriz es de ${c.filas}×${c.columnas} ($celdas celdas): el límite de una matriz densa es $maxLado×$maxLado y $maxCeldas celdas. Para una dispersa grande usa Álgebra dispersa")
        }
        val d = DoubleArray(celdas.toInt())
        recorrer(ls, c, contextoPorOmision()) { i, j, v -> val k = i * c.columnas + j; d[k] = if (d[k] == 0.0) v else d[k] + v } // (así un −0 escrito se conserva)
        ResultadoCsv.Ok(Valor.Matriz(c.filas, c.columnas, d))
    } catch (f: FalloMM) {
        ResultadoCsv.Fallo(f.error)
    }

    /**
     * Escribe [a] como `coordinate real`. Con [simetria] simétrica o antisimétrica solo se escribe el triángulo inferior (estricto en la
     * antisimétrica), y la matriz debe serlo EXACTAMENTE (si no, es un error del programa: compruébalo antes con `Csr.esSimetrica(0.0)`).
     */
    fun escribir(a: Csr, simetria: SimetriaMM = SimetriaMM.GENERAL): String {
        when (simetria) {
            SimetriaMM.GENERAL -> {}
            SimetriaMM.SIMETRICA -> require(a.esSimetrica(0.0)) { "la matriz no es simétrica" }
            SimetriaMM.ANTISIMETRICA -> require(esAntisimetrica(a)) { "la matriz no es antisimétrica" }
        }
        fun entra(i: Int, j: Int) = when (simetria) { SimetriaMM.GENERAL -> true; SimetriaMM.SIMETRICA -> i >= j; SimetriaMM.ANTISIMETRICA -> i > j }
        var cuenta = 0L
        for (i in 0 until a.filas) for (p in a.ptrFila[i] until a.ptrFila[i + 1]) if (entra(i, a.colInd[p])) cuenta++
        val sb = StringBuilder(32 + (cuenta * 28).toInt().coerceAtMost(Int.MAX_VALUE / 2))
        sb.append(MARCA).append(" matrix coordinate real ").append(simetria.palabra).append('\n')
        sb.append(a.filas).append(' ').append(a.columnas).append(' ').append(cuenta).append('\n')
        // por columnas, como las colecciones del NIST: se recorre la transpuesta por filas
        val t = a.transpuesta()
        for (j in 0 until t.filas) for (p in t.ptrFila[j] until t.ptrFila[j + 1]) {
            val i = t.colInd[p]
            if (entra(i, j)) sb.append(i + 1).append(' ').append(j + 1).append(' ').append(MatrizCsv.numero(t.valores[p], '.')).append('\n')
        }
        return sb.toString()
    }

    /** Una matriz densa como `array real general` (los valores por columnas). */
    fun escribirDensa(m: Valor.Matriz): String {
        val sb = StringBuilder()
        sb.append(MARCA).append(" matrix array real general\n").append(m.filas).append(' ').append(m.columnas).append('\n')
        for (j in 0 until m.columnas) for (i in 0 until m.filas) sb.append(MatrizCsv.numero(m[i, j], '.')).append('\n')
        return sb.toString()
    }

    private fun esAntisimetrica(a: Csr): Boolean {
        if (a.filas != a.columnas) return false
        for (i in 0 until a.filas) for (p in a.ptrFila[i] until a.ptrFila[i + 1]) {
            val j = a.colInd[p]
            if (a.valores[p] != -a[j, i] || (i == j && a.valores[p] != 0.0)) return false
        }
        return true
    }
}
