package es.rafael.calcnumerica.web.java

import com.ionspin.kotlin.bignum.integer.BigInteger as B

/**
 * `java.math.BigInteger` para la web, sobre kotlin-multiplatform-bignum, con la MISMA semántica que el de Java en todo lo que usa el motor
 * (lo comprueba `EnteroJavaTest` frente al de Java). bignum guarda signo y magnitud; donde Java razona en complemento a dos se corrige aquí:
 * desplazar a la derecha un negativo redondea hacia −∞, `bitLength` y `testBit` miran el complemento a dos, `mod` es siempre ≥ 0, `toLong`
 * se queda con los 64 bits bajos y `toDouble` redondea al más cercano (empate al par), como `BigInteger.doubleValue`.
 */
class EnteroJava internal constructor(internal val b: B) : Number(), Comparable<EnteroJava> {
    constructor(texto: String) : this(texto, 10)
    constructor(texto: String, radix: Int) : this(leer(texto, radix))

    fun add(o: EnteroJava) = EnteroJava(b.add(o.b))
    fun subtract(o: EnteroJava) = EnteroJava(b.subtract(o.b))
    fun multiply(o: EnteroJava) = EnteroJava(b.multiply(o.b))

    /** Cociente truncado hacia cero. */
    fun divide(o: EnteroJava): EnteroJava {
        noCero(o)
        return EnteroJava(b.divide(o.b))
    }

    /** Resto con el signo del dividendo. */
    fun remainder(o: EnteroJava): EnteroJava {
        noCero(o)
        return EnteroJava(b.remainder(o.b))
    }

    fun divideAndRemainder(o: EnteroJava): Array<EnteroJava> {
        noCero(o)
        val (q, r) = b.divideAndRemainder(o.b)
        return arrayOf(EnteroJava(q), EnteroJava(r))
    }

    /** Resto en [0, m), con m > 0. */
    fun mod(m: EnteroJava): EnteroJava {
        if (m.signum() <= 0) throw ArithmeticException("BigInteger: modulus not positive")
        val r = remainder(m)
        return if (r.signum() < 0) r.add(m) else r
    }

    fun pow(e: Int): EnteroJava {
        if (e < 0) throw ArithmeticException("Negative exponent")
        return if (e == 0) ONE else EnteroJava(b.pow(e))
    }

    fun gcd(o: EnteroJava): EnteroJava = when {
        signum() == 0 -> o.abs()
        o.signum() == 0 -> abs()
        else -> EnteroJava(b.abs().gcd(o.b.abs()))
    }

    fun abs() = if (signum() < 0) negate() else this
    fun negate() = EnteroJava(b.negate())
    fun signum(): Int = b.signum()
    fun min(o: EnteroJava) = if (compareTo(o) < 0) this else o
    fun max(o: EnteroJava) = if (compareTo(o) > 0) this else o

    /** La posición del 1 de más a la derecha (−1 para el cero): `getLowestSetBit`, igual para los negativos en complemento a dos. */
    val lowestSetBit: Int
        get() {
            if (signum() == 0) return -1
            var i = 0
            val m = b.abs()
            while (!m.bitAt(i.toLong())) i++
            return i
        }

    /** Bits del complemento a dos sin el de signo: para un negativo, los de −x − 1. */
    fun bitLength(): Int = if (signum() >= 0) b.bitLength() else b.negate().subtract(B.ONE).bitLength()

    /** El bit [n] del complemento a dos (un negativo tiene infinitos unos a la izquierda). */
    fun testBit(n: Int): Boolean {
        if (n < 0) throw ArithmeticException("Negative bit address")
        return if (signum() >= 0) b.bitAt(n.toLong()) else !b.negate().subtract(B.ONE).bitAt(n.toLong())
    }

    fun shiftLeft(n: Int): EnteroJava = when {
        n < 0 -> shiftRight(-n)
        n == 0 || signum() == 0 -> this
        else -> EnteroJava(b shl n)
    }

    /** Desplazamiento aritmético: divide por 2ⁿ redondeando hacia −∞ (para un negativo, ~((~x) >> n)). */
    fun shiftRight(n: Int): EnteroJava = when {
        n < 0 -> shiftLeft(-n)
        n == 0 || signum() == 0 -> this
        signum() > 0 -> EnteroJava(b shr n)
        else -> EnteroJava(((b.negate().subtract(B.ONE)) shr n).add(B.ONE).negate())
    }

    /** this^e mod m (m > 0; con e < 0, el inverso). Exponenciación binaria. */
    fun modPow(e: EnteroJava, m: EnteroJava): EnteroJava {
        if (m.signum() <= 0) throw ArithmeticException("BigInteger: modulus not positive")
        if (e.signum() < 0) return modInverse(m).modPow(e.negate(), m)
        if (m == ONE) return ZERO
        var base = mod(m)
        var r = ONE
        for (i in 0 until e.bitLength()) {
            if (e.testBit(i)) r = r.multiply(base).mod(m)
            base = base.multiply(base).mod(m)
        }
        return r
    }

