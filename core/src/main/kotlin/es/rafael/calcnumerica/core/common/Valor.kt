package es.rafael.calcnumerica.core.common

import java.util.Arrays
import kotlin.math.abs
import kotlin.math.sqrt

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

    /**
     * Magnitud física con unidad (fase 17H): [valor] en unidades SI de su [dimension], y la [unidad] con la que se muestra (`null`: en unidades SI).
     * [afin]: es una temperatura ABSOLUTA dada en una escala con el cero desplazado (°C, °F): solo se puede convertir, no operar. [angulo]: es un
     * ángulo (sin dimensión): al operar vale lo que corresponda en el modo de ángulo vigente.
     */
    data class Magnitud(
        val valor: Double,
        val dimension: Dimension,
        val unidad: UnidadMostrada? = null,
        val afin: Boolean = false,
        val angulo: Boolean = false,
        /** El número en su [unidad] tal como se escribió o como salió de una conversión exacta (`null`: se calcula desde el SI). */
        val enUnidad: Double? = null,
    ) : Valor {
        /** El valor expresado en su [unidad] (el SI si no tiene). */
        val enSuUnidad: Double get() = enUnidad ?: unidad?.let { valor / it.factor - it.desplazamiento } ?: valor
        override fun esFinito() = valor.isFinite()
        override fun tieneNaN() = valor.isNaN()
    }

    /**
     * Un número real o una magnitud con **incertidumbre típica** (fase 19G; JCGM 100:2008, la «GUM»). [central] es el valor (un [Escalar] o una
     * [Magnitud]); [fuentes] son las entradas independientes de las que depende (cada `9.81±0.02` escrito es una), y [derivada] (i) la
     * sensibilidad ∂y/∂xᵢ del valor SI respecto al valor de la entrada i. La incertidumbre se propaga a primer orden:
     * u(y) = √Σ (∂y/∂xᵢ · u(xᵢ))² (GUM §5.1.2). Como se guardan las derivadas respecto a CADA entrada, las dependencias se siguen: x − x = 0 ± 0.
     * Una entrada con derivada nula se conserva (para que Monte Carlo la muestree: (x − 1)² en x = 1).
     *
     * [monteCarlo]: la comprobación con muestras (fase 19G), si se pidió.
     */
    class Incierto(val central: Valor, fuentes: List<Fuente>, derivadas: DoubleArray, val monteCarlo: ResumenMonteCarlo? = null) : Valor {
        init {
            require(central is Escalar || central is Magnitud) { "el valor central de un incierto es un número real o una magnitud" }
            require(fuentes.size == derivadas.size) { "una derivada por entrada" }
            require(fuentes.map { it.id }.toSet().size == fuentes.size) { "entradas repetidas" }
        }

        private val entradas: List<Fuente> = fuentes.toList()
        private val sensibilidades: DoubleArray = derivadas.copyOf()
        val fuentes: List<Fuente> get() = entradas
        fun derivada(i: Int): Double = sensibilidades[i]

        /** El valor central en unidades SI (el número, si no tiene unidad). */
        val valorSI: Double get() = (central as? Escalar)?.valor ?: (central as Magnitud).valor

        /** u(y) en unidades SI: la suma en cuadratura de las contribuciones, reescalada para que no desborde. */
        val incertidumbre: Double
            get() {
                var maximo = 0.0
                for (i in entradas.indices) maximo = maxOf(maximo, abs(sensibilidades[i] * entradas[i].incertidumbre))
                if (maximo == 0.0 || !maximo.isFinite()) return maximo
                var s = 0.0
                for (i in entradas.indices) {
                    val c = sensibilidades[i] * entradas[i].incertidumbre / maximo
                    s += c * c
                }
                return maximo * sqrt(s)
            }

        /** La contribución cᵢ = ∂y/∂xᵢ·u(xᵢ) (SI, con signo) de cada entrada, de la mayor a la menor en valor absoluto. */
        fun contribuciones(): List<Contribucion> =
            entradas.indices.map { Contribucion(entradas[it], sensibilidades[it] * entradas[it].incertidumbre) }.sortedByDescending { abs(it.valor) }

        /** El mismo valor con la entrada [id] llamada [etiqueta] (el nombre de la variable que la guarda). */
        fun reetiquetar(id: Long, etiqueta: String): Incierto =
            Incierto(central, entradas.map { if (it.id == id) it.copy(etiqueta = etiqueta) else it }, sensibilidades, monteCarlo)

        fun conMonteCarlo(r: ResumenMonteCarlo?): Incierto = Incierto(central, entradas, sensibilidades, r)

        override fun esFinito() = central.esFinito() && sensibilidades.all { it.isFinite() } && entradas.all { it.valor.isFinite() && it.incertidumbre.isFinite() }
        override fun tieneNaN() = central.tieneNaN() || sensibilidades.any { it.isNaN() }
        override fun equals(other: Any?) =
            other is Incierto && central == other.central && entradas == other.entradas && Arrays.equals(sensibilidades, other.sensibilidades) && monteCarlo == other.monteCarlo
        override fun hashCode() = 31 * (31 * central.hashCode() + entradas.hashCode()) + Arrays.hashCode(sensibilidades)
        override fun toString() = "Incierto($central ± $incertidumbre; ${entradas.size} entradas)"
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
     * Función dada por puntos (xs estrictamente creciente) con dominio EXPLÍCITO [primera x, última x]. Entre nodos se interpola
     * linealmente por tramos (SPEC §3) o, si lleva [segundas] derivadas, con el **spline cúbico** que ellas definen (fase 9A: «guardar el
     * spline como función» sin perder un bit; ver `interp.SplineNatural`).
     *
     * @param segundas las segundas derivadas Mᵢ = S″(xᵢ) del spline en cada nodo (`null`: lineal por tramos).
     */
    class FuncionTabulada(xs: DoubleArray, ys: DoubleArray, segundas: DoubleArray? = null) : Valor {
        init {
            require(xs.size >= 2) { "Una función tabulada necesita al menos 2 puntos" }
            require(xs.size == ys.size) { "xs e ys deben tener la misma longitud" }
            require(xs.all { it.isFinite() }) { "Las abscisas deben ser finitas" }
            for (i in 1 until xs.size) require(xs[i] > xs[i - 1]) { "Las abscisas deben ser estrictamente crecientes (fallo en el punto $i)" }
            require(segundas == null || segundas.size == xs.size) { "Hace falta una segunda derivada por nodo" }
        }

        private val abscisas: DoubleArray = xs.copyOf()
        private val ordenadas: DoubleArray = ys.copyOf()
        private val curvaturas: DoubleArray? = segundas?.copyOf()
        val numPuntos: Int get() = abscisas.size
        val dominioInicio: Double get() = abscisas.first()
        val dominioFin: Double get() = abscisas.last()

        /** `true` si entre nodos es un spline cúbico (lleva segundas derivadas), `false` si es lineal por tramos. */
        val esSpline: Boolean get() = curvaturas != null
        fun xs(): DoubleArray = abscisas.copyOf()
        fun ys(): DoubleArray = ordenadas.copyOf()
        fun segundas(): DoubleArray? = curvaturas?.copyOf()

        /**
         * y(x) por interpolación lineal por tramos (SPEC §3) o por el spline cúbico de las segundas derivadas Mᵢ, en su forma
         * S(x) = Mᵢ(xᵢ₊₁−x)³/6h + Mᵢ₊₁(x−xᵢ)³/6h + (yᵢ/h − Mᵢh/6)(xᵢ₊₁−x) + (yᵢ₊₁/h − Mᵢ₊₁h/6)(x−xᵢ) (Burden y Faires, §3.5). El dominio es
         * EXPLÍCITO: fuera de [dominioInicio, dominioFin] (o con x = NaN) no hay valor (`null`), nunca una extrapolación. En los nodos devuelve
         * exactamente su ordenada.
         */
        fun evaluar(x: Double): Double? {
            if (x.isNaN()) return null
            val k = Arrays.binarySearch(abscisas, x)
            if (k >= 0) return ordenadas[k]
            val derecha = -k - 1 // primer nodo mayor que x
            if (derecha == 0 || derecha == abscisas.size) return null
            val i = derecha - 1
            val m = curvaturas
            if (m != null) return tramoCubico(abscisas[i], abscisas[derecha], ordenadas[i], ordenadas[derecha], m[i], m[derecha], x)
            val t = (x - abscisas[i]) / (abscisas[derecha] - abscisas[i])
            return ordenadas[i] + (ordenadas[derecha] - ordenadas[i]) * t
        }
        override fun esFinito() = ordenadas.all { it.isFinite() } && (curvaturas?.all { it.isFinite() } ?: true)
        override fun tieneNaN() = ordenadas.any { it.isNaN() } || (curvaturas?.any { it.isNaN() } ?: false)
        override fun equals(other: Any?) =
            other is FuncionTabulada && Arrays.equals(abscisas, other.abscisas) && Arrays.equals(ordenadas, other.ordenadas) && Arrays.equals(curvaturas, other.curvaturas)
        override fun hashCode() = 31 * (31 * Arrays.hashCode(abscisas) + Arrays.hashCode(ordenadas)) + Arrays.hashCode(curvaturas)
        override fun toString() = "FuncionTabulada($numPuntos puntos en [$dominioInicio, $dominioFin]${if (esSpline) ", spline cúbico" else ""})"

        companion object {
            /** Un tramo del spline cúbico en la forma de las segundas derivadas (ver [evaluar]); lo comparte `interp.SplineNatural`. */
            fun tramoCubico(x0: Double, x1: Double, y0: Double, y1: Double, m0: Double, m1: Double, x: Double): Double {
                val h = x1 - x0
                val a = x1 - x
                val b = x - x0
                return (m0 * a * a * a + m1 * b * b * b) / (6.0 * h) + (y0 / h - m0 * h / 6.0) * a + (y1 / h - m1 * h / 6.0) * b
            }
        }
    }
}

