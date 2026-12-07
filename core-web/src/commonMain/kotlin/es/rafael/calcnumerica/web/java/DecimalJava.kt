package es.rafael.calcnumerica.web.java

/** `java.math.RoundingMode`: los ocho modos de redondeo, con los mismos nombres. */
enum class RedondeoJava { UP, DOWN, CEILING, FLOOR, HALF_UP, HALF_DOWN, HALF_EVEN, UNNECESSARY }

/** `java.math.MathContext`: cifras significativas ([precision], 0 = sin límite) y modo de redondeo (por omisión, HALF_UP). */
class ContextoJava(val precision: Int, val roundingMode: RedondeoJava = RedondeoJava.HALF_UP) {
    init {
        if (precision < 0) throw IllegalArgumentException("Digits < 0")
    }

    override fun equals(other: Any?) = other is ContextoJava && precision == other.precision && roundingMode == other.roundingMode
    override fun hashCode() = roundingMode.hashCode() * 59 + precision
    override fun toString() = "precision=$precision roundingMode=$roundingMode"

    companion object {
        val UNLIMITED = ContextoJava(0, RedondeoJava.HALF_UP)
        val DECIMAL32 = ContextoJava(7, RedondeoJava.HALF_EVEN)
        val DECIMAL64 = ContextoJava(16, RedondeoJava.HALF_EVEN)
        val DECIMAL128 = ContextoJava(34, RedondeoJava.HALF_EVEN)
    }
}

/**
 * `java.math.BigDecimal` para la web: un entero [intVal] y una escala (valor = intVal × 10^−escala), con la MISMA semántica que el de Java
 * en todo lo que usa el motor, escala incluida (2,0 ≠ 2,00 para `equals`; `compareTo` los iguala). Los algoritmos son los de la
 * especificación de Java (y su implementación de referencia): la división con contexto normaliza las mantisas, divide y redondea a la
 * precisión, y si la división es exacta quita ceros hasta la escala «preferida» (la del dividendo menos la del divisor); `toString` usa la
 * notación científica si la escala es negativa o el exponente ajustado es menor que −6. Lo comprueba `DecimalJavaTest` frente al de Java.
 */
class DecimalJava(private val intVal: EnteroJava, private val escala: Int) : Number(), Comparable<DecimalJava> {
    constructor(texto: String) : this(leer(texto))
    constructor(x: Double) : this(exacto(x))
    constructor(v: Int) : this(EnteroJava.valueOf(v.toLong()), 0)
    constructor(v: Long) : this(EnteroJava.valueOf(v), 0)
    constructor(v: EnteroJava) : this(v, 0)
    private constructor(p: Pair<EnteroJava, Int>) : this(p.first, p.second)

    fun unscaledValue() = intVal
    fun scale() = escala
    fun signum() = intVal.signum()

    /** Cifras del entero (el cero tiene una). */
    fun precision(): Int = cifras(intVal)

    fun add(o: DecimalJava): DecimalJava = when {
        escala == o.escala -> DecimalJava(intVal.add(o.intVal), escala)
        escala < o.escala -> DecimalJava(intVal.multiply(diez(o.escala - escala)).add(o.intVal), o.escala)
        else -> DecimalJava(intVal.add(o.intVal.multiply(diez(escala - o.escala))), escala)
    }

    fun subtract(o: DecimalJava) = add(o.negate())

    /**
     * Suma redondeada a las cifras de [mc]. Si un sumando es cero, el resultado es el otro redondeado, con la escala más cercana a la
     * preferida (la mayor de las dos) que quepa en la precisión.
     */
    fun add(o: DecimalJava, mc: ContextoJava): DecimalJava {
        if (mc.precision == 0) return add(o)
        val ceroA = signum() == 0
        val ceroB = o.signum() == 0
        if (ceroA || ceroB) {
            val preferida = maxOf(escala, o.escala)
            if (ceroA && ceroB) return DecimalJava(EnteroJava.ZERO, preferida)
            val r = redondear(if (ceroA) o else this, mc)
            return when {
                r.escala == preferida -> r
                r.escala > preferida -> quitarCeros(r.intVal, r.escala, preferida.toLong())
                else -> {
                    val margen = mc.precision - r.precision()
                    val falta = preferida - r.escala
                    if (margen >= falta) r.setScale(preferida) else r.setScale(r.escala + margen)
                }
            }
        }
        return redondear(add(o), mc)
    }

