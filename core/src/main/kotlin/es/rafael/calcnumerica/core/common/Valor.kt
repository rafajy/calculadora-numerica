package es.rafael.calcnumerica.core.common

import java.util.Arrays

/** Una salida con nombre que el usuario puede guardar en una variable ("Guardar en variable"). */
data class Salida(val nombre: String, val valor: Valor)

/**
 * Todo lo que un módulo devuelve dentro de un [Resultado.Exito] expone sus salidas reutilizables.
 * Así "Guardar en variable" funciona con CUALQUIER resultado de CUALQUIER módulo (SPEC §3).
 */
interface ConSalidas {
    /** Salidas reutilizables; la primera es la principal. Nunca vacía. */
    fun salidas(): List<Salida>
}

/**
 * Valor de la calculadora y resultado elemental de cualquier módulo. Es el MISMO tipo que usa el
 * evaluador de expresiones. Inmutable: los arrays se copian al entrar y al salir.
 *
 * Precisión: siempre `Double` completo; el redondeo es solo de presentación.
 */
sealed interface Valor : ConSalidas {
    /** `true` si ningún componente es NaN ni infinito. */
    fun esFinito(): Boolean

    /** `true` si algún componente es NaN. */
    fun tieneNaN(): Boolean

    override fun salidas(): List<Salida> = listOf(Salida("Resultado", this))

    /**
     * Número real. [exacto] es su valor exacto conocido, si lo hay (ver [Exacto]); la igualdad lo incluye:
     * un `π/2` exacto y un `1.5707963267948966` suelto no son lo mismo (sus cosenos difieren).
     */
    data class Escalar(val valor: Double, val exacto: Exacto? = null) : Valor {
        override fun esFinito() = valor.isFinite()
        override fun tieneNaN() = valor.isNaN()
    }

    /** Número complejo `re + im·i`, con la exactitud conocida de cada componente. */
    data class Complejo(val re: Double, val im: Double, val exactoRe: Exacto? = null, val exactoIm: Exacto? = null) : Valor {
        override fun esFinito() = re.isFinite() && im.isFinite()
        override fun tieneNaN() = re.isNaN() || im.isNaN()
    }

    /** Vector real. */
    class Vector(componentes: DoubleArray) : Valor {
        private val datos: DoubleArray = componentes.copyOf()
        val tamano: Int get() = datos.size
        operator fun get(i: Int): Double = datos[i]
        fun aArray(): DoubleArray = datos.copyOf()
        override fun esFinito() = datos.all { it.isFinite() }
        override fun tieneNaN() = datos.any { it.isNaN() }
        override fun equals(other: Any?) = other is Vector && Arrays.equals(datos, other.datos)
        override fun hashCode() = Arrays.hashCode(datos)
        override fun toString() = "Vector${datos.contentToString()}"
    }

    /** Vector complejo (p. ej. valores propios). */
    class VectorComplejo(re: DoubleArray, im: DoubleArray) : Valor {
        init {
            require(re.size == im.size) { "Las partes real e imaginaria deben tener la misma longitud" }
        }

        private val partesRe: DoubleArray = re.copyOf()
        private val partesIm: DoubleArray = im.copyOf()
        val tamano: Int get() = partesRe.size
        fun re(i: Int): Double = partesRe[i]
        fun im(i: Int): Double = partesIm[i]
        override fun esFinito() = partesRe.all { it.isFinite() } && partesIm.all { it.isFinite() }
        override fun tieneNaN() = partesRe.any { it.isNaN() } || partesIm.any { it.isNaN() }
        override fun equals(other: Any?) =
            other is VectorComplejo && Arrays.equals(partesRe, other.partesRe) && Arrays.equals(partesIm, other.partesIm)
        override fun hashCode() = 31 * Arrays.hashCode(partesRe) + Arrays.hashCode(partesIm)
        override fun toString() = "VectorComplejo(re=${partesRe.contentToString()}, im=${partesIm.contentToString()})"
    }

    /**
     * Matriz real densa, almacenada por filas. Las operaciones (LU, QR, SVD…) se añaden en
     * `linalg` como funciones sobre este tipo (fase 6A), sin duplicar la clase.
     */
    class Matriz(val filas: Int, val columnas: Int, datos: DoubleArray) : Valor {
        init {
            require(filas > 0 && columnas > 0) { "La matriz debe tener al menos una fila y una columna" }
            require(datos.size.toLong() == filas.toLong() * columnas) {
                "Se esperaban ${filas.toLong() * columnas} elementos para una matriz $filas×$columnas y hay ${datos.size}"
            }
        }

        private val elementos: DoubleArray = datos.copyOf()
        operator fun get(i: Int, j: Int): Double {
            if (i !in 0 until filas || j !in 0 until columnas) {
                throw IndexOutOfBoundsException("Posición ($i, $j) fuera de una matriz $filas×$columnas")
            }
            return elementos[i * columnas + j]
        }

