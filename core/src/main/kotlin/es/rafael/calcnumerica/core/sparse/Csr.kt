package es.rafael.calcnumerica.core.sparse

import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.linalg.contextoPorOmision
import kotlin.math.abs
import kotlin.math.max

/** El resultado de construir una matriz dispersa: la matriz o el error (de los datos) que lo impidió. */
class Construccion(val csr: Csr?, val error: ErrorNumerico?)

/**
 * **CSR** (compressed sparse row; Saad, *Iterative Methods for Sparse Linear Systems*, 2.ª ed., §3.4): los no nulos por filas en [valores], su columna en
 * [colInd] (ordenadas dentro de cada fila) y dónde empieza cada fila en [ptrFila]. La memoria es proporcional a los no nulos (≈ 2·nnz + n celdas), no a
 * n²: es lo que permite resolver sistemas de cientos de miles de incógnitas.
 */
class Csr internal constructor(val filas: Int, val columnas: Int, val ptrFila: IntArray, val colInd: IntArray, val valores: DoubleArray) {
    /** El número de elementos guardados (no nulos estructurales). */
    val nnz: Int get() = valores.size

    /** Celdas de memoria que ocupa (cada índice cuenta como una celda: es conservador). */
    fun celdas(): Long = 2L * nnz + filas + 1

    /** a(i, j), o 0 si no está guardado (búsqueda binaria en la fila). */
    operator fun get(i: Int, j: Int): Double {
        var lo = ptrFila[i]
        var hi = ptrFila[i + 1] - 1
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            val c = colInd[mid]
            if (c == j) return valores[mid]
            if (c < j) lo = mid + 1 else hi = mid - 1
        }
        return 0.0
    }

    /** y = A·x (sin reservar memoria). */
    fun multiplicar(x: DoubleArray, y: DoubleArray) {
        for (i in 0 until filas) {
            var s = 0.0
            for (k in ptrFila[i] until ptrFila[i + 1]) s += valores[k] * x[colInd[k]]
            y[i] = s
        }
    }

    fun multiplicar(x: DoubleArray): DoubleArray = DoubleArray(filas).also { multiplicar(x, it) }

    /** La diagonal (0 donde no está guardada). */
    fun diagonal(): DoubleArray = DoubleArray(minOf(filas, columnas)) { this[it, it] }

    /** ‖A‖∞: la mayor suma de módulos por filas. */
    fun normaInf(): Double {
        var m = 0.0
        for (i in 0 until filas) {
            var s = 0.0
            for (k in ptrFila[i] until ptrFila[i + 1]) s += abs(valores[k])
            m = max(m, s)
        }
        return m
    }

    fun transpuesta(): Csr {
        val cuenta = IntArray(columnas + 1)
        for (c in colInd) cuenta[c + 1]++
        for (j in 0 until columnas) cuenta[j + 1] += cuenta[j]
        val sig = cuenta.copyOf()
        val col = IntArray(nnz)
        val v = DoubleArray(nnz)
        for (i in 0 until filas) {
            for (k in ptrFila[i] until ptrFila[i + 1]) {
                val dest = sig[colInd[k]]++
                col[dest] = i
                v[dest] = valores[k]
            }
        }
        return Csr(columnas, filas, cuenta, col, v)
    }

    /** ¿A = Aᵀ con tolerancia relativa [tolRel] respecto al mayor elemento? (comparando también lo que falta en un lado como 0). */
    fun esSimetrica(tolRel: Double): Boolean {
        if (filas != columnas) return false
        val t = transpuesta()
        var escala = 0.0
        for (v in valores) escala = max(escala, abs(v))
        val tol = tolRel * escala
        for (i in 0 until filas) {
            var p = ptrFila[i]
            var q = t.ptrFila[i]
            val pf = ptrFila[i + 1]
            val qf = t.ptrFila[i + 1]
            while (p < pf || q < qf) {
                val cp = if (p < pf) colInd[p] else Int.MAX_VALUE
                val cq = if (q < qf) t.colInd[q] else Int.MAX_VALUE
                when {
                    cp == cq -> { if (abs(valores[p] - t.valores[q]) > tol) return false; p++; q++ }
                    cp < cq -> { if (abs(valores[p]) > tol) return false; p++ }
                    else -> { if (abs(t.valores[q]) > tol) return false; q++ }
                }
            }
        }
        return true
    }

    /** La matriz densa (solo para tamaños pequeños: reserva filas·columnas celdas y el límite del cálculo la rechaza si es demasiado grande). */
    fun aDensa(ctx: ContextoCalculo = contextoPorOmision()): Valor.Matriz {
        ctx.reservarCeldas(filas.toLong() * columnas)
        val d = DoubleArray(filas * columnas)
        for (i in 0 until filas) for (k in ptrFila[i] until ptrFila[i + 1]) d[i * columnas + colInd[k]] = valores[k]
        return Valor.Matriz(filas, columnas, d)
    }

    companion object {
        /** CSR de una matriz densa (se guardan los elementos distintos de 0). */
        fun deDensa(m: Valor.Matriz): Csr {
            val ptr = IntArray(m.filas + 1)
            val col = ArrayList<Int>()
            val v = ArrayList<Double>()
            for (i in 0 until m.filas) {
                for (j in 0 until m.columnas) if (m[i, j] != 0.0) { col.add(j); v.add(m[i, j]) }
                ptr[i + 1] = col.size
            }
            return Csr(m.filas, m.columnas, ptr, col.toIntArray(), v.toDoubleArray())
        }
    }
}

