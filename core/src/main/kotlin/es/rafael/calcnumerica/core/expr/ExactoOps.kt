package es.rafael.calcnumerica.core.expr

import es.rafael.calcnumerica.core.plataforma.toDouble
import java.lang.Math
import es.rafael.calcnumerica.core.common.Exacto
import java.math.BigDecimal
import java.math.BigInteger
import java.math.MathContext

/**
 * Aritmética exacta de las etiquetas [Exacto]: racionales y múltiplos racionales de π con `Long`.
 * Cualquier resultado que no sea de esas dos formas (π², 1/π, 1/2 + π…) o que desborde `Long` da `null`:
 * se pierde la etiqueta, nunca el valor. Un operando `null` (sin exactitud conocida) da `null`, salvo que
 * el otro sea el 0 exacto en un producto (0·x = 0).
 */
internal object ExactoOps {
    private val PI_50 = BigDecimal("3.14159265358979323846264338327950288419716939937510")
    private val MC = MathContext(60)
    private const val DOS_53 = 9_007_199_254_740_992L

    private fun esCero(e: Exacto?) = e != null && e.num == 0L

    /** Ejecuta [cuerpo] devolviendo `null` si desborda `Long`. */
    private inline fun <T> sinDesbordar(cuerpo: () -> T?): T? = try {
        cuerpo()
    } catch (e: ArithmeticException) {
        null
    }

    fun negar(a: Exacto?): Exacto? = when (a) {
        null -> null
        is Exacto.Racional -> Exacto.racional(-a.num, a.den)
        is Exacto.MultiploDePi -> Exacto.multiploDePi(-a.num, a.den)
    }

    fun sumar(a: Exacto?, b: Exacto?): Exacto? {
        if (a == null || b == null) return null
        return sinDesbordar {
            when {
                a is Exacto.Racional && b is Exacto.Racional -> Exacto.racional(
                    Math.addExact(Math.multiplyExact(a.num, b.den), Math.multiplyExact(b.num, a.den)),
                    Math.multiplyExact(a.den, b.den),
                )
                a is Exacto.MultiploDePi && b is Exacto.MultiploDePi -> Exacto.multiploDePi(
                    Math.addExact(Math.multiplyExact(a.num, b.den), Math.multiplyExact(b.num, a.den)),
                    Math.multiplyExact(a.den, b.den),
                )
                esCero(a) -> b
                esCero(b) -> a
                else -> null
            }
        }
    }

    fun restar(a: Exacto?, b: Exacto?): Exacto? = sumar(a, negar(b))

    fun multiplicar(a: Exacto?, b: Exacto?): Exacto? {
        if (esCero(a) || esCero(b)) return Exacto.CERO
        if (a == null || b == null) return null
        return sinDesbordar {
            val n = Math.multiplyExact(a.num, b.num)
            val d = Math.multiplyExact(a.den, b.den)
            when {
                a is Exacto.Racional && b is Exacto.Racional -> Exacto.racional(n, d)
                a is Exacto.Racional || b is Exacto.Racional -> Exacto.multiploDePi(n, d)
                else -> null // π·π
            }
        }
    }

    fun dividir(a: Exacto?, b: Exacto?): Exacto? {
        if (esCero(b)) return null
        if (esCero(a)) return Exacto.CERO
        if (a == null || b == null) return null
        return sinDesbordar {
            val n = Math.multiplyExact(a.num, b.den)
            val d = Math.multiplyExact(a.den, b.num)
            when {
                a is Exacto.Racional && b is Exacto.Racional -> Exacto.racional(n, d)
                a is Exacto.MultiploDePi && b is Exacto.Racional -> Exacto.multiploDePi(n, d)
                a is Exacto.MultiploDePi && b is Exacto.MultiploDePi -> Exacto.racional(n, d)
                else -> null // racional / π
            }
        }
    }

    /** [a]^[n] con n entero (exponenciación por cuadrados). 0^0 = 1; 0 elevado a negativo no existe. */
    fun potenciaEntera(a: Exacto?, n: Long): Exacto? {
        if (a == null) return null
        if (n == 0L) return Exacto.UNO
        if (a is Exacto.MultiploDePi) return if (n == 1L) a else null
        if (a.num == 0L) return if (n > 0) Exacto.CERO else null
        return sinDesbordar {
            var num = BigInteger.ONE
            var den = BigInteger.ONE
            var bn = BigInteger.valueOf(a.num)
            var bd = BigInteger.valueOf(a.den)
            var k = if (n < 0) -n else n
            // BigInteger y comprobación del tamaño: un desbordamiento de Long da null sin lanzar nada
            while (k > 0) {
                if (k and 1L == 1L) {
                    num = num.multiply(bn)
                    den = den.multiply(bd)
                }
                k = k shr 1
                if (k > 0) {
                    bn = bn.multiply(bn)
                    bd = bd.multiply(bd)
                }
                if (num.bitLength() > 63 || den.bitLength() > 63 || bn.bitLength() > 126 || bd.bitLength() > 126) return@sinDesbordar null
            }
            if (n < 0) Exacto.racional(den.toLong(), num.toLong()) else Exacto.racional(num.toLong(), den.toLong())
        }
    }

