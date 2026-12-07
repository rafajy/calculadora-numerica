package es.rafael.calcnumerica.core.expr

import es.rafael.calcnumerica.core.plataforma.toDouble
import java.lang.Math
import es.rafael.calcnumerica.core.common.Exacto
import java.math.BigDecimal
import java.math.MathContext

/** Un valor y, si es racional, su etiqueta exacta. */
internal data class ValorExacto(val valor: Double, val exacto: Exacto?)

/**
 * Seno, coseno y tangente EXACTOS de los múltiplos de π/12 (0°, 15°, 30°, 45°, 60°, 75°, 90° y sus
 * simétricos), con las raíces √2, √3 y √6 calculadas a 60 dígitos y redondeadas una sola vez a double:
 * `sin(π) = 0`, `cos(π/2) = 0`, `sin(π/6) = 1/2`, `sin(π/4) = √2/2 = 0.7071067811865476`… Así no hay que
 * fiarse de que `Math.sin(Math.PI)` (que es sin del double más cercano a π, no de π) dé 1,2·10⁻¹⁶.
 *
 * El ángulo es `k·π/12`, con k entero cualquiera (se reduce módulo 24; la tangente, módulo 12).
 */
internal object TablaExacta {
    private val MC = MathContext(60)

    /** √[n] a 60 dígitos por Newton (BigDecimal.sqrt no existe en Java 8, el máximo que admite Android 7). */
    private fun raiz(n: Int): BigDecimal {
        val a = BigDecimal(n)
        var x = BigDecimal(Math.sqrt(n.toDouble()))
        repeat(8) { x = x.add(a.divide(x, MC)).divide(BigDecimal(2), MC) }
        return x
    }

    private val R2 = raiz(2)
    private val R3 = raiz(3)
    private val R6 = raiz(6)
    private val CUATRO = BigDecimal(4)
    private val DOS = BigDecimal(2)

    private class Base(val valor: BigDecimal, val exacto: Exacto?)

    /** sin(mπ/12) para m = 0..6 (de 0° a 90°). */
    private val SENO_BASE: List<Base> = listOf(
        Base(BigDecimal.ZERO, Exacto.CERO),
        Base(R6.subtract(R2).divide(CUATRO, MC), null),
        Base(BigDecimal("0.5"), Exacto.Racional(1, 2)),
        Base(R2.divide(DOS, MC), null),
        Base(R3.divide(DOS, MC), null),
        Base(R6.add(R2).divide(CUATRO, MC), null),
        Base(BigDecimal.ONE, Exacto.UNO),
    )

    /** tan(mπ/12) para m = 0..5 (el 6 es un polo). */
    private val TANGENTE_BASE: List<Base> = listOf(
        Base(BigDecimal.ZERO, Exacto.CERO),
        Base(DOS.subtract(R3), null),
        Base(R3.divide(BigDecimal(3), MC), null),
        Base(BigDecimal.ONE, Exacto.UNO),
        Base(R3, null),
        Base(DOS.add(R3), null),
    )

    private fun valor(b: Base, negativo: Boolean): ValorExacto {
        val v = b.valor.toDouble()
        return if (negativo) ValorExacto(if (v == 0.0) 0.0 else -v, ExactoOps.negar(b.exacto)) else ValorExacto(v, b.exacto)
    }

    private fun modulo(k: Long, n: Long): Int = Math.floorMod(k, n).toInt()

    fun sin(k: Long): ValorExacto {
        val m = modulo(k, 24)
        return when {
            m <= 6 -> valor(SENO_BASE[m], false)
            m <= 12 -> valor(SENO_BASE[12 - m], false)
            else -> valor(SENO_BASE[if (m - 12 <= 6) m - 12 else 24 - m], true)
        }
    }

    fun cos(k: Long): ValorExacto = sin(k + 6)

    /** `null` en los polos (π/2 + nπ). */
    fun tan(k: Long): ValorExacto? {
        val m = modulo(k, 12)
        return when {
            m == 6 -> null
            m <= 5 -> valor(TANGENTE_BASE[m], false)
            else -> valor(TANGENTE_BASE[12 - m], true)
        }
    }

    /** El k tal que [angulo] = k·π/12, o `null` si no es un múltiplo de π/12 (o no es un ángulo exacto). */
    fun doceavos(angulo: Exacto): Long? {
        if (angulo.num == 0L) return 0L
        if (angulo !is Exacto.MultiploDePi) return null
        val producto = try {
            Math.multiplyExact(12L, angulo.num)
        } catch (e: ArithmeticException) {
            return null
        }
        return if (producto % angulo.den == 0L) producto / angulo.den else null
    }
}
