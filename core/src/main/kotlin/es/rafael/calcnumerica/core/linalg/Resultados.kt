package es.rafael.calcnumerica.core.linalg

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.Salida
import es.rafael.calcnumerica.core.common.Valor

/** El resultado de una operación entre matrices (suma, producto, potencia…, o un escalar: traza, norma). */
class ResultadoOperacion(val valor: Valor, val nombre: String = "Resultado") : ConSalidas {
    override fun salidas(): List<Salida> = listOf(Salida(nombre, valor))
    override fun toString() = "ResultadoOperacion($valor)"
}

/** El determinante: [exacto] si salió de aritmética entera (Bareiss), sin redondeo salvo el de convertir a `double`. */
class Determinante(val valor: Double, val exacto: Boolean) : ConSalidas {
    override fun salidas(): List<Salida> = listOf(Salida("det(A)", Valor.Escalar(valor)))
    override fun toString() = "Determinante($valor${if (exacto) ", exacto" else ""})"
}

/** La inversa de [a] y su número de condición en norma 1, κ₁ = ‖A‖₁·‖A⁻¹‖₁. */
class Inversa(val inversa: Valor.Matriz, val condicion1: Double) : ConSalidas {
    override fun salidas(): List<Salida> = listOf(Salida("A⁻¹", inversa), Salida("κ₁(A)", Valor.Escalar(condicion1)))
    override fun toString() = "Inversa(κ₁=$condicion1)"
}

/** P·A = L·U: L triangular inferior con diagonal 1, U triangular superior y [permutacion] (la fila i de P·A es la fila `permutacion[i]` de A). */
class FactorizacionLU internal constructor(
    val l: Valor.Matriz,
    val u: Valor.Matriz,
    val permutacion: IntArray,
    val signo: Int,
    val singular: Boolean,
    internal val compacta: MatrizDensa,
) : ConSalidas {
    val n: Int get() = l.filas

    /** La matriz de permutación P (n×n) con P·A = L·U. */
    fun matrizP(): Valor.Matriz {
        val p = MatrizDensa(n, n)
        for (i in 0 until n) p[i, permutacion[i]] = 1.0
        return p.aValor()
    }

    override fun salidas(): List<Salida> = listOf(Salida("L", l), Salida("U", u), Salida("P", matrizP()))
    override fun toString() = "FactorizacionLU(${n}×$n${if (singular) ", singular" else ""})"
}

/** A = Q·R (o A·P = Q·R con [permutacion] y [rango] si es con pivoteo de columnas). */
class FactorizacionQR internal constructor(val q: Valor.Matriz, val r: Valor.Matriz, val permutacion: IntArray? = null, val rango: Int? = null) : ConSalidas {
    /** La matriz de permutación P (n×n) con A·P = Q·R: la columna j de A·P es la columna `permutacion[j]` de A. */
    fun matrizP(): Valor.Matriz? = permutacion?.let { perm ->
        val n = perm.size
        val p = MatrizDensa(n, n)
        for (j in 0 until n) p[perm[j], j] = 1.0
        p.aValor()
    }

    override fun salidas(): List<Salida> = buildList {
        add(Salida("Q", q))
        add(Salida("R", r))
        matrizP()?.let { add(Salida("P", it)) }
        rango?.let { add(Salida("rango numérico", Valor.Escalar(it.toDouble()))) }
    }

    override fun toString() = "FactorizacionQR(${q.filas}×${r.columnas}${rango?.let { ", rango $it" } ?: ""})"
}

/** A = L·Lᵀ con L triangular inferior de diagonal positiva. */
class FactorizacionCholesky internal constructor(val l: Valor.Matriz) : ConSalidas {
    override fun salidas(): List<Salida> = listOf(Salida("L", l))
    override fun toString() = "FactorizacionCholesky(${l.filas}×${l.filas})"
}

/** A = L·D·Lᵀ con L triangular inferior de diagonal 1 y D diagonal (el vector [d]). */
class FactorizacionLDLt internal constructor(val l: Valor.Matriz, val d: Valor.Vector) : ConSalidas {
    override fun salidas(): List<Salida> = listOf(Salida("L", l), Salida("D", d))
    override fun toString() = "FactorizacionLDLt(${l.filas}×${l.filas})"
}