    fun subtract(o: DecimalJava, mc: ContextoJava) = add(o.negate(), mc)

    fun multiply(o: DecimalJava, mc: ContextoJava): DecimalJava = if (mc.precision == 0) multiply(o) else redondear(multiply(o), mc)

    /** Potencia con precisión (algoritmo X3.274 de Java: cuadrados y productos con unas cifras de guarda, y el resultado redondeado). */
    fun pow(n: Int, mc: ContextoJava): DecimalJava {
        if (mc.precision == 0) return pow(n)
        if (n < -999_999_999 || n > 999_999_999) throw ArithmeticException("Invalid operation")
        if (n == 0) return ONE
        var mag = kotlin.math.abs(n)
        val longitud = mag.toString().length
        if (longitud > mc.precision) throw ArithmeticException("Invalid operation")
        val trabajo = ContextoJava(mc.precision + longitud + 1, mc.roundingMode)
        var acc = ONE
        var visto = false
        var i = 1
        while (true) {
            mag += mag
            if (mag < 0) {
                visto = true
                acc = acc.multiply(this, trabajo)
            }
            if (i == 31) break
            if (visto) acc = acc.multiply(acc, trabajo)
            i++
        }
        if (n < 0) acc = ONE.divide(acc, trabajo)
        return redondear(acc, mc)
    }
    fun multiply(o: DecimalJava) = DecimalJava(intVal.multiply(o.intVal), escalaValida(escala.toLong() + o.escala))
    fun negate() = DecimalJava(intVal.negate(), escala)
    fun abs() = if (signum() < 0) negate() else this
    fun min(o: DecimalJava) = if (compareTo(o) <= 0) this else o
    fun max(o: DecimalJava) = if (compareTo(o) >= 0) this else o
    fun ulp() = DecimalJava(EnteroJava.ONE, escala)

    fun pow(n: Int): DecimalJava {
        if (n < 0 || n > 999_999_999) throw ArithmeticException("Invalid operation")
        return DecimalJava(intVal.pow(n), escalaValida(escala.toLong() * n))
    }

    fun movePointLeft(n: Int): DecimalJava {
        val r = DecimalJava(intVal, escalaValida(escala.toLong() + n))
        return if (r.escala < 0) r.setScale(0, RedondeoJava.UNNECESSARY) else r
    }

    fun movePointRight(n: Int): DecimalJava {
        val r = DecimalJava(intVal, escalaValida(escala.toLong() - n))
        return if (r.escala < 0) r.setScale(0, RedondeoJava.UNNECESSARY) else r
    }

    fun setScale(nueva: Int): DecimalJava = setScale(nueva, RedondeoJava.UNNECESSARY)

    /** Misma cantidad con [nueva] escala: añade ceros, o divide por la potencia de diez y redondea con [modo]. */
    fun setScale(nueva: Int, modo: RedondeoJava): DecimalJava = when {
        nueva == escala -> this
        signum() == 0 -> DecimalJava(EnteroJava.ZERO, nueva)
        nueva > escala -> DecimalJava(intVal.multiply(diez(nueva - escala)), nueva)
        else -> dividirYRedondear(intVal, diez(escala - nueva), nueva, modo, nueva.toLong())
    }

    fun round(mc: ContextoJava): DecimalJava = redondear(this, mc)

    fun stripTrailingZeros(): DecimalJava = if (signum() == 0) ZERO else quitarCeros(intVal, escala, Long.MIN_VALUE)

