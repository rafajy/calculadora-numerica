package es.rafael.calcnumerica.core.linalg

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.numtheory.EnteroGrande
import es.rafael.calcnumerica.core.numtheory.LecturaEntera
import java.math.BigDecimal
import java.math.BigInteger

/**
 * Un racional p/q exacto (fase 21H): siempre reducido, con q > 0 (el signo va en p). Aritmética con `BigInteger`: no hay redondeo ni
 * tolerancias. Ver [MAX_DIGITOS] para el límite de tamaño que vigila Gauss–Jordan.
 */
class Racional(numerador: BigInteger, denominador: BigInteger) : Comparable<Racional> {
    val p: BigInteger
    val q: BigInteger

    init {
        if (denominador.signum() == 0) throw ArithmeticException("denominador 0")
        val g = numerador.gcd(denominador).let { if (it.signum() == 0) BigInteger.ONE else it }
        val s = if (denominador.signum() < 0) BigInteger.ONE.negate() else BigInteger.ONE
        p = numerador.divide(g) * s
        q = denominador.divide(g) * s
    }

    val esCero: Boolean get() = p.signum() == 0
    val esEntero: Boolean get() = q == BigInteger.ONE
    val signo: Int get() = p.signum()

    /** Cifras del mayor de numerador y denominador (cuánto «pesa» al escribirlo). */
    val bits: Int get() = maxOf(p.bitLength(), q.bitLength())

    operator fun plus(o: Racional) = Racional(p * o.q + o.p * q, q * o.q)
    operator fun minus(o: Racional) = Racional(p * o.q - o.p * q, q * o.q)
    operator fun times(o: Racional) = Racional(p * o.p, q * o.q)
    operator fun div(o: Racional): Racional {
        if (o.esCero) throw ArithmeticException("división por 0")
        return Racional(p * o.q, q * o.p)
    }
    operator fun unaryMinus() = Racional(p.negate(), q)

    override fun compareTo(other: Racional): Int = (p * other.q).compareTo(other.p * q)
    override fun equals(other: Any?) = other is Racional && p == other.p && q == other.q
    override fun hashCode() = 31 * p.hashCode() + q.hashCode()
    override fun toString() = if (esEntero) p.toString() else "$p/$q"

    /** El double más cercano (con `BigDecimal`: no desborda aunque p y q lo hagan). */
    fun aDouble(): Double = if (esEntero) p.toDouble() else BigDecimal(p).divide(BigDecimal(q), java.math.MathContext.DECIMAL64).toDouble()

    companion object {
        /** Más cifras que esto en un numerador o denominador detiene el cálculo con un error tipado (nunca un bloqueo). */
        const val MAX_DIGITOS = 1000
        val MAX_BITS: Int = (MAX_DIGITOS * 3.3219280948873622).toInt() + 1

        val CERO = Racional(BigInteger.ZERO, BigInteger.ONE)
        val UNO = Racional(BigInteger.ONE, BigInteger.ONE)

        fun de(n: Long) = Racional(BigInteger.valueOf(n), BigInteger.ONE)

        /** Del texto, sin pasar por un double: «0.25» = 1/4, «0,25», «1e-3» = 1/1000, «3/4», «355÷113», «2^10 − 1». `null` si no es racional. */
        fun leer(texto: String): Racional? {
            val t = texto.trim().replace('−', '-')
            if (t.isEmpty()) return null
            Regex("""^[+-]?(\d+([.,]\d*)?|[.,]\d+)([eE][+-]?\d+)?$""").matchEntire(t)?.let {
                val d = BigDecimal(t.replace(',', '.'))
                return deBigDecimal(d)
            }
            return when (val r = EnteroGrande.leerFraccion(t)) {
                is LecturaEntera.Ok -> Racional(r.valor.p, r.valor.q)
                is LecturaEntera.Error -> null
            }
        }

        fun deBigDecimal(d: BigDecimal): Racional =
            if (d.scale() <= 0) Racional(d.toBigIntegerExact(), BigInteger.ONE) else Racional(d.unscaledValue(), BigInteger.TEN.pow(d.scale()))

        /** Un double como el decimal más corto que lo representa (el que se ve: 0.1 es 1/10, no 3602879701896397/2⁵⁵). */
        fun deDouble(x: Double): Racional {
            require(x.isFinite()) { "el número no es finito" }
            return deBigDecimal(BigDecimal.valueOf(x))
        }
    }
}

