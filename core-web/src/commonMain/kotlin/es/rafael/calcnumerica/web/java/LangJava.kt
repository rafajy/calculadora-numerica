package es.rafael.calcnumerica.web.java

import kotlin.math.nextDown
import kotlin.math.nextUp
import kotlin.math.ulp
import kotlin.math.withSign

/**
 * Las funciones de `java.lang.Math` cuyo resultado fija la especificación de Java bit a bit (redondeos, escalado binario, exponente, grados,
 * aritmética con desbordamiento comprobado), escritas en Kotlin común para la web. Las trascendentes (sin, exp, log…) son las de `kotlin.math`
 * (en la JVM, las mismas de Java). Lo comprueba `LangJavaTest` frente a `Math`.
 */
object MathJava {
    private const val EXP_MASK = 0x7FF0000000000000L
    private const val SIGNIF_MASK = 0x000FFFFFFFFFFFFFL
    private const val GRADOS_A_RADIANES = 0.017453292519943295
    private const val RADIANES_A_GRADOS = 57.29577951308232

    /** El entero más cercano, empates hacia +∞ (`Math.round`): sobre los bits, sin sumar 0,5 (que fallaría con 0,49999999999999994). */
    fun round(a: Double): Long {
        val bits = a.toRawBits()
        val exp = (bits and EXP_MASK) shr 52
        val corte = (53 - 2 + 1023) - exp
        return if ((corte and -64L) == 0L) {
            var r = (bits and SIGNIF_MASK) or (SIGNIF_MASK + 1)
            if (bits < 0) r = -r
            ((r shr corte.toInt()) + 1) shr 1
        } else {
            a.toLong()
        }
    }

    fun round(a: Float): Int {
        val bits = a.toRawBits()
        val exp = (bits and 0x7F800000) shr 23
        val corte = (24 - 2 + 127) - exp
        return if ((corte and -32) == 0) {
            var r = (bits and 0x007FFFFF) or (0x007FFFFF + 1)
            if (bits < 0) r = -r
            ((r shr corte) + 1) shr 1
        } else {
            a.toInt()
        }
    }

    /** El entero más cercano como Double, empates al par. */
    fun rint(a: Double): Double = kotlin.math.round(a)

    /** El exponente binario sin sesgo (−1023 para cero y subnormales, 1024 para ∞ y NaN). */
    fun getExponent(d: Double): Int = (((d.toRawBits() and EXP_MASK) shr 52) - 1023).toInt()

    fun toRadians(g: Double) = g * GRADOS_A_RADIANES
    fun toDegrees(r: Double) = r * RADIANES_A_GRADOS
    fun signum(d: Double): Double = if (d == 0.0 || d.isNaN()) d else 1.0.withSign(d)
    fun signum(f: Float): Float = if (f == 0f || f.isNaN()) f else 1f.withSign(f)
    fun ulp(d: Double): Double = d.ulp
    fun nextUp(d: Double): Double = if (d.isNaN()) d else d.nextUp()
    fun nextDown(d: Double): Double = if (d.isNaN()) d else d.nextDown()
    fun copySign(m: Double, s: Double): Double = Double.fromBits((s.toRawBits() and Long.MIN_VALUE) or (m.toRawBits() and Long.MAX_VALUE))

    private fun potenciaDeDos(n: Int): Double = Double.fromBits(((n.toLong() + 1023) shl 52) and EXP_MASK)

    /** d × 2ⁿ redondeado una sola vez (también hacia los subnormales): por pasos de 2^±512, como Java. */
    fun scalb(d: Double, n: Int): Double {
        val maximo = 1023 + 1022 + 53 + 1
        var factor: Int
        val incremento: Int
        val paso: Double
        if (n < 0) {
            factor = maxOf(n, -maximo)
            incremento = -512
            paso = potenciaDeDos(-512)
        } else {
            factor = minOf(n, maximo)
            incremento = 512
            paso = potenciaDeDos(512)
        }
        val t = (factor shr 9 - 1) ushr 32 - 9
        val ajuste = ((factor + t) and (512 - 1)) - t
        var r = d * potenciaDeDos(ajuste)
        factor -= ajuste
        while (factor != 0) {
            r *= paso
            factor -= incremento
        }
        return r
    }

