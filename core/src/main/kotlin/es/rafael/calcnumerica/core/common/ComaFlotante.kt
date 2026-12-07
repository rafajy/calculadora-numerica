package es.rafael.calcnumerica.core.common

import es.rafael.calcnumerica.core.plataforma.toDouble
import java.lang.Math
import es.rafael.calcnumerica.core.deriv.Derivacion
import es.rafael.calcnumerica.core.deriv.ParametrosDerivada
import es.rafael.calcnumerica.core.roots.FuncionEscalar
import java.math.BigDecimal
import java.math.MathContext
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.exp

/** La clase IEEE-754 de un double. */
enum class ClaseDouble { CERO, SUBNORMAL, NORMAL, INFINITO, NAN }

/**
 * La anatomía de un double (binary64): [signo] (0 o 1), el [campoExponente] guardado (0 a 2047, con sesgo 1023) y los 52 bits de la
 * [fraccion]. Un normal vale (−1)ˢ·1.f·2^(e−1023); un subnormal, (−1)ˢ·0.f·2^(−1022).
 */
data class AnatomiaDouble(val x: Double, val bits: Long, val signo: Int, val campoExponente: Int, val fraccion: Long, val clase: ClaseDouble) {
    /** El exponente sin sesgo (−1022 en los subnormales); `null` en ±0, ±∞ y NaN. */
    val exponente: Int? get() = when (clase) {
        ClaseDouble.NORMAL -> campoExponente - ComaFlotante.SESGO
        ClaseDouble.SUBNORMAL -> 1 - ComaFlotante.SESGO
        else -> null
    }

    /** Los 64 bits como texto: signo, 11 de exponente y 52 de fracción. */
    val binario: String get() = java.lang.Long.toBinaryString(bits).padStart(64, '0')

    /** `0x3FB999999999999A`. */
    val hexadecimal: String get() = ComaFlotante.hex(bits)

    /** El valor decimal EXACTO del double (todo double finito es un decimal finito); `null` si no es finito. */
    val decimalExacto: String? get() = if (x.isFinite()) ComaFlotante.decimalExacto(x) else null
}

/** Las tres sumas de los mismos términos y la exacta (aritmética decimal sin redondeo, convertida al double más cercano). */
data class SumasComparadas(val n: Long, val ingenua: Double, val kahan: Double, val neumaier: Double, val exacta: BigDecimal) {
    /** El double más cercano a la suma exacta (redondeo correcto). */
    val exactaRedondeada: Double get() = exacta.toDouble()

    /** Error relativo de un resultado frente a la suma exacta (absoluto si la exacta es 0). */
    fun error(v: Double): Double {
        val d = BigDecimal(v).subtract(exacta).abs()
        return if (exacta.signum() == 0) d.toDouble() else d.divide(exacta.abs(), MathContext.DECIMAL64).toDouble()
    }
}

/** Una fila de la comparación de fórmulas: el x, el valor de cada fórmula (NaN si no está definida) y el error relativo de las dos primeras frente a la referencia. */
data class FilaFormulas(val x: Double, val f1: Double, val f2: Double, val referencia: Double) {
    val error1: Double get() = ComaFlotante.errorRelativo(f1, referencia)
    val error2: Double get() = ComaFlotante.errorRelativo(f2, referencia)
}

/**
 * Laboratorio de coma flotante (fase 21D; IEEE 754-2019; Goldberg, «What every computer scientist should know about floating-point
 * arithmetic», *ACM Computing Surveys* 23, 1991; Higham, *Accuracy and Stability of Numerical Algorithms*, 2.ª ed., cap. 2 a 4).
 *
 * - [anatomia]: signo, exponente y fracción en binario y en hexadecimal, la clase y el decimal exacto (`BigDecimal(double)`);
 * - [ulp], [siguiente], [anterior] y [distanciaUlps];
 * - [sumar]: suma ingenua, de Kahan y de Neumaier frente a la suma exacta;
 * - [comparar] y [condicion]: dos fórmulas equivalentes frente a una tercera que el usuario considera más exacta, y κ = |x·f′/f| con la
 *   derivada numérica de la 4A (κ·u es el error relativo que causa el redondeo del dato x por sí solo).
 */
object ComaFlotante {
    const val SESGO = 1023

    /** u = 2⁻⁵³, el redondeo unidad del double. */
    const val U = 1.1102230246251565E-16

    /** Un error relativo de 0 se dibuja aquí en la gráfica logarítmica. */
    const val SUELO_GRAFICA = 1e-17

    fun anatomia(x: Double): AnatomiaDouble {
        val b = java.lang.Double.doubleToRawLongBits(x)
        val signo = (b ushr 63).toInt()
        val campo = ((b ushr 52) and 0x7FF).toInt()
        val fraccion = b and 0xFFFFFFFFFFFFFL
        val clase = when {
            campo == 0x7FF -> if (fraccion == 0L) ClaseDouble.INFINITO else ClaseDouble.NAN
            campo == 0 -> if (fraccion == 0L) ClaseDouble.CERO else ClaseDouble.SUBNORMAL
            else -> ClaseDouble.NORMAL
        }
        return AnatomiaDouble(x, b, signo, campo, fraccion, clase)
    }

    fun hex(bits: Long): String = "0x" + java.lang.Long.toHexString(bits).uppercase().padStart(16, '0')