    fun toBigInteger(): EnteroJava = setScale(0, RedondeoJava.DOWN).intVal
    fun toBigIntegerExact(): EnteroJava = setScale(0, RedondeoJava.UNNECESSARY).intVal

    /** División exacta (o `ArithmeticException` si el cociente no tiene expresión decimal finita). */
    fun divide(o: DecimalJava): DecimalJava {
        if (o.signum() == 0) throw ArithmeticException(if (signum() == 0) "Division undefined" else "Division by zero")
        val preferida = saturar(escala.toLong() - o.escala)
        if (signum() == 0) return DecimalJava(EnteroJava.ZERO, preferida)
        val mc = ContextoJava(minOf(precision().toLong() + (10L * o.precision() + 2) / 3, Int.MAX_VALUE.toLong()).toInt(), RedondeoJava.UNNECESSARY)
        val q = try {
            divide(o, mc)
        } catch (e: ArithmeticException) {
            throw ArithmeticException("Non-terminating decimal expansion; no exact representable decimal result.")
        }
        return if (preferida > q.escala) q.setScale(preferida, RedondeoJava.UNNECESSARY) else q
    }

    /** División redondeada a las cifras de [mc]; si es exacta, sin ceros de más hasta la escala preferida. */
    fun divide(o: DecimalJava, mc: ContextoJava): DecimalJava {
        val mcp = mc.precision
        if (mcp == 0) return divide(o)
        val preferida = escala.toLong() - o.escala
        if (o.signum() == 0) throw ArithmeticException(if (signum() == 0) "Division undefined" else "Division by zero")
        if (signum() == 0) return DecimalJava(EnteroJava.ZERO, saturar(preferida))
        val xp = precision()
        var yp = o.precision()
        // mantisas normalizadas a [0,1, 1): si la del dividendo es mayor, el cociente tiene una cifra entera más
        if (compararNormalizadas(intVal, xp, o.intVal, yp) > 0) yp -= 1
        val scl = escalaValida(preferida + yp - xp + mcp)
        val q = if (mcp.toLong() + yp - xp > 0) {
            val sube = escalaValida(mcp.toLong() + yp - xp)
            dividirYRedondear(intVal.multiply(diez(sube)), o.intVal, scl, mc.roundingMode, preferida)
        } else {
            val nuevaEscala = escalaValida(xp.toLong() - mcp)
            val sube = escalaValida(nuevaEscala.toLong() - yp)
            dividirYRedondear(intVal, o.intVal.multiply(diez(sube)), scl, mc.roundingMode, preferida)
        }
        return redondear(q, mc)
    }

    /** División con el resultado a [escalaR] decimales, redondeada con [modo]. */
    fun divide(o: DecimalJava, escalaR: Int, modo: RedondeoJava): DecimalJava {
        if (o.signum() == 0) throw ArithmeticException(if (signum() == 0) "Division undefined" else "Division by zero")
        return if (escalaR.toLong() + o.escala > escala) {
            val sube = escalaValida(escalaR.toLong() + o.escala - escala)
            dividirYRedondear(intVal.multiply(diez(sube)), o.intVal, escalaR, modo, escalaR.toLong())
        } else {
            val sube = escalaValida(escala.toLong() - escalaR - o.escala)
            dividirYRedondear(intVal, o.intVal.multiply(diez(sube)), escalaR, modo, escalaR.toLong())
        }
    }

    fun divide(o: DecimalJava, modo: RedondeoJava): DecimalJava = divide(o, escala, modo)

    /** La parte entera del cociente, con la escala preferida (o la mínima que la represente). */
    fun divideToIntegralValue(o: DecimalJava): DecimalJava {
        val preferida = saturar(escala.toLong() - o.escala)
        if (compararMagnitud(o) < 0) return DecimalJava(EnteroJava.ZERO, preferida)
        if (signum() == 0 && o.signum() != 0) return setScale(preferida, RedondeoJava.UNNECESSARY)
        val maxCifras = minOf(precision().toLong() + (10L * o.precision() + 2) / 3 + kotlin.math.abs(escala.toLong() - o.escala) + 2, Int.MAX_VALUE.toLong()).toInt()
        var q = divide(o, ContextoJava(maxCifras, RedondeoJava.DOWN))
        if (q.escala > 0) {
            q = q.setScale(0, RedondeoJava.DOWN)
            q = quitarCeros(q.intVal, q.escala, preferida.toLong())
        }
        if (q.escala < preferida) q = q.setScale(preferida, RedondeoJava.UNNECESSARY)
        return q
    }