    fun multiplyExact(a: Long, b: Long): Long {
        val r = a * b
        val aa = kotlin.math.abs(a)
        val ab = kotlin.math.abs(b)
        if ((aa or ab) ushr 31 != 0L) {
            if ((b != 0L && r / b != a) || (a == Long.MIN_VALUE && b == -1L)) throw ArithmeticException("long overflow")
        }
        return r
    }

    fun multiplyExact(a: Long, b: Int): Long = multiplyExact(a, b.toLong())

    fun multiplyExact(a: Int, b: Int): Int {
        val r = a.toLong() * b.toLong()
        if (r.toInt().toLong() != r) throw ArithmeticException("integer overflow")
        return r.toInt()
    }

    fun addExact(a: Long, b: Long): Long {
        val r = a + b
        if (((a xor r) and (b xor r)) < 0) throw ArithmeticException("long overflow")
        return r
    }

    fun addExact(a: Int, b: Int): Int {
        val r = a + b
        if (((a xor r) and (b xor r)) < 0) throw ArithmeticException("integer overflow")
        return r
    }

    fun subtractExact(a: Long, b: Long): Long {
        val r = a - b
        if (((a xor b) and (a xor r)) < 0) throw ArithmeticException("long overflow")
        return r
    }

    fun subtractExact(a: Int, b: Int): Int {
        val r = a - b
        if (((a xor b) and (a xor r)) < 0) throw ArithmeticException("integer overflow")
        return r
    }

    fun floorMod(a: Long, b: Long): Long = a.mod(b)
    fun floorMod(a: Int, b: Int): Int = a.mod(b)
    fun floorDiv(a: Long, b: Long): Long = a.floorDiv(b)
    fun floorDiv(a: Int, b: Int): Int = a.floorDiv(b)
}

/** `java.lang.Character`: las funciones que usa el motor, con las reglas de Java (que no son las de Kotlin para los espacios). */
object CharacterJava {
    /** Espacio para Java: separadores Unicode salvo los que no parten (U+00A0, U+2007, U+202F), y \t \n \u000B \f \r \u001C–\u001F. */
    fun isWhitespace(c: Char): Boolean {
        if (c == ' ' || c == ' ' || c == ' ') return false
        val cat = c.category
        if (cat == CharCategory.SPACE_SEPARATOR || cat == CharCategory.LINE_SEPARATOR || cat == CharCategory.PARAGRAPH_SEPARATOR) return true
        return c in '\t'..'\r' || c in '\u001C'..'\u001F'
    }

    /** El valor de la cifra [c] en base [radix], o −1. */
    fun digit(c: Char, radix: Int): Int = if (radix !in 2..36) -1 else c.digitToIntOrNull(radix) ?: -1

    /** La cifra (con minúscula) del valor [d] en base [radix], o el carácter nulo si no la hay. */
    fun forDigit(d: Int, radix: Int): Char = when {
        d >= radix || d < 0 || radix !in 2..36 -> '\u0000'
        d < 10 -> '0' + d
        else -> 'a' + (d - 10)
    }
}

/** `java.util.Arrays`: igualdad, hash y orden con las reglas de Java (NaN es igual a NaN; −0 es distinto de 0 y va antes). */
object ArraysJava {
    private fun bitsJava(x: Double): Long = if (x.isNaN()) 0x7ff8000000000000L else x.toRawBits()

    fun equals(a: DoubleArray?, b: DoubleArray?): Boolean {
        if (a === b) return true
        if (a == null || b == null || a.size != b.size) return false
        for (i in a.indices) if (bitsJava(a[i]) != bitsJava(b[i])) return false
        return true
    }

    fun equals(a: IntArray?, b: IntArray?): Boolean = a === b || (a != null && b != null && a.contentEquals(b))
    fun equals(a: LongArray?, b: LongArray?): Boolean = a === b || (a != null && b != null && a.contentEquals(b))

    fun hashCode(a: DoubleArray?): Int {
        if (a == null) return 0
        var h = 1
        for (x in a) {
            val b = bitsJava(x)
            h = 31 * h + (b xor (b ushr 32)).toInt()
        }
        return h
    }

    fun hashCode(a: IntArray?): Int {
        if (a == null) return 0
        var h = 1
        for (x in a) h = 31 * h + x
        return h
    }

