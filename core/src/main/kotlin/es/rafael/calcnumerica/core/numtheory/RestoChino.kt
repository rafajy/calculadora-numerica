package es.rafael.calcnumerica.core.numtheory

import java.math.BigInteger

/** El resultado del teorema chino del resto: x ≡ rᵢ (mod mᵢ) para todo i. */
sealed interface ResultadoCrt {
    /** La solución es x + k·[modulo] para todo entero k, con 0 ≤ x < modulo (modulo = mcm de los mᵢ). */
    data class Solucion(val x: BigInteger, val modulo: BigInteger) : ResultadoCrt

    /** Las congruencias i y j (desde 0) son incompatibles: rᵢ ≢ rⱼ módulo mcd(mᵢ, mⱼ). */
    data class SinSolucion(val i: Int, val j: Int, val mcd: BigInteger) : ResultadoCrt
}

/**
 * **Teorema chino del resto generalizado** (fase 21C; Knuth, *TAOCP* vol. 2, §4.3.2; Ore, 1952, para módulos no coprimos): se combinan las
 * congruencias de dos en dos. x ≡ a (mod m) y x ≡ b (mod n) tienen solución si y solo si a ≡ b (mod g), g = mcd(m, n), y entonces es única
 * módulo mcm(m, n): x = a + m·((b − a)/g · (m/g)⁻¹ mod n/g). Con enteros de cualquier tamaño (`BigInteger`), así que nunca desborda.
 */
object RestoChino {
    fun resolver(restos: List<BigInteger>, modulos: List<BigInteger>): ResultadoCrt {
        require(restos.size == modulos.size && restos.isNotEmpty()) { "tantos restos como módulos, y al menos uno" }
        require(modulos.all { it.signum() > 0 }) { "los módulos deben ser positivos" }
        var x = restos[0].mod(modulos[0])
        var m = modulos[0]
        for (k in 1 until restos.size) {
            val n = modulos[k]
            val b = restos[k].mod(n)
            val g = m.gcd(n)
            val dif = b.subtract(x)
            if (dif.mod(g).signum() != 0) {
                // ¿con cuál de las anteriores choca? la primera j < k con rⱼ ≢ r_k (mod mcd(mⱼ, m_k))
                for (j in 0 until k) {
                    val gj = modulos[j].gcd(n)
                    if (restos[j].subtract(restos[k]).mod(gj).signum() != 0) return ResultadoCrt.SinSolucion(j, k, gj)
                }
                return ResultadoCrt.SinSolucion(k - 1, k, g)
            }
            val ng = n.divide(g)
            val t = if (ng == BigInteger.ONE) BigInteger.ZERO else dif.divide(g).multiply(m.divide(g).modInverse(ng)).mod(ng)
            x = x.add(m.multiply(t))
            m = m.divide(g).multiply(n)
            x = x.mod(m)
        }
        return ResultadoCrt.Solucion(x, m)
    }
}