    private fun raizEntera(n: Long): Long? {
        if (n < 0) return null
        val r = Math.sqrt(n.toDouble()).toLong()
        for (c in maxOf(0L, r - 1)..r + 1) {
            val cuadrado = try { Math.multiplyExact(c, c) } catch (e: ArithmeticException) { continue }
            if (cuadrado == n) return c
        }
        return null
    }

    /** √ de un racional no negativo que sea un cuadrado perfecto (numerador y denominador), o `null`. */
    fun raizExacta(a: Exacto?): Exacto? {
        if (a !is Exacto.Racional || a.num < 0) return null
        val p = raizEntera(a.num) ?: return null
        val q = raizEntera(a.den) ?: return null
        return Exacto.racional(p, q)
    }

    /** ⌊a⌋ de un racional (entero exacto); los múltiplos de π no son racionales: `null`. */
    fun piso(a: Exacto?): Exacto? =
        if (a is Exacto.Racional) Exacto.racional(Math.floorDiv(a.num, a.den), 1) else null

    fun techo(a: Exacto?): Exacto? = negar(piso(negar(a)))

    fun truncar(a: Exacto?): Exacto? = if (a != null && a.num < 0) techo(a) else piso(a)

    /** Redondeo al entero más cercano, los empates lejos del cero (2,5 → 3; −2,5 → −3). */
    fun redondear(a: Exacto?): Exacto? {
        if (a !is Exacto.Racional) return null
        return sinDesbordar {
            val doble = Math.multiplyExact(a.den, 2L)
            if (a.num >= 0) Exacto.racional(Math.floorDiv(Math.addExact(Math.multiplyExact(a.num, 2L), a.den), doble), 1)
            else Exacto.racional(-Math.floorDiv(Math.addExact(Math.multiplyExact(-a.num, 2L), a.den), doble), 1)
        }
    }

    /** Radianes → grados de un ángulo exacto (`π/6` → 30, 0 → 0); `null` si no es un múltiplo de π. */
    fun aGrados(a: Exacto?): Exacto? = when {
        a == null -> null
        a.num == 0L -> Exacto.CERO
        a is Exacto.MultiploDePi -> sinDesbordar { Exacto.racional(Math.multiplyExact(180L, a.num), a.den) }
        else -> null
    }

    /** Grados → radianes de un racional (30 → π/6, 0 → 0); `null` si no es un racional. */
    fun aRadianes(a: Exacto?): Exacto? = when {
        a == null -> null
        a.num == 0L -> Exacto.CERO
        a is Exacto.Racional -> sinDesbordar { Exacto.multiploDePi(a.num, Math.multiplyExact(a.den, 180L)) }
        else -> null
    }

    fun abs(a: Exacto?): Exacto? = if (a != null && a.num < 0) negar(a) else a

    /**
     * El literal decimal tal como se escribió, como racional exacto (`0.1` → 1/10, `1e-3` → 1/1000), o
     * `null` si no es un número o no cabe en `Long` (más de 18 decimales o magnitud ≥ 9,2·10¹⁸).
     */
    fun deTexto(texto: String): Exacto? {
        val decimal = try {
            BigDecimal(texto)
        } catch (e: NumberFormatException) {
            return null
        }
        val escala = decimal.scale()
        if (escala < -18 || escala > 18) return null
        val sinEscala = decimal.unscaledValue()
        val numerador = if (escala <= 0) sinEscala.multiply(BigInteger.TEN.pow(-escala)) else sinEscala
        val denominador = if (escala > 0) BigInteger.TEN.pow(escala) else BigInteger.ONE
        if (numerador.bitLength() > 63 || denominador.bitLength() > 63) return null
        return Exacto.racional(numerador.toLong(), denominador.toLong())
    }

    /** El `Double` más cercano al valor exacto, con un solo redondeo (π con 50 dígitos). */
    fun valor(e: Exacto): Double = when (e) {
        is Exacto.Racional ->
            if (Math.abs(e.num) <= DOS_53 && e.den <= DOS_53) {
                e.num.toDouble() / e.den.toDouble() // dos operandos exactos: una sola división redondeada
            } else {
                BigDecimal(e.num).divide(BigDecimal(e.den), MC).toDouble()
            }
        is Exacto.MultiploDePi -> PI_50.multiply(BigDecimal(e.num)).divide(BigDecimal(e.den), MC).toDouble()
    }
}
