package java.lang

import es.rafael.calcnumerica.web.java.CharacterJava
import es.rafael.calcnumerica.web.java.textoDoubleJava

/*
 * Los estáticos de `java.lang.Character`, `Integer`, `Long` y `Double` que el motor usa con su nombre completo (`java.lang.Double.MIN_NORMAL`),
 * con la semántica de Java.
 */

object Character {
    fun digit(c: kotlin.Char, radix: kotlin.Int) = CharacterJava.digit(c, radix)
    fun forDigit(d: kotlin.Int, radix: kotlin.Int) = CharacterJava.forDigit(d, radix)
    fun isWhitespace(c: kotlin.Char) = CharacterJava.isWhitespace(c)
    fun isDigit(c: kotlin.Char) = c.isDigit()
    fun isLetter(c: kotlin.Char) = c.isLetter()
    fun isHighSurrogate(c: kotlin.Char) = c.isHighSurrogate()
    fun isLowSurrogate(c: kotlin.Char) = c.isLowSurrogate()
}

object Integer {
    const val MAX_VALUE: kotlin.Int = kotlin.Int.MAX_VALUE
    const val MIN_VALUE: kotlin.Int = kotlin.Int.MIN_VALUE
    fun highestOneBit(i: kotlin.Int): kotlin.Int = i.takeHighestOneBit()
    fun bitCount(i: kotlin.Int): kotlin.Int = i.countOneBits()
    fun numberOfTrailingZeros(i: kotlin.Int): kotlin.Int = i.countTrailingZeroBits()
    fun numberOfLeadingZeros(i: kotlin.Int): kotlin.Int = i.countLeadingZeroBits()
    fun signum(i: kotlin.Int): kotlin.Int = (i shr 31) or (-i ushr 31)
    fun toBinaryString(i: kotlin.Int): kotlin.String = i.toUInt().toString(2)
    fun toHexString(i: kotlin.Int): kotlin.String = i.toUInt().toString(16)
    fun parseInt(t: kotlin.String): kotlin.Int = t.toInt()
    fun parseInt(t: kotlin.String, radix: kotlin.Int): kotlin.Int = t.toInt(radix)
}

object Long {
    const val MAX_VALUE: kotlin.Long = kotlin.Long.MAX_VALUE
    const val MIN_VALUE: kotlin.Long = kotlin.Long.MIN_VALUE
    fun numberOfTrailingZeros(i: kotlin.Long): kotlin.Int = i.countTrailingZeroBits()
    fun numberOfLeadingZeros(i: kotlin.Long): kotlin.Int = i.countLeadingZeroBits()
    fun bitCount(i: kotlin.Long): kotlin.Int = i.countOneBits()
    fun signum(i: kotlin.Long): kotlin.Int = ((i shr 63) or (-i ushr 63)).toInt()
    fun toBinaryString(i: kotlin.Long): kotlin.String = i.toULong().toString(2)
    fun toHexString(i: kotlin.Long): kotlin.String = i.toULong().toString(16)
    fun compareUnsigned(a: kotlin.Long, b: kotlin.Long): kotlin.Int = a.toULong().compareTo(b.toULong())
    fun parseLong(t: kotlin.String): kotlin.Long = t.toLong()
    fun parseLong(t: kotlin.String, radix: kotlin.Int): kotlin.Long = t.toLong(radix)
}

object Double {
    const val MIN_NORMAL: kotlin.Double = 2.2250738585072014E-308
    const val MIN_VALUE: kotlin.Double = kotlin.Double.MIN_VALUE
    const val MAX_VALUE: kotlin.Double = kotlin.Double.MAX_VALUE
    const val MIN_EXPONENT: kotlin.Int = -1022
    const val MAX_EXPONENT: kotlin.Int = 1023
    const val POSITIVE_INFINITY: kotlin.Double = kotlin.Double.POSITIVE_INFINITY
    const val NEGATIVE_INFINITY: kotlin.Double = kotlin.Double.NEGATIVE_INFINITY
    const val NaN: kotlin.Double = kotlin.Double.NaN

    /** Los bits, con todos los NaN como el NaN canónico de Java. */
    fun doubleToLongBits(x: kotlin.Double): kotlin.Long = if (x.isNaN()) 0x7ff8000000000000L else x.toRawBits()
    fun doubleToRawLongBits(x: kotlin.Double): kotlin.Long = x.toRawBits()
    fun longBitsToDouble(b: kotlin.Long): kotlin.Double = kotlin.Double.fromBits(b)
    fun toString(x: kotlin.Double): kotlin.String = textoDoubleJava(x)
    fun parseDouble(t: kotlin.String): kotlin.Double = t.trim().toDouble()
    fun isNaN(x: kotlin.Double) = x.isNaN()
    fun isInfinite(x: kotlin.Double) = x.isInfinite()
    fun isFinite(x: kotlin.Double) = x.isFinite()
    fun compare(a: kotlin.Double, b: kotlin.Double): kotlin.Int = a.compareTo(b)
}