/**
 * **Entrada COO** (coordenadas): tres listas paralelas (fila, columna, valor) con índices desde 0. Los elementos repetidos se SUMAN (la convención de
 * SciPy y de los ensambladores de elementos finitos); se rechazan índices fuera de rango y valores no finitos.
 */
class Coo(val filas: Int, val columnas: Int, val fila: IntArray, val columna: IntArray, val valor: DoubleArray) {
    fun aCsr(ctx: ContextoCalculo = contextoPorOmision()): Construccion {
        if (filas < 1 || columnas < 1) return Construccion(null, ErrorNumerico.ParametroInvalido("dimensiones", "la matriz necesita al menos 1 fila y 1 columna"))
        if (fila.size != columna.size || fila.size != valor.size) return Construccion(null, ErrorNumerico.ProblemaIncompatible("las listas de filas, columnas y valores tienen longitudes distintas (${fila.size}, ${columna.size}, ${valor.size})"))
        val m = fila.size
        for (k in 0 until m) {
            if (fila[k] !in 0 until filas || columna[k] !in 0 until columnas) {
                return Construccion(null, ErrorNumerico.ParametroInvalido("elemento ${k + 1}", "la posición (${fila[k] + 1}, ${columna[k] + 1}) está fuera de la matriz de $filas×$columnas"))
            }
            if (!valor[k].isFinite()) return Construccion(null, ErrorNumerico.ParametroInvalido("elemento ${k + 1}", "el valor no es un número finito"))
        }
        ctx.reservarCeldas(4L * m + filas + 1)
        // ordenación por cuentas: por filas, y dentro de cada fila por columna (clave = columna·2³² + posición)
        val cuenta = IntArray(filas + 1)
        for (k in 0 until m) cuenta[fila[k] + 1]++
        for (i in 0 until filas) cuenta[i + 1] += cuenta[i]
        val sig = cuenta.copyOf()
        val claves = LongArray(m)
        for (k in 0 until m) claves[sig[fila[k]]++] = (columna[k].toLong() shl 32) or k.toLong()
        val ptr = IntArray(filas + 1)
        val col = IntArray(m)
        val v = DoubleArray(m)
        var n = 0
        for (i in 0 until filas) {
            java.util.Arrays.sort(claves, cuenta[i], cuenta[i + 1])
            var previa = -1
            for (p in cuenta[i] until cuenta[i + 1]) {
                val c = (claves[p] ushr 32).toInt()
                val x = valor[(claves[p] and 0xFFFFFFFFL).toInt()]
                if (c == previa) {
                    v[n - 1] += x
                } else {
                    col[n] = c; v[n] = x; n++; previa = c
                }
            }
            ptr[i + 1] = n
        }
        return Construccion(Csr(filas, columnas, ptr, col.copyOf(n), v.copyOf(n)), null)
    }
}

/**
 * Generadores de matrices dispersas de prueba y de ejemplo: la tridiagonal, el Laplaciano de Poisson en 1D (tridiag(−1, 2, −1)) y en 2D (el esquema de 5
 * puntos en una malla m×m) y una de convección-difusión NO simétrica. Reservan su memoria (≈ 2·nnz + n celdas) antes de crearla.
 */