    fun hashCode(a: LongArray?): Int {
        if (a == null) return 0
        var h = 1
        for (x in a) h = 31 * h + (x xor (x ushr 32)).toInt()
        return h
    }

    /** Orden total de Java: −0 antes que 0, NaN al final (`Double.compare`). */
    fun sort(a: DoubleArray) {
        val ordenados = a.toTypedArray().sortedWith { x, y -> comparar(x, y) }
        for (i in a.indices) a[i] = ordenados[i]
    }

    fun sort(a: IntArray) = a.sort()
    fun sort(a: LongArray) = a.sort()
    fun sort(a: IntArray, desde: Int, hasta: Int) = a.sort(desde, hasta)
    fun sort(a: LongArray, desde: Int, hasta: Int) = a.sort(desde, hasta)

    fun sort(a: DoubleArray, desde: Int, hasta: Int) {
        val tramo = a.copyOfRange(desde, hasta)
        sort(tramo)
        tramo.copyInto(a, desde)
    }

    fun comparar(x: Double, y: Double): Int = when {
        x < y -> -1
        x > y -> 1
        else -> bitsJava(x).compareTo(bitsJava(y)).let { if (it < 0) -1 else if (it > 0) 1 else 0 }
    }

    /** Búsqueda binaria de Java: el índice, o −(punto de inserción) − 1. */
    fun binarySearch(a: DoubleArray, clave: Double): Int {
        var bajo = 0
        var alto = a.size - 1
        while (bajo <= alto) {
            val medio = (bajo + alto) ushr 1
            val v = a[medio]
            when {
                v < clave -> bajo = medio + 1
                v > clave -> alto = medio - 1
                else -> {
                    val bv = bitsJava(v)
                    val bc = bitsJava(clave)
                    if (bv == bc) return medio
                    if (bv < bc) bajo = medio + 1 else alto = medio - 1
                }
            }
        }
        return -(bajo + 1)
    }

    fun fill(a: DoubleArray, v: Double) = a.fill(v)
    fun fill(a: DoubleArray, desde: Int, hasta: Int, v: Double) = a.fill(v, desde, hasta)
    fun fill(a: IntArray, v: Int) = a.fill(v)
    fun fill(a: IntArray, desde: Int, hasta: Int, v: Int) = a.fill(v, desde, hasta)
    fun fill(a: LongArray, v: Long) = a.fill(v)
    fun fill(a: BooleanArray, v: Boolean) = a.fill(v)
    fun fill(a: CharArray, v: Char) = a.fill(v)
    fun <T> fill(a: Array<T>, v: T) = a.fill(v)
}

/**
 * `java.util.PriorityQueue`: el mismo montículo binario que Java (mismas subidas y bajadas), así que al recorrerla da el mismo orden interno
 * que la de Java, no solo el mismo mínimo.
 */
class ColaPrioridadJava<E>(private val comparador: Comparator<in E>? = null) : AbstractMutableCollection<E>() {
    constructor(capacidad: Int, comparador: Comparator<in E>?) : this(comparador) {
        if (capacidad < 1) throw IllegalArgumentException()
    }

    private val cola = ArrayList<E>()

    override val size: Int get() = cola.size

    @Suppress("UNCHECKED_CAST")
    private fun cmp(a: E, b: E): Int = comparador?.compare(a, b) ?: (a as Comparable<E>).compareTo(b)

    override fun add(element: E): Boolean = offer(element)

    fun offer(e: E): Boolean {
        cola.add(e)
        subir(cola.size - 1, e)
        return true
    }

    fun peek(): E? = cola.firstOrNull()

    fun poll(): E? {
        if (cola.isEmpty()) return null
        val resultado = cola[0]
        val ultimo = cola.removeAt(cola.size - 1)
        if (cola.isNotEmpty()) bajar(0, ultimo)
        return resultado
    }

    fun remove(): E = poll() ?: throw NoSuchElementException()
    fun element(): E = peek() ?: throw NoSuchElementException()

    override fun clear() = cola.clear()

    override fun iterator(): MutableIterator<E> = object : MutableIterator<E> {
        private var i = 0
        override fun hasNext() = i < cola.size
        override fun next(): E = if (i < cola.size) cola[i++] else throw NoSuchElementException()
        override fun remove() = throw UnsupportedOperationException()
    }

