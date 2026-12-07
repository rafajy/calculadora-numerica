package java.lang

import es.rafael.calcnumerica.web.java.MathJava
import kotlin.math.pow

/**
 * `java.lang.Math` en la web: las funciones que fija Java bit a bit, de [MathJava] (comprobadas frente a Java); las trascendentes, las de
 * `kotlin.math` (pueden diferir de Java en la última cifra binaria, como difieren entre sí dos JVM).
 */
object Math {
    const val PI: kotlin.Double = kotlin.math.PI
    const val E: kotlin.Double = kotlin.math.E

    fun sin(x: kotlin.Double) = kotlin.math.sin(x)
    fun cos(x: kotlin.Double) = kotlin.math.cos(x)
    fun tan(x: kotlin.Double) = kotlin.math.tan(x)
    fun asin(x: kotlin.Double) = kotlin.math.asin(x)
    fun acos(x: kotlin.Double) = kotlin.math.acos(x)
    fun atan(x: kotlin.Double) = kotlin.math.atan(x)
    fun atan2(y: kotlin.Double, x: kotlin.Double) = kotlin.math.atan2(y, x)
    fun sinh(x: kotlin.Double) = kotlin.math.sinh(x)
    fun cosh(x: kotlin.Double) = kotlin.math.cosh(x)
    fun tanh(x: kotlin.Double) = kotlin.math.tanh(x)
    fun exp(x: kotlin.Double) = kotlin.math.exp(x)
    fun expm1(x: kotlin.Double) = kotlin.math.expm1(x)
    fun log(x: kotlin.Double) = kotlin.math.ln(x)
    fun log10(x: kotlin.Double) = kotlin.math.log10(x)
    fun log1p(x: kotlin.Double) = kotlin.math.ln1p(x)
    fun sqrt(x: kotlin.Double) = kotlin.math.sqrt(x)
    fun cbrt(x: kotlin.Double) = kotlin.math.cbrt(x)
    fun pow(x: kotlin.Double, y: kotlin.Double) = x.pow(y)
    fun hypot(x: kotlin.Double, y: kotlin.Double) = kotlin.math.hypot(x, y)
    fun floor(x: kotlin.Double) = kotlin.math.floor(x)
    fun ceil(x: kotlin.Double) = kotlin.math.ceil(x)
    fun rint(x: kotlin.Double) = MathJava.rint(x)
    fun round(x: kotlin.Double) = MathJava.round(x)
    fun round(x: kotlin.Float) = MathJava.round(x)
    fun abs(x: kotlin.Double) = kotlin.math.abs(x)
    fun abs(x: kotlin.Float) = kotlin.math.abs(x)
    fun abs(x: kotlin.Int) = kotlin.math.abs(x)
    fun abs(x: kotlin.Long) = kotlin.math.abs(x)
    fun min(a: kotlin.Double, b: kotlin.Double) = kotlin.math.min(a, b)
    fun min(a: kotlin.Int, b: kotlin.Int) = kotlin.math.min(a, b)
    fun min(a: kotlin.Long, b: kotlin.Long) = kotlin.math.min(a, b)
    fun max(a: kotlin.Double, b: kotlin.Double) = kotlin.math.max(a, b)
    fun max(a: kotlin.Int, b: kotlin.Int) = kotlin.math.max(a, b)
    fun max(a: kotlin.Long, b: kotlin.Long) = kotlin.math.max(a, b)
    fun signum(x: kotlin.Double) = MathJava.signum(x)
    fun signum(x: kotlin.Float) = MathJava.signum(x)
    fun copySign(m: kotlin.Double, s: kotlin.Double) = MathJava.copySign(m, s)
    fun ulp(x: kotlin.Double) = MathJava.ulp(x)
    fun nextUp(x: kotlin.Double) = MathJava.nextUp(x)
    fun nextDown(x: kotlin.Double) = MathJava.nextDown(x)
    fun getExponent(x: kotlin.Double) = MathJava.getExponent(x)
    fun scalb(x: kotlin.Double, n: kotlin.Int) = MathJava.scalb(x, n)
    fun toRadians(x: kotlin.Double) = MathJava.toRadians(x)
    fun toDegrees(x: kotlin.Double) = MathJava.toDegrees(x)
    fun multiplyExact(a: kotlin.Long, b: kotlin.Long) = MathJava.multiplyExact(a, b)
    fun multiplyExact(a: kotlin.Long, b: kotlin.Int) = MathJava.multiplyExact(a, b)
    fun multiplyExact(a: kotlin.Int, b: kotlin.Int) = MathJava.multiplyExact(a, b)
    fun addExact(a: kotlin.Long, b: kotlin.Long) = MathJava.addExact(a, b)
    fun addExact(a: kotlin.Int, b: kotlin.Int) = MathJava.addExact(a, b)
    fun subtractExact(a: kotlin.Long, b: kotlin.Long) = MathJava.subtractExact(a, b)
    fun subtractExact(a: kotlin.Int, b: kotlin.Int) = MathJava.subtractExact(a, b)
    fun floorMod(a: kotlin.Long, b: kotlin.Long) = MathJava.floorMod(a, b)
    fun floorMod(a: kotlin.Int, b: kotlin.Int) = MathJava.floorMod(a, b)
    fun floorDiv(a: kotlin.Long, b: kotlin.Long) = MathJava.floorDiv(a, b)
    fun floorDiv(a: kotlin.Int, b: kotlin.Int) = MathJava.floorDiv(a, b)
}

/** `java.lang.StrictMath` en la web: las de `kotlin.math` (lo que usa el motor). */
object StrictMath {
    fun log(x: kotlin.Double) = kotlin.math.ln(x)
    fun exp(x: kotlin.Double) = kotlin.math.exp(x)
    fun sqrt(x: kotlin.Double) = kotlin.math.sqrt(x)
    fun pow(x: kotlin.Double, y: kotlin.Double) = x.pow(y)
    fun floor(x: kotlin.Double) = kotlin.math.floor(x)
    fun abs(x: kotlin.Double) = kotlin.math.abs(x)
    fun abs(x: kotlin.Int) = kotlin.math.abs(x)
    fun abs(x: kotlin.Long) = kotlin.math.abs(x)
}