object Dispersas {
    fun tridiagonal(n: Int, inferior: Double, diagonal: Double, superior: Double, ctx: ContextoCalculo = contextoPorOmision()): Construccion {
        if (n < 1) return Construccion(null, ErrorNumerico.ParametroInvalido("n", "debe ser al menos 1"))
        if (!inferior.isFinite() || !diagonal.isFinite() || !superior.isFinite()) return Construccion(null, ErrorNumerico.ParametroInvalido("diagonales", "contienen NaN o infinitos"))
        val nnz = 3L * n - 2L
        ctx.reservarCeldas(2L * nnz + n + 1)
        val ptr = IntArray(n + 1)
        val col = IntArray(nnz.toInt().coerceAtLeast(1))
        val v = DoubleArray(col.size)
        var k = 0
        for (i in 0 until n) {
            if (i > 0) { col[k] = i - 1; v[k++] = inferior }
            col[k] = i; v[k++] = diagonal
            if (i < n - 1) { col[k] = i + 1; v[k++] = superior }
            ptr[i + 1] = k
        }
        return Construccion(Csr(n, n, ptr, col.copyOf(k), v.copyOf(k)), null)
    }

    /** La tridiagonal con las tres diagonales dadas: [inferior] y [superior] de n − 1 elementos y [diagonal] de n. */
    fun tridiagonal(inferior: DoubleArray, diagonal: DoubleArray, superior: DoubleArray, ctx: ContextoCalculo = contextoPorOmision()): Construccion {
        val n = diagonal.size
        if (n < 1) return Construccion(null, ErrorNumerico.ParametroInvalido("diagonal", "está vacía"))
        if (inferior.size != n - 1 || superior.size != n - 1) {
            return Construccion(null, ErrorNumerico.ProblemaIncompatible("para n = $n la diagonal inferior y la superior necesitan ${n - 1} elementos (tienen ${inferior.size} y ${superior.size})"))
        }
        if ((inferior + diagonal + superior).any { !it.isFinite() }) return Construccion(null, ErrorNumerico.ParametroInvalido("diagonales", "contienen NaN o infinitos"))
        ctx.reservarCeldas(2L * (3L * n - 2L) + n + 1)
        val filas = ArrayList<Int>()
        val columnas = ArrayList<Int>()
        val vals = ArrayList<Double>()
        for (i in 0 until n) {
            if (i > 0) { filas.add(i); columnas.add(i - 1); vals.add(inferior[i - 1]) }
            filas.add(i); columnas.add(i); vals.add(diagonal[i])
            if (i < n - 1) { filas.add(i); columnas.add(i + 1); vals.add(superior[i]) }
        }
        return Coo(n, n, filas.toIntArray(), columnas.toIntArray(), vals.toDoubleArray()).aCsr(ctx)
    }

    fun poisson1D(n: Int, ctx: ContextoCalculo = contextoPorOmision()): Construccion = tridiagonal(n, -1.0, 2.0, -1.0, ctx)

    /** El Laplaciano 2D de 5 puntos en una malla m×m (n = m² incógnitas): 4 en la diagonal y −1 con cada vecino. */
    fun poisson2D(m: Int, ctx: ContextoCalculo = contextoPorOmision()): Construccion {
        if (m < 1) return Construccion(null, ErrorNumerico.ParametroInvalido("m", "debe ser al menos 1"))
        val n = m.toLong() * m
        if (n > Int.MAX_VALUE / 8) return Construccion(null, ErrorNumerico.ParametroInvalido("m", "la malla es demasiado grande"))
        ctx.reservarCeldas(2L * (5L * n) + n + 1)
        val ptr = IntArray(n.toInt() + 1)
        val col = IntArray((5 * n).toInt())
        val v = DoubleArray(col.size)
        var k = 0
        for (i in 0 until m) for (j in 0 until m) {
            val p = i * m + j
            if (i > 0) { col[k] = p - m; v[k++] = -1.0 }
            if (j > 0) { col[k] = p - 1; v[k++] = -1.0 }
            col[k] = p; v[k++] = 4.0
            if (j < m - 1) { col[k] = p + 1; v[k++] = -1.0 }
            if (i < m - 1) { col[k] = p + m; v[k++] = -1.0 }
            ptr[p + 1] = k
        }
        return Construccion(Csr(n.toInt(), n.toInt(), ptr, col.copyOf(k), v.copyOf(k)), null)
    }

    /** Convección-difusión 1D por diferencias centradas: tridiag(−1 − c, 2, −1 + c), no simétrica si c ≠ 0 (c es la mitad del número de Péclet de malla). */
    fun convDifusion(n: Int, c: Double, ctx: ContextoCalculo = contextoPorOmision()): Construccion = tridiagonal(n, -1.0 - c, 2.0, -1.0 + c, ctx)
}