    private fun subir(desde: Int, x: E) {
        var k = desde
        while (k > 0) {
            val padre = (k - 1) ushr 1
            val e = cola[padre]
            if (cmp(x, e) >= 0) break
            cola[k] = e
            k = padre
        }
        cola[k] = x
    }

    private fun bajar(desde: Int, x: E) {
        var k = desde
        val n = cola.size
        val mitad = n ushr 1
        while (k < mitad) {
            var hijo = (k shl 1) + 1
            var c = cola[hijo]
            val derecho = hijo + 1
            if (derecho < n && cmp(c, cola[derecho]) > 0) {
                hijo = derecho
                c = cola[hijo]
            }
            if (cmp(x, c) <= 0) break
            cola[k] = c
            k = hijo
        }
        cola[k] = x
    }
}

/**
 * El `Double.toString` de Java en la web: los dígitos más cortos que identifican el número los da JavaScript (`String(x)`, que la norma
 * obliga a que sean los más cortos y, entre ellos, el más cercano: los mismos que Java), y aquí se escriben como Java: en decimal entre 10⁻³ y
 * 10⁷ y si no en notación científica («1.0E-5»), siempre con al menos una cifra decimal. Java exige al menos dos cifras significativas cuando
 * eso acerca el texto al valor (solo pasa con los subnormales más pequeños: 4.9E-324 y no 5e-324).
 */
object TextoDoubleJava {
    fun desdeJs(x: Double, js: String): String {
        if (x.isNaN()) return "NaN"
        if (x.isInfinite()) return if (x > 0) "Infinity" else "-Infinity"
        if (x == 0.0) return if (x.toRawBits() < 0) "-0.0" else "0.0"
        val neg = x < 0
        var (digitos, exp) = leer(js.removePrefix("-"))
        if (digitos.length == 1 && kotlin.math.abs(x) < MINIMO_NORMAL) {
            // ¿hay un decimal de dos cifras más cercano que también se lee como x?
            val exacto = DecimalJava(kotlin.math.abs(x))
            val dos = exacto.round(ContextoJava(2, RedondeoJava.HALF_EVEN))
            val uno = DecimalJava(EnteroJava(digitos), -(exp - 1))
            if (dos.toDouble() == kotlin.math.abs(x) && dos.subtract(exacto).abs() < uno.subtract(exacto).abs()) {
                val s = dos.stripTrailingZeros()
                digitos = s.unscaledValue().toString()
                exp = digitos.length - s.scale()
            }
        }
        val sb = StringBuilder()
        if (neg) sb.append('-')
        if (exp in -2..7) {
            if (exp > 0) {
                sb.append(digitos, 0, minOf(exp, digitos.length))
                repeat(exp - digitos.length) { sb.append('0') }
                sb.append('.')
                sb.append(if (digitos.length > exp) digitos.substring(exp) else "0")
            } else {
                sb.append("0.")
                repeat(-exp) { sb.append('0') }
                sb.append(digitos)
            }
        } else {
            sb.append(digitos[0]).append('.')
            sb.append(if (digitos.length > 1) digitos.substring(1) else "0")
            sb.append('E').append(exp - 1)
        }
        return sb.toString()
    }

    private const val MINIMO_NORMAL = 2.2250738585072014E-308

    /** Dígitos significativos (sin ceros a los lados) y exponente: valor = 0,dígitos × 10^exp. */
    private fun leer(t: String): Pair<String, Int> {
        val iE = t.indexOfFirst { it == 'e' || it == 'E' }
        val mantisa = if (iE >= 0) t.substring(0, iE) else t
        val e10 = if (iE >= 0) t.substring(iE + 1).removePrefix("+").toInt() else 0
        val punto = mantisa.indexOf('.').let { if (it < 0) mantisa.length else it }
        val todos = mantisa.replace(".", "")
        var antes = punto
        var inicio = 0
        while (inicio < todos.length - 1 && todos[inicio] == '0') {
            inicio++
            antes--
        }
        var fin = todos.length
        while (fin > inicio + 1 && todos[fin - 1] == '0') fin--
        return todos.substring(inicio, fin) to antes + e10
    }
}