    fun remainder(o: DecimalJava): DecimalJava = subtract(divideToIntegralValue(o).multiply(o))

    override fun compareTo(other: DecimalJava): Int {
        if (escala == other.escala) return intVal.compareTo(other.intVal)
        val sx = signum()
        val sy = other.signum()
        if (sx != sy) return if (sx > sy) 1 else -1
        if (sx == 0) return 0
        val c = compararMagnitud(other)
        return if (sx > 0) c else -c
    }

    private fun compararMagnitud(o: DecimalJava): Int {
        val a = intVal.abs()
        val b = o.intVal.abs()
        return when {
            escala == o.escala -> a.compareTo(b)
            escala < o.escala -> a.multiply(diez(o.escala - escala)).compareTo(b)
            else -> a.compareTo(b.multiply(diez(escala - o.escala)))
        }
    }

    override fun equals(other: Any?) = other is DecimalJava && escala == other.escala && intVal == other.intVal
    override fun hashCode() = 31 * intVal.hashCode() + escala

    /** Como `BigDecimal.toString`: notación científica si la escala es negativa o el exponente ajustado es menor que −6. */
    override fun toString(): String {
        if (escala == 0) return intVal.toString()
        val coef = intVal.abs().toString()
        val ajustado = -escala.toLong() + (coef.length - 1)
        val sb = StringBuilder()
        if (signum() < 0) sb.append('-')
        if (escala >= 0 && ajustado >= -6) {
            val relleno = escala - coef.length
            if (relleno >= 0) {
                sb.append("0.")
                repeat(relleno) { sb.append('0') }
                sb.append(coef)
            } else {
                sb.append(coef, 0, -relleno).append('.').append(coef, -relleno, coef.length)
            }
        } else {
            sb.append(coef[0])
            if (coef.length > 1) sb.append('.').append(coef, 1, coef.length)
            if (ajustado != 0L) {
                sb.append('E')
                if (ajustado > 0) sb.append('+')
                sb.append(ajustado)
            }
        }
        return sb.toString()
    }

    /** Sin exponente nunca. */
    fun toPlainString(): String {
        if (escala == 0) return intVal.toString()
        if (escala < 0) {
            if (signum() == 0) return "0"
            return intVal.toString() + "0".repeat(-escala)
        }
        val cifras = intVal.abs().toString()
        val punto = cifras.length - escala
        val signo = if (signum() < 0) "-" else ""
        return when {
            punto == 0 -> signo + "0." + cifras
            punto > 0 -> signo + cifras.substring(0, punto) + "." + cifras.substring(punto)
            else -> signo + "0." + "0".repeat(-punto) + cifras
        }
    }

    /** El Double más cercano (empate al par), como `BigDecimal.doubleValue`. */
    override fun toDouble(): Double {
        if (signum() == 0) return 0.0
        if (escala == 0) return intVal.toDouble()
        if (escala < 0) {
            // un entero con ceros detrás: exacto y luego redondeado una sola vez (∞ si se pasa de largo)
            if (cifras(intVal) - escala.toLong() > 310) return if (signum() > 0) Double.POSITIVE_INFINITY else Double.NEGATIVE_INFINITY
            return intVal.multiply(diez(-escala)).toDouble()
        }
        val d = decimalADouble(intVal.abs(), escala)
        return if (signum() < 0) -d else d
    }

    override fun toFloat(): Float = toDouble().toFloat()

