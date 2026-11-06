package es.rafael.calcnumerica.core.linalg

import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Valor
import kotlin.math.abs
import kotlin.math.max

/** La épsilon de máquina de un `double`. */
internal const val EPS = 2.220446049250313E-16

/**
 * Matriz densa MUTABLE por filas: el soporte de trabajo de los algoritmos de `linalg`. La matriz pública (la que se guarda en variables, se
 * pasa a los métodos y sale en los resultados) es [Valor.Matriz], inmutable; los algoritmos copian a esta clase, operan y vuelven a [aValor].
 */
internal class MatrizDensa(val filas: Int, val columnas: Int, val datos: DoubleArray) {
    constructor(filas: Int, columnas: Int) : this(filas, columnas, DoubleArray(filas * columnas))

    operator fun get(i: Int, j: Int): Double = datos[i * columnas + j]
    operator fun set(i: Int, j: Int, v: Double) {
        datos[i * columnas + j] = v
    }

    fun copia() = MatrizDensa(filas, columnas, datos.copyOf())
    fun aValor(): Valor.Matriz = Valor.Matriz(filas, columnas, datos)

    fun transpuesta(): MatrizDensa {
        val t = MatrizDensa(columnas, filas)
        for (i in 0 until filas) for (j in 0 until columnas) t[j, i] = this[i, j]
        return t
    }

    /** El mayor |a_ij| (la escala de la matriz: los umbrales de singularidad son relativos a ella). */
    fun maxAbs(): Double {
        var m = 0.0
        for (x in datos) m = max(m, abs(x))
        return m
    }

    fun esSimetrica(tolRel: Double): Boolean {
        if (filas != columnas) return false
        val escala = maxAbs()
        for (i in 0 until filas) for (j in 0 until i) if (abs(this[i, j] - this[j, i]) > tolRel * escala) return false
        return true
    }

    companion object {
        fun de(m: Valor.Matriz) = MatrizDensa(m.filas, m.columnas, m.aArray())

        fun identidad(n: Int): MatrizDensa {
            val m = MatrizDensa(n, n)
            for (i in 0 until n) m[i, i] = 1.0
            return m
        }

        /** a·b (triple bucle ikj, que recorre ambas matrices por filas). */
        fun producto(a: MatrizDensa, b: MatrizDensa): MatrizDensa {
            require(a.columnas == b.filas) { "dimensiones incompatibles" }
            val c = MatrizDensa(a.filas, b.columnas)
            for (i in 0 until a.filas) for (k in 0 until a.columnas) {
                val aik = a[i, k]
                if (aik == 0.0) continue
                for (j in 0 until b.columnas) c.datos[i * c.columnas + j] += aik * b[k, j]
            }
            return c
        }
    }
}

/** Comprobaciones comunes de las entradas de `linalg`. */
internal object Entrada {
    /** El error de una matriz con NaN o infinitos, o `null`. */
    fun problema(m: Valor.Matriz, nombre: String = "A"): ErrorNumerico? =
        if (!m.esFinito()) ErrorNumerico.ParametroInvalido("matriz $nombre", "contiene NaN o infinitos") else null

    fun cuadrada(m: Valor.Matriz, nombre: String = "A"): ErrorNumerico? =
        if (m.filas != m.columnas) ErrorNumerico.ProblemaIncompatible("la matriz $nombre es de ${m.filas}×${m.columnas}: hace falta una matriz cuadrada") else null
}