    /** El inverso de this módulo m (m > 0), en [0, m): algoritmo de Euclides extendido. */
    fun modInverse(m: EnteroJava): EnteroJava {
        if (m.signum() <= 0) throw ArithmeticException("BigInteger: modulus not positive")
        if (m == ONE) return ZERO
        var r0 = m
        var r1 = mod(m)
        var t0 = ZERO
        var t1 = ONE
        while (r1.signum() != 0) {
            val (q, r) = r0.divideAndRemainder(r1)
            r0 = r1
            r1 = r
            val t = t0.subtract(q.multiply(t1))
            t0 = t1
            t1 = t
        }
        if (r0 != ONE) throw ArithmeticException("BigInteger not invertible.")
        return t0.mod(m)
    }

    override fun compareTo(other: EnteroJava): Int = b.compareTo(other.b).let { if (it < 0) -1 else if (it > 0) 1 else 0 }
    override fun equals(other: Any?) = other is EnteroJava && b == other.b
    override fun hashCode() = b.hashCode()
    override fun toString(): String = b.toString()

    /** En base [radix] (de 2 a 36; si no, 10), con letras minúsculas. */
    fun toString(radix: Int): String = b.toString(if (radix in 2..36) radix else 10).lowercase()

    /** Los 64 bits bajos del complemento a dos. */
    override fun toLong(): Long {
        val mag = b.abs()
        val bajo: ULong = if (mag.bitLength() <= 63) mag.longValue(true).toULong() else {
            val m = mag.remainder(DOS_64)
            val alto = (m shr 32).longValue(true)
            val resto = m.subtract(B.fromLong(alto) shl 32).longValue(true)
            ((alto shl 32) or resto).toULong()
        }
        return (if (signum() < 0) 0uL - bajo else bajo).toLong()
    }

    override fun toInt(): Int = toLong().toInt()
    override fun toShort(): Short = toLong().toShort()
    override fun toByte(): Byte = toLong().toByte()

    /**
     * El Double más cercano (empate al par): los 63 bits altos, con un bit «pegajoso» si los de debajo no son cero, se convierten con el
     * redondeo de la máquina y se escalan por 2ⁿ (exacto; si se pasa, ∞).
     */
    override fun toDouble(): Double {
        val s = signum()
        if (s == 0) return 0.0
        val mag = b.abs()
        val bits = mag.bitLength()
        val d = if (bits <= 63) mag.longValue(true).toDouble() else {
            val corte = bits - 63
            var alto = (mag shr corte).longValue(true)
            if ((mag shr corte shl corte) != mag) alto = alto or 1L
            alto.toDouble() * potenciaDeDos(corte)
        }
        return if (s < 0) -d else d
    }

    override fun toFloat(): Float {
        val s = signum()
        if (s == 0) return 0f
        val mag = b.abs()
        val bits = mag.bitLength()
        val f = if (bits <= 62) mag.longValue(true).toFloat() else {
            val corte = bits - 62
            var alto = (mag shr corte).longValue(true)
            if ((mag shr corte shl corte) != mag) alto = alto or 1L
            (alto.toFloat().toDouble() * potenciaDeDos(corte)).toFloat()
        }
        return if (s < 0) -f else f
    }

    // los operadores que Kotlin da al BigInteger de Java
    operator fun plus(o: EnteroJava) = add(o)
    operator fun minus(o: EnteroJava) = subtract(o)
    operator fun times(o: EnteroJava) = multiply(o)
    operator fun div(o: EnteroJava) = divide(o)
    operator fun rem(o: EnteroJava) = remainder(o)
    operator fun unaryMinus() = negate()
    operator fun inc() = add(ONE)
    operator fun dec() = subtract(ONE)
    infix fun shl(n: Int) = shiftLeft(n)
    infix fun shr(n: Int) = shiftRight(n)

    companion object {
        val ZERO = EnteroJava(B.ZERO)
        val ONE = EnteroJava(B.ONE)
        val TWO = EnteroJava(B.TWO)
        val TEN = EnteroJava(B.TEN)
        private val DOS_64 = B.ONE shl 64

        fun valueOf(v: Long) = when (v) {
            0L -> ZERO
            1L -> ONE
            else -> EnteroJava(B.fromLong(v))
        }

        private fun noCero(o: EnteroJava) {
            if (o.signum() == 0) throw ArithmeticException("BigInteger divide by zero")
        }

        /** 2ⁿ como Double (n ≥ 0; ∞ si no cabe). */
        internal fun potenciaDeDos(n: Int): Double = if (n > 1023) Double.POSITIVE_INFINITY else Double.fromBits((n + 1023).toLong() shl 52)

        /** Como `new BigInteger(texto, radix)`: signo opcional y cifras de esa base, sin nada más. */
        private fun leer(texto: String, radix: Int): B {
            if (radix !in 2..36) throw NumberFormatException("Radix out of range")
            if (texto.isEmpty()) throw NumberFormatException("Zero length BigInteger")
            var i = 0
            var negativo = false
            if (texto[0] == '-' || texto[0] == '+') {
                negativo = texto[0] == '-'
                i = 1
                if (texto.length == 1) throw NumberFormatException("Zero length BigInteger")
            }
            val cifras = StringBuilder()
            for (k in i until texto.length) {
                val c = texto[k]
                if (c == '-' || c == '+') throw NumberFormatException("Illegal embedded sign character")
                val d = c.digitToIntOrNull(radix) ?: throw NumberFormatException("Illegal digit")
                cifras.append(d.digitToChar(radix))
            }
            val m = B.parseString(cifras.toString(), radix)
            return if (negativo) m.negate() else m
        }
    }
}