    override fun toLong(): Long = toBigInteger().toLong()
    override fun toInt(): Int = toBigInteger().toInt()
    override fun toShort(): Short = toLong().toShort()
    override fun toByte(): Byte = toLong().toByte()

    // los operadores que Kotlin da al BigDecimal de Java (la división, con la escala del dividendo y HALF_EVEN)
    operator fun plus(o: DecimalJava) = add(o)
    operator fun minus(o: DecimalJava) = subtract(o)
    operator fun times(o: DecimalJava) = multiply(o)
    operator fun div(o: DecimalJava) = divide(o, RedondeoJava.HALF_EVEN)
    operator fun rem(o: DecimalJava) = remainder(o)
    operator fun unaryMinus() = negate()
    operator fun inc() = add(ONE)
    operator fun dec() = subtract(ONE)

    companion object {
        val ZERO = DecimalJava(EnteroJava.ZERO, 0)
        val ONE = DecimalJava(EnteroJava.ONE, 0)
        val TWO = DecimalJava(EnteroJava.TWO, 0)
        val TEN = DecimalJava(EnteroJava.TEN, 0)

        fun valueOf(v: Long) = DecimalJava(EnteroJava.valueOf(v), 0)
        fun valueOf(v: Long, escala: Int) = DecimalJava(EnteroJava.valueOf(v), escala)

        /** Como `BigDecimal.valueOf(double)`: a partir de su texto de Java (`Double.toString`), no de su valor binario exacto. */
        fun valueOf(x: Double) = DecimalJava(textoDoubleJava(x))

        private val potencias = HashMap<Int, EnteroJava>()

        /** 10ⁿ (n ≥ 0). */
        internal fun diez(n: Int): EnteroJava = if (n < 64) potencias.getOrPut(n) { EnteroJava.TEN.pow(n) } else EnteroJava.TEN.pow(n)

        /** Cifras decimales de |x| (una para el cero). */
        internal fun cifras(x: EnteroJava): Int = if (x.signum() == 0) 1 else x.abs().toString().length

        private fun escalaValida(v: Long): Int {
            if (v > Int.MAX_VALUE) throw ArithmeticException("Underflow")
            if (v < Int.MIN_VALUE) throw ArithmeticException("Overflow")
            return v.toInt()
        }

        private fun saturar(v: Long): Int = v.coerceIn(Int.MIN_VALUE.toLong(), Int.MAX_VALUE.toLong()).toInt()

        /** Compara x/10^xp con y/10^yp (las mantisas en [0,1, 1)). */
        private fun compararNormalizadas(x: EnteroJava, xp: Int, y: EnteroJava, yp: Int): Int {
            val d = xp - yp
            return when {
                d < 0 -> x.abs().multiply(diez(-d)).compareTo(y.abs())
                d > 0 -> x.abs().compareTo(y.abs().multiply(diez(d)))
                else -> x.abs().compareTo(y.abs())
            }
        }

        /**
         * dividendo / divisor como entero con [escala], redondeado con [modo] según el resto; si la división es exacta y la escala no es la
         * [preferida], quita ceros finales hasta ella.
         */
        private fun dividirYRedondear(dividendo: EnteroJava, divisor: EnteroJava, escala: Int, modo: RedondeoJava, preferida: Long): DecimalJava {
            val qr = dividendo.abs().divideAndRemainder(divisor.abs())
            var q = qr[0]
            val r = qr[1]
            val signo = if (dividendo.signum() != divisor.signum()) -1 else 1
            if (r.signum() != 0) {
                if (subir(modo, signo, r.shiftLeft(1).compareTo(divisor.abs()), q.testBit(0))) q = q.add(EnteroJava.ONE)
                return DecimalJava(if (signo < 0) q.negate() else q, escala)
            }
            val v = if (signo < 0) q.negate() else q
            return if (preferida != escala.toLong()) quitarCeros(v, escala, preferida) else DecimalJava(v, escala)
        }

        /** Si hay que sumar uno al cociente truncado: [medio] compara el doble del resto con el divisor. */
        private fun subir(modo: RedondeoJava, signo: Int, medio: Int, impar: Boolean): Boolean = when (modo) {
            RedondeoJava.UNNECESSARY -> throw ArithmeticException("Rounding necessary")
            RedondeoJava.UP -> true
            RedondeoJava.DOWN -> false
            RedondeoJava.CEILING -> signo > 0
            RedondeoJava.FLOOR -> signo < 0
            else -> when {
                medio < 0 -> false
                medio > 0 -> true
                modo == RedondeoJava.HALF_DOWN -> false
                modo == RedondeoJava.HALF_UP -> true
                else -> impar
            }
        }

        /** Quita ceros finales de [v] mientras la escala sea mayor que [preferida] (y |v| ≥ 10). */
        private fun quitarCeros(v: EnteroJava, escala: Int, preferida: Long): DecimalJava {
            var u = v
            var s = escala
            while (u.abs() >= EnteroJava.TEN && s > preferida) {
                if (u.testBit(0)) break
                val qr = u.divideAndRemainder(EnteroJava.TEN)
                if (qr[1].signum() != 0) break
                u = qr[0]
                s = escalaValida(s.toLong() - 1)
            }
            return DecimalJava(u, s)
        }

        /** A lo sumo las cifras de [mc], quitando las que sobran con su modo de redondeo (`doRound` de Java). */
        private fun redondear(v: DecimalJava, mc: ContextoJava): DecimalJava {
            val mcp = mc.precision
            if (mcp <= 0) return v
            var u = v.intVal
            var s = v.escala
            var quitar = cifras(u) - mcp
            if (quitar <= 0) return v
            while (quitar > 0) {
                s = escalaValida(s.toLong() - quitar)
                u = dividirYRedondear(u, diez(quitar), 0, mc.roundingMode, 0).intVal
                quitar = cifras(u) - mcp
            }
            return DecimalJava(u, s)
        }

        /** Como `new BigDecimal(String)`: signo, cifras con un punto como mucho y exponente opcional (e/E), sin espacios. */
        private fun leer(t: String): Pair<EnteroJava, Int> {
            var i = 0
            val n = t.length
            if (n == 0) throw NumberFormatException("Empty")
            var negativo = false
            if (t[0] == '-' || t[0] == '+') {
                negativo = t[0] == '-'
                i++
            }
            val cifras = StringBuilder()
            var decimales = 0
            var punto = false
            while (i < n && t[i] != 'e' && t[i] != 'E') {
                val c = t[i]
                when {
                    c == '.' -> {
                        if (punto) throw NumberFormatException("Character array contains more than one decimal point.")
                        punto = true
                    }
                    c.isDigit() -> {
                        cifras.append(c.digitToInt())
                        if (punto) decimales++
                    }
                    else -> throw NumberFormatException("Character $c is neither a decimal digit number, decimal point, nor \"e\" notation exponential mark.")
                }
                i++
            }
            if (cifras.isEmpty()) throw NumberFormatException("No digits found.")
            var exponente = 0L
            if (i < n) {
                i++
                if (i >= n) throw NumberFormatException("No exponent digits.")
                var negExp = false
                if (t[i] == '-' || t[i] == '+') {
                    negExp = t[i] == '-'
                    i++
                }
                if (i >= n) throw NumberFormatException("No exponent digits.")
                while (i < n) {
                    val c = t[i]
                    if (!c.isDigit()) throw NumberFormatException("Exponent contains a non-digit character.")
                    exponente = exponente * 10 + c.digitToInt()
                    if (exponente > Int.MAX_VALUE.toLong() + 1) throw NumberFormatException("Exponent overflow.")
                    i++
                }
                if (negExp) exponente = -exponente
            }
            val escala = decimales - exponente
            if (escala > Int.MAX_VALUE || escala < Int.MIN_VALUE) throw NumberFormatException("Scale out of range.")
            val u = EnteroJava(cifras.toString())
            return (if (negativo) u.negate() else u) to escala.toInt()
        }

        /** Como `new BigDecimal(double)`: el valor binario EXACTO, con la menor escala que lo representa. */
        private fun exacto(x: Double): Pair<EnteroJava, Int> {
            if (x.isNaN() || x.isInfinite()) throw NumberFormatException("Infinite or NaN")
            val bits = x.toRawBits()
            val signo = if (bits < 0) -1 else 1
            var exp = ((bits shr 52) and 0x7FF).toInt()
            var mant = if (exp == 0) (bits and 0xFFFFFFFFFFFFFL) shl 1 else (bits and 0xFFFFFFFFFFFFFL) or (1L shl 52)
            exp -= 1075
            if (mant == 0L) return EnteroJava.ZERO to 0
            while (mant and 1L == 0L) {
                mant = mant shr 1
                exp++
            }
            val m = EnteroJava.valueOf(mant * signo)
            return when {
                exp == 0 -> m to 0
                exp < 0 -> m.multiply(EnteroJava.valueOf(5).pow(-exp)) to -exp
                else -> m.multiply(EnteroJava.TWO.pow(exp)) to 0
            }
        }

        /**
         * u × 10^−escala (u > 0, escala > 0) como el Double más cercano (empate al par): el cociente con al menos 66 bits y un bit pegajoso
         * por el resto, redondeado a 53 bits (o al último bit de los subnormales).
         */
        internal fun decimalADouble(u: EnteroJava, escala: Int): Double {
            // atajo exacto (como Java): enteros de hasta 52 bits entre potencias de diez exactas
            if (u.bitLength() <= 52 && escala in 1..22) return u.toLong().toDouble() / POTENCIAS_DIEZ[escala]
            val cifrasU = cifras(u)
            if (cifrasU - escala.toLong() > 310) return Double.POSITIVE_INFINITY
            if (cifrasU - escala.toLong() < -325) return 0.0
            val d = diez(escala)
            var k = maxOf(0, 66 + d.bitLength() - u.bitLength())
            var qr = u.shiftLeft(k).divideAndRemainder(d)
            var q = qr[0]
            var pegajoso = qr[1].signum() != 0
            val e2 = q.bitLength() - 1 - k
            if (e2 < -1022) {
                // subnormal: el último bit vale 2^−1074; se calcula con 3 bits de guarda
                k = 1074 + 3
                qr = u.shiftLeft(k).divideAndRemainder(d)
                q = qr[0]
                pegajoso = qr[1].signum() != 0
                val m = redondearPar(q, 3, pegajoso)
                return Double.fromBits(m.toLong())
            }
            val corte = q.bitLength() - 53
            var m = redondearPar(q, corte, pegajoso)
            var exp2 = e2
            if (m.bitLength() > 53) {
                m = m.shiftRight(1)
                exp2++
            }
            if (exp2 > 1023) return Double.POSITIVE_INFINITY
            return Double.fromBits(((exp2 + 1023).toLong() shl 52) or (m.toLong() and 0xFFFFFFFFFFFFFL))
        }

        /** Quita los [corte] bits bajos de [q] redondeando al más cercano, empate al par ([pegajoso]: hay más bits no nulos por debajo). */
        private fun redondearPar(q: EnteroJava, corte: Int, pegajoso: Boolean): EnteroJava {
            val m = q.shiftRight(corte)
            val bajo = q.subtract(m.shiftLeft(corte))
            val medio = EnteroJava.ONE.shiftLeft(corte - 1)
            val c = bajo.compareTo(medio)
            return if (c > 0 || (c == 0 && (pegajoso || m.testBit(0)))) m.add(EnteroJava.ONE) else m
        }

        private val POTENCIAS_DIEZ = DoubleArray(23) { var p = 1.0; repeat(it) { p *= 10.0 }; p }
    }
}

/** `Double.toString` de Java (los dígitos más cortos que identifican el número, con el formato de Java): en la JVM, el suyo. */
expect fun textoDoubleJava(x: Double): String