        /** Copia de los datos por filas. */
        fun aArray(): DoubleArray = elementos.copyOf()
        override fun esFinito() = elementos.all { it.isFinite() }
        override fun tieneNaN() = elementos.any { it.isNaN() }
        override fun equals(other: Any?) =
            other is Matriz && filas == other.filas && columnas == other.columnas && Arrays.equals(elementos, other.elementos)
        override fun hashCode() = 31 * (31 * filas + columnas) + Arrays.hashCode(elementos)
        override fun toString() = "Matriz($filas×$columnas)"
    }

    /**
     * Una función definida por el usuario (`f(x) = x^2 + 1`) como valor: lo que devuelve definirla o
     * escribir su nombre. Solo describe; no se puede operar con ella.
     */
    data class FuncionDefinida(val nombre: String, val parametros: List<String>, val cuerpo: String) : Valor {
        init {
            require(parametros.toSet().size == parametros.size) { "Parámetros repetidos en $nombre: $parametros" }
        }

        val descripcion: String get() = "$nombre(${parametros.joinToString(", ")}) = $cuerpo"
        override fun esFinito() = true
        override fun tieneNaN() = false
    }

    /** Tabla numérica con cabeceras (soluciones de EDO, barridos, tablas de convergencia…). */
    class Tabla(val columnas: List<String>, filas: List<DoubleArray>) : Valor {
        init {
            require(columnas.isNotEmpty()) { "La tabla necesita al menos una columna" }
            filas.forEachIndexed { i, f ->
                require(f.size == columnas.size) { "La fila $i tiene ${f.size} valores y hay ${columnas.size} columnas" }
            }
        }

        private val datos: List<DoubleArray> = filas.map { it.copyOf() }
        val numFilas: Int get() = datos.size
        operator fun get(fila: Int, columna: Int): Double = datos[fila][columna]
        fun fila(i: Int): DoubleArray = datos[i].copyOf()
        override fun esFinito() = datos.all { f -> f.all { it.isFinite() } }
        override fun tieneNaN() = datos.any { f -> f.any { it.isNaN() } }
        override fun equals(other: Any?) =
            other is Tabla && columnas == other.columnas && datos.size == other.datos.size &&
                datos.indices.all { Arrays.equals(datos[it], other.datos[it]) }
        override fun hashCode() = 31 * columnas.hashCode() + datos.fold(1) { h, f -> 31 * h + Arrays.hashCode(f) }
        override fun toString() = "Tabla(${columnas.joinToString()}; $numFilas filas)"
    }

    /**
     * Función dada por puntos (xs estrictamente creciente). La interpolación lineal por tramos y el
     * dominio explícito se implementan en la fase 2C; aquí solo vive el dato.
     */
    class FuncionTabulada(xs: DoubleArray, ys: DoubleArray) : Valor {
        init {
            require(xs.size >= 2) { "Una función tabulada necesita al menos 2 puntos" }
            require(xs.size == ys.size) { "xs e ys deben tener la misma longitud" }
            require(xs.all { it.isFinite() }) { "Las abscisas deben ser finitas" }
            for (i in 1 until xs.size) require(xs[i] > xs[i - 1]) { "Las abscisas deben ser estrictamente crecientes (fallo en el punto $i)" }
        }

        private val abscisas: DoubleArray = xs.copyOf()
        private val ordenadas: DoubleArray = ys.copyOf()
        val numPuntos: Int get() = abscisas.size
        val dominioInicio: Double get() = abscisas.first()
        val dominioFin: Double get() = abscisas.last()
        fun xs(): DoubleArray = abscisas.copyOf()
        fun ys(): DoubleArray = ordenadas.copyOf()

        /**
         * y(x) por interpolación lineal por tramos (SPEC §3). El dominio es EXPLÍCITO: fuera de
         * [dominioInicio, dominioFin] (o con x = NaN) no hay valor (`null`), nunca una extrapolación. En los nodos
         * devuelve exactamente su ordenada.
         */
        fun evaluar(x: Double): Double? {
            if (x.isNaN()) return null
            val k = Arrays.binarySearch(abscisas, x)
            if (k >= 0) return ordenadas[k]
            val derecha = -k - 1 // primer nodo mayor que x
            if (derecha == 0 || derecha == abscisas.size) return null
            val i = derecha - 1
            val t = (x - abscisas[i]) / (abscisas[derecha] - abscisas[i])
            return ordenadas[i] + (ordenadas[derecha] - ordenadas[i]) * t
        }
        override fun esFinito() = ordenadas.all { it.isFinite() }
        override fun tieneNaN() = ordenadas.any { it.isNaN() }
        override fun equals(other: Any?) =
            other is FuncionTabulada && Arrays.equals(abscisas, other.abscisas) && Arrays.equals(ordenadas, other.ordenadas)
        override fun hashCode() = 31 * Arrays.hashCode(abscisas) + Arrays.hashCode(ordenadas)
        override fun toString() = "FuncionTabulada($numPuntos puntos en [$dominioInicio, $dominioFin])"
    }
}