    /** El double con esos bits (`0x3FB999999999999A` o sin el `0x`), o `null` si el texto no son 16 cifras hexadecimales. */
    fun deHex(texto: String): Double? {
        val t = texto.trim().removePrefix("0x").removePrefix("0X").replace("_", "").replace(" ", "")
        if (t.length != 16 || t.any { java.lang.Character.digit(it, 16) < 0 }) return null
        return java.lang.Double.longBitsToDouble(java.math.BigInteger(t, 16).toLong()) // parseUnsignedLong es de API 26
    }

    fun decimalExacto(x: Double): String {
        require(x.isFinite()) { "solo los finitos tienen decimal exacto" }
        if (x == 0.0) return if (1.0 / x < 0) "-0" else "0"
        return BigDecimal(x).toPlainString()
    }

    /** La distancia entre dos doubles finitos en ulps (cuántos doubles hay entre ellos, con signo): 0.1 + 0.2 y 0.3 están a 1. */
    fun distanciaUlps(a: Double, b: Double): Long? {
        if (!a.isFinite() || !b.isFinite()) return null
        return try {
            Math.subtractExact(orden(b), orden(a))
        } catch (e: ArithmeticException) {
            null
        }
    }

    /** Los doubles en orden como enteros: los negativos se reflejan, así que −0 y +0 son el mismo 0. */
    private fun orden(x: Double): Long {
        val b = java.lang.Double.doubleToRawLongBits(x)
        return if (b < 0) Long.MIN_VALUE - b else b
    }

    fun ulp(x: Double): Double = Math.ulp(x)

    fun siguiente(x: Double): Double = Math.nextUp(x)

    /** El double anterior (`Math.nextDown` es de API 24 pero no de Java 6: se escribe con `nextUp`). */
    fun anterior(x: Double): Double = -Math.nextUp(-x)

    fun errorRelativo(v: Double, referencia: Double): Double = when {
        v.isNaN() || referencia.isNaN() -> Double.NaN
        v == referencia -> 0.0
        referencia == 0.0 -> abs(v)
        else -> abs(v - referencia) / abs(referencia)
    }

    /** Máximo de términos de [sumar]. */
    const val MAX_TERMINOS = 10_000_000L

    /**
     * Σ termino(k) para k = 1…n de tres maneras: ingenua (de izquierda a derecha), Kahan (1965) y Neumaier (1974), y la exacta con `BigDecimal`
     * (la suma de los valores exactos de los términos, sin redondear). 10⁶ veces 0.1: la ingenua da 100000,00000133288 y las compensadas
     * 100000 (el double más cercano a la exacta, 100000,0000000000055511151231257827…).
     */
    fun sumar(termino: (Long) -> Double, n: Long, ctx: ContextoCalculo): SumasComparadas {
        require(n in 1..MAX_TERMINOS) { "de 1 a $MAX_TERMINOS términos" }
        var ingenua = 0.0
        var kahan = 0.0
        var c = 0.0
        val neumaier = AcumuladorNeumaier()
        var exacta = BigDecimal.ZERO
        var ultimo = Double.NaN
        var ultimoExacto = BigDecimal.ZERO
        for (k in 1..n) {
            if (k and 4095L == 0L) { ctx.punto(); ctx.progreso(k.toDouble() / n, null) }
            val t = termino(k)
            ctx.contarEvaluaciones(1)
            if (!t.isFinite()) throw InterrupcionCalculo(ErrorNumerico.FuncionNoDefinida(k.toDouble(), "el término $k no es un número finito"))
            ingenua += t
            val y = t - c
            val s = kahan + y
            c = (s - kahan) - y
            kahan = s
            neumaier.sumar(t)
            // BigDecimal(t) es exacto pero caro: los términos repetidos (10⁶ veces 0.1) reutilizan el último
            if (t != ultimo || (t == 0.0 && 1.0 / t != 1.0 / ultimo)) { ultimo = t; ultimoExacto = BigDecimal(t) }
            exacta = exacta.add(ultimoExacto)
        }
        return SumasComparadas(n, ingenua, kahan, neumaier.total(), exacta)
    }

    /** [n] abscisas en [a, b] (0 < a < b), equiespaciadas en escala logarítmica. */
    fun barridoLogaritmico(a: Double, b: Double, n: Int): DoubleArray {
        require(a > 0.0 && b > a && n >= 2) { "barrido logarítmico: 0 < a < b y al menos 2 puntos" }
        val la = ln(a)
        val lb = ln(b)
        return DoubleArray(n) { i -> if (i == 0) a else if (i == n - 1) b else exp(la + (lb - la) * i / (n - 1)) }
    }

    /** Las dos fórmulas y la referencia en cada x. */
    fun comparar(f1: FuncionEscalar, f2: FuncionEscalar, referencia: FuncionEscalar, xs: DoubleArray, ctx: ContextoCalculo): List<FilaFormulas> =
        xs.map { x ->
            ctx.punto()
            ctx.contarEvaluaciones(3)
            FilaFormulas(x, f1.evaluar(x), f2.evaluar(x), referencia.evaluar(x))
        }

    /** κ(x) = |x·f′(x)/f(x)| con la derivada numérica de la 4A, o `null` si f(x) = 0 o la derivada no se puede calcular. */
    fun condicion(f: FuncionEscalar, x: Double, ctx: ContextoCalculo): Double? {
        val fx = f.evaluar(x)
        if (!fx.isFinite() || fx == 0.0) return null
        val d = (Derivacion.derivar(f, x, ParametrosDerivada(precision = 4), ctx) as? Resultado.Exito)?.valor?.valor ?: return null
        return abs(x * d / fx)
    }
}