/**
 * Una entrada independiente con incertidumbre típica (fase 19G): lo escrito como `valor±incertidumbre` (en la unidad en que se escribió).
 * [id] la identifica (las dependencias se siguen por él, también tras guardarla); [etiqueta] es el nombre de la variable que la guarda, si lo hay.
 */
data class Fuente(val id: Long, val valor: Double, val incertidumbre: Double, val etiqueta: String? = null)

/** La contribución de una entrada a la incertidumbre de un resultado: cᵢ = ∂y/∂xᵢ·u(xᵢ), en SI y con signo. */
data class Contribucion(val fuente: Fuente, val valor: Double)

/**
 * La comprobación de una propagación lineal con **Monte Carlo** (fase 19G; JCGM 101:2008, el suplemento 1 de la GUM): [muestras] evaluaciones con
 * cada entrada muestreada de su normal, de las que [validas] se pudieron calcular. [media], [desviacion] y el intervalo del 95 % [[inferior],
 * [superior]] (cuantiles 2,5 % y 97,5 %) están en SI. [apartaLineal]: los extremos del intervalo lineal y ± 1,96·u se apartan de los de Monte Carlo
 * más de un 10 % de su semiancho (JCGM 101, §8), o alguna muestra no se pudo calcular.
 */
data class ResumenMonteCarlo(
    val muestras: Int,
    val validas: Int,
    val media: Double,
    val desviacion: Double,
    val inferior: Double,
    val superior: Double,
    val apartaLineal: Boolean,
)
