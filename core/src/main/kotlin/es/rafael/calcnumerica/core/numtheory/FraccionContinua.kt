package es.rafael.calcnumerica.core.numtheory

import es.rafael.calcnumerica.core.plataforma.toDouble
import java.math.BigDecimal
import java.math.BigInteger

/** Una fracción p/q en forma canónica: q > 0 y mcd(p, q) = 1. */
data class Fraccion(val p: BigInteger, val q: BigInteger) {
    init {
        require(q.signum() > 0 && p.gcd(q) == BigInteger.ONE || (p.signum() == 0 && q == BigInteger.ONE)) { "fracción no canónica: $p/$q" }
    }

    /** p/q como double: con p y q exactos en double, una sola división IEEE (correctamente redondeada); si no, con 40 cifras. */
    fun aDouble(): Double =
        if (p.bitLength() <= 53 && q.bitLength() <= 53) p.toDouble() / q.toDouble()
        else BigDecimal(p).divide(BigDecimal(q), java.math.MathContext(40)).toDouble()

    override fun toString(): String = if (q == BigInteger.ONE) p.toString() else "$p/$q"

    companion object {
        fun de(p: BigInteger, q: BigInteger): Fraccion {
            require(q.signum() != 0) { "denominador nulo" }
            val g = p.gcd(q).let { if (it.signum() == 0) BigInteger.ONE else it }
            val s = if (q.signum() < 0) BigInteger.ONE.negate() else BigInteger.ONE
            return Fraccion(p.divide(g).multiply(s), q.divide(g).multiply(s))
        }

        /** El valor EXACTO de un double finito (todo double es m·2ᵉ, un racional): 0.1 es 3602879701896397/36028797018963968. */
        fun deDouble(x: Double): Fraccion {
            require(x.isFinite()) { "el número no es finito" }
            val d = BigDecimal(x)
            return if (d.scale() <= 0) Fraccion(d.toBigIntegerExact(), BigInteger.ONE) else de(d.unscaledValue(), BigInteger.TEN.pow(d.scale()))
        }
    }
}

/** Un término aₖ de la fracción continua y su convergente pₖ/qₖ. */
data class Convergente(val k: Int, val termino: BigInteger, val p: BigInteger, val q: BigInteger)

/** La mejor aproximación racional con denominador acotado y su diferencia con x. */
data class AproximacionRacional(val fraccion: Fraccion, val exacta: Boolean)

/**
 * **Fracciones continuas** (fase 21C; Khinchin, *Continued fractions*, 1964; Hardy y Wright, cap. X): x = a₀ + 1/(a₁ + 1/(a₂ + …)) con
 * a₀ = ⌊x⌋ y aₖ ≥ 1, y sus convergentes pₖ/qₖ (pₖ = aₖpₖ₋₁ + pₖ₋₂, qₖ = aₖqₖ₋₁ + qₖ₋₂). Todo con aritmética entera exacta sobre el valor
 * racional de x: un double se expande tal cual está guardado (√2 da [1; 2, 2, 2…] durante unos 20 términos y luego lo que dicta el
 * redondeo), y una fracción o un decimal escritos en el módulo se expanden exactamente (0.1 → [0; 10]).
 */
object FraccionContinua {
    /** Hasta [maximo] términos y convergentes de [x] (termina antes si x es racional y la expansión se acaba). */
    fun convergentes(x: Fraccion, maximo: Int): List<Convergente> {
        val r = ArrayList<Convergente>()
        var num = x.p
        var den = x.q
        var p2 = BigInteger.ZERO; var p1 = BigInteger.ONE
        var q2 = BigInteger.ONE; var q1 = BigInteger.ZERO
        var k = 0
        while (den.signum() != 0 && k < maximo) {
            val (a, resto) = divisionPiso(num, den)
            val p = a * p1 + p2
            val q = a * q1 + q2
            r.add(Convergente(k, a, p, q))
            p2 = p1; p1 = p; q2 = q1; q1 = q
            num = den; den = resto
            k++
        }
        return r
    }

    /** ⌊a/b⌋ y el resto a − ⌊a/b⌋·b ∈ [0, b) para b > 0. */
    private fun divisionPiso(a: BigInteger, b: BigInteger): Pair<BigInteger, BigInteger> {
        val qr = a.divideAndRemainder(b)
        return if (qr[1].signum() < 0) (qr[0] - BigInteger.ONE) to (qr[1] + b) else qr[0] to qr[1]
    }

    /**
     * La fracción p/q MÁS CERCANA a x con 1 ≤ q ≤ [maxDenominador] (en caso de empate, la de menor denominador): el último convergente
     * con q ≤ N o la mejor semiconvergente (pₖ₋₂ + t·pₖ₋₁)/(qₖ₋₂ + t·qₖ₋₁) con t máximo (teorema de Lagrange sobre las mejores
     * aproximaciones). rat(π, 1000) = 355/113.
     */
    fun mejorAproximacion(x: Fraccion, maxDenominador: BigInteger): AproximacionRacional {
        require(maxDenominador.signum() > 0) { "el denominador máximo debe ser al menos 1" }
        var num = x.p
        var den = x.q
        var p2 = BigInteger.ZERO; var p1 = BigInteger.ONE
        var q2 = BigInteger.ONE; var q1 = BigInteger.ZERO
        while (den.signum() != 0) {
            val (a, resto) = divisionPiso(num, den)
            val p = a * p1 + p2
            val q = a * q1 + q2
            if (q > maxDenominador) {
                val t = (maxDenominador - q2).divide(q1)
                val semi = Fraccion.de(t * p1 + p2, t * q1 + q2)
                val conv = Fraccion.de(p1, q1)
                val dSemi = distancia(semi, x)
                val dConv = distancia(conv, x)
                return AproximacionRacional(if (dSemi < dConv) semi else conv, false)
            }
            p2 = p1; p1 = p; q2 = q1; q1 = q
            num = den; den = resto
        }
        return AproximacionRacional(Fraccion.de(p1, q1), true)
    }

    /** |a − b| como fracción sin reducir (para comparar). */
    private fun distancia(a: Fraccion, b: Fraccion): Fraccion = Fraccion.de((a.p * b.q - b.p * a.q).abs(), a.q * b.q)

    private operator fun Fraccion.compareTo(o: Fraccion): Int = (p * o.q).compareTo(o.p * q)
}
