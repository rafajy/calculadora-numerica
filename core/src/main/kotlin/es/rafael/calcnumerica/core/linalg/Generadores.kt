package es.rafael.calcnumerica.core.linalg

import es.rafael.calcnumerica.core.common.Rng
import es.rafael.calcnumerica.core.common.Valor

/**
 * Generadores de matrices de SPEC §9: identidad, diagonal, Hilbert, Vandermonde, tridiagonal, simétrica definida positiva y aleatoria con
 * semilla. Todos devuelven un [Valor.Matriz] y lanzan `IllegalArgumentException` con un mensaje en español si las dimensiones no valen (las
 * pantallas validan antes; un error aquí es de programación).
 */
object Generadores {
    /** Lado máximo de una matriz generada (500² = 250 000 celdas: cabe de sobra en el límite de celdas). */
    const val MAX_LADO = 500

    private fun lado(n: Int, nombre: String = "n") = require(n in 1..MAX_LADO) { "$nombre debe estar entre 1 y $MAX_LADO" }

    fun identidad(n: Int): Valor.Matriz {
        lado(n)
        return MatrizDensa.identidad(n).aValor()
    }

    fun diagonal(d: DoubleArray): Valor.Matriz {
        lado(d.size, "el tamaño")
        val m = MatrizDensa(d.size, d.size)
        for (i in d.indices) m[i, i] = d[i]
        return m.aValor()
    }

    /** Hilbert: h_ij = 1/(i + j − 1) (i, j desde 1). Simétrica definida positiva y muy mal condicionada (κ₂ de H₅ ≈ 4,77e5). */
    fun hilbert(n: Int): Valor.Matriz {
        lado(n)
        val m = MatrizDensa(n, n)
        for (i in 0 until n) for (j in 0 until n) m[i, j] = 1.0 / (i + j + 1)
        return m.aValor()
    }

    /** Vandermonde de [puntos]: v_ij = x_i^j con j = 0 … [columnas] − 1 (por omisión, cuadrada). */
    fun vandermonde(puntos: DoubleArray, columnas: Int = puntos.size): Valor.Matriz {
        lado(puntos.size, "el número de puntos")
        lado(columnas, "el número de columnas")
        val m = MatrizDensa(puntos.size, columnas)
        for (i in puntos.indices) {
            var p = 1.0
            for (j in 0 until columnas) {
                m[i, j] = p
                p *= puntos[i]
            }
        }
        return m.aValor()
    }

    /** Tridiagonal n×n con [inferior] bajo la diagonal, [diagonal] en ella y [superior] sobre ella (constantes: `(-1, 2, -1)` es el Laplaciano 1D). */
    fun tridiagonal(n: Int, inferior: Double, diagonal: Double, superior: Double): Valor.Matriz {
        lado(n)
        return tridiagonal(DoubleArray(n - 1) { inferior }, DoubleArray(n) { diagonal }, DoubleArray(n - 1) { superior })
    }

    /** Tridiagonal con una diagonal inferior de n − 1 elementos, la principal de n y la superior de n − 1. */
    fun tridiagonal(inferior: DoubleArray, diagonal: DoubleArray, superior: DoubleArray): Valor.Matriz {
        val n = diagonal.size
        lado(n)
        require(inferior.size == n - 1 && superior.size == n - 1) { "las diagonales inferior y superior deben tener ${n - 1} elementos" }
        val m = MatrizDensa(n, n)
        for (i in 0 until n) {
            m[i, i] = diagonal[i]
            if (i > 0) m[i, i - 1] = inferior[i - 1]
            if (i < n - 1) m[i, i + 1] = superior[i]
        }
        return m.aValor()
    }

    /** m×n con elementos uniformes en [min, max), reproducible con la [semilla] (SplitMix64: igual en la JVM y en ART). */
    fun aleatoria(filas: Int, columnas: Int, semilla: Long, min: Double = -1.0, max: Double = 1.0): Valor.Matriz {
        lado(filas, "las filas")
        lado(columnas, "las columnas")
        require(min.isFinite() && max.isFinite() && min <= max) { "el rango [min, max] no es válido" }
        val r = Rng(semilla)
        return Valor.Matriz(filas, columnas, DoubleArray(filas * columnas) { r.siguienteDouble(min, max) })
    }

    /**
     * Simétrica definida positiva n×n: A = BᵀB/n + I con B aleatoria uniforme en [−1, 1) (la semilla fija B). Todos sus valores propios son ≥ 1
     * y, con n grande, κ₂ ≲ 10: sirve para probar Cholesky y el gradiente conjugado.
     */
    fun spd(n: Int, semilla: Long): Valor.Matriz {
        lado(n)
        val b = MatrizDensa.de(aleatoria(n, n, semilla))
        val a = MatrizDensa.producto(b.transpuesta(), b)
        for (i in 0 until n) for (j in 0 until n) a[i, j] = a[i, j] / n + if (i == j) 1.0 else 0.0
        // la simetría exacta (no solo hasta el redondeo): se copia el triángulo inferior al superior
        for (i in 0 until n) for (j in i + 1 until n) a[i, j] = a[j, i]
        return a.aValor()
    }
}