/** Una matriz de racionales m × n (fase 21H). */
class MatrizRacional(val filas: Int, val columnas: Int, init: (Int, Int) -> Racional) {
    private val datos: Array<Racional>

    init {
        require(filas > 0 && columnas > 0) { "la matriz debe tener al menos una fila y una columna" }
        datos = Array(filas * columnas) { init(it / columnas, it % columnas) }
    }

    operator fun get(i: Int, j: Int): Racional = datos[i * columnas + j]
    fun fila(i: Int): List<Racional> = List(columnas) { this[i, it] }

    operator fun times(o: MatrizRacional): MatrizRacional {
        require(columnas == o.filas) { "dimensiones incompatibles: $filas×$columnas por ${o.filas}×${o.columnas}" }
        return MatrizRacional(filas, o.columnas) { i, j -> (0 until columnas).fold(Racional.CERO) { s, k -> s + this[i, k] * o[k, j] } }
    }

    operator fun minus(o: MatrizRacional): MatrizRacional {
        require(filas == o.filas && columnas == o.columnas) { "dimensiones distintas" }
        return MatrizRacional(filas, columnas) { i, j -> this[i, j] - o[i, j] }
    }

    fun esCero(): Boolean = datos.all { it.esCero }

    /** [A | B]: las columnas de [b] a la derecha. */
    fun ampliada(b: MatrizRacional): MatrizRacional {
        require(filas == b.filas) { "la ampliación necesita las mismas filas" }
        return MatrizRacional(filas, columnas + b.columnas) { i, j -> if (j < columnas) this[i, j] else b[i, j - columnas] }
    }

    fun columnasDe(desde: Int, hasta: Int): MatrizRacional = MatrizRacional(filas, hasta - desde) { i, j -> this[i, desde + j] }

    fun aValor(): es.rafael.calcnumerica.core.common.Valor.Matriz =
        es.rafael.calcnumerica.core.common.Valor.Matriz(filas, columnas, DoubleArray(filas * columnas) { datos[it].aDouble() })

    /** Las celdas (sin crear una matriz nueva): para comprobar tamaños. */
    internal fun celdas(): Array<Racional> = datos

    override fun equals(other: Any?) = other is MatrizRacional && filas == other.filas && columnas == other.columnas && datos.contentEquals(other.datos)
    override fun hashCode() = 31 * (31 * filas + columnas) + datos.contentHashCode()
    override fun toString() = (0 until filas).joinToString("; ", "[", "]") { i -> fila(i).joinToString(", ") }

    companion object {
        fun identidad(n: Int) = MatrizRacional(n, n) { i, j -> if (i == j) Racional.UNO else Racional.CERO }
        fun columna(v: List<Racional>) = MatrizRacional(v.size, 1) { i, _ -> v[i] }

        fun deValor(m: es.rafael.calcnumerica.core.common.Valor.Matriz) = MatrizRacional(m.filas, m.columnas) { i, j -> Racional.deDouble(m[i, j]) }

        /** La matriz de [texto] y, si no se puede, `null`. Ver [analizar]. */
        fun leer(texto: String): MatrizRacional? = analizar(texto).first

        /**
         * Filas separadas por «;» o por líneas, celdas por comas o espacios (el decimal es el punto); también `[[1,2],[3,4]]` y `[1,2;3,4]`. Cada
         * celda, un racional ([Racional.leer]). Devuelve la matriz o el motivo («fila 2, columna 3: «sqrt(2)» no es un número racional»).
         */
        fun analizar(texto: String): Pair<MatrizRacional?, String?> {
            val t = texto.trim().replace(Regex("""\]\s*,\s*\["""), ";").replace("[", "").replace("]", "")
            if (t.isBlank()) return null to "la matriz está vacía"
            val filas = t.split(';', '\n').map { it.trim() }.filter { it.isNotEmpty() }
            val celdas = filas.map { f -> f.split(Regex("""[,\s]+""")).filter { it.isNotEmpty() } }
            val n = celdas.first().size
            for ((i, f) in celdas.withIndex()) if (f.size != n) return null to "la fila ${i + 1} tiene ${f.size} números y la primera, $n"
            val valores = celdas.mapIndexed { i, f ->
                f.mapIndexed { j, c -> Racional.leer(c) ?: return null to "fila ${i + 1}, columna ${j + 1}: «$c» no es un número racional" }
            }
            return MatrizRacional(valores.size, n) { i, j -> valores[i][j] } to null
        }
    }
}
