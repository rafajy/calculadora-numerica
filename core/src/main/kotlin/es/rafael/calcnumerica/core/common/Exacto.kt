package es.rafael.calcnumerica.core.common

import java.lang.Math

/** Máximo común divisor. A nivel de archivo (no en el companion): `Exacto.CERO` se construye al inicializar el companion. */
private fun mcd(a: Long, b: Long): Long {
    var x = Math.abs(a)
    var y = Math.abs(b)
    while (y != 0L) {
        val t = x % y
        x = y
        y = t
    }
    return x
}

/**
 * Valor EXACTO conocido de un escalar, como metadato junto a su `Double` (SPEC §3: «valores exactos
 * demostrables en el AST»): un racional p/q o un múltiplo racional de π.
 *
 * El `Double` sigue siendo IEEE-754 y nunca cambia por tener etiqueta (`0.1+0.2` da
 * 0.30000000000000004 aunque su etiqueta sea 3/10). La etiqueta solo la consumen las funciones que
 * tienen un valor exacto conocido (`sin(π) = 0`, `cos(π/2) = 0`, `atan(1) = π/4`…). Si un cálculo
 * desborda `Long`, la etiqueta se pierde; el valor, nunca.
 *
 * Forma canónica: fracción irreducible con denominador positivo; `0·π` es el racional 0.
 */
sealed interface Exacto {
    val num: Long
    val den: Long

    /** Texto legible: `3/10`, `π/6`, `-3π/4`. */
    fun aTexto(): String

    /** El racional [num]/[den]. */
    data class Racional(override val num: Long, override val den: Long) : Exacto {
        init {
            require(den > 0 && mcd(num, den) == 1L) { "Racional no canónico: $num/$den" }
        }

        override fun aTexto() = if (den == 1L) "$num" else "$num/$den"
    }

    /** El múltiplo ([num]/[den])·π, con [num] ≠ 0. */
    data class MultiploDePi(override val num: Long, override val den: Long) : Exacto {
        init {
            require(num != 0L && den > 0 && mcd(num, den) == 1L) { "Múltiplo de π no canónico: $num/$den" }
        }

        override fun aTexto(): String {
            val signo = if (num < 0) "-" else ""
            val coeficiente = Math.abs(num).let { if (it == 1L) "" else "$it" }
            return signo + coeficiente + "π" + if (den == 1L) "" else "/$den"
        }
    }

    companion object {
        val CERO = Racional(0, 1)
        val UNO = Racional(1, 1)
        val PI = MultiploDePi(1, 1)

        /** [num]/[den] reducido, o `null` si [den] es 0 o algún dato es `Long.MIN_VALUE` (su opuesto no cabe). */
        fun racional(num: Long, den: Long): Racional? {
            if (den == 0L || num == Long.MIN_VALUE || den == Long.MIN_VALUE) return null
            if (num == 0L) return CERO
            val g = mcd(num, den)
            val signo = if (den < 0) -1L else 1L
            return Racional(signo * (num / g), signo * (den / g))
        }

        /** ([num]/[den])·π reducido; `0·π` es el racional 0. `null` ante los mismos casos que [racional]. */
        fun multiploDePi(num: Long, den: Long): Exacto? {
            val r = racional(num, den) ?: return null
            return if (r.num == 0L) CERO else MultiploDePi(r.num, r.den)
        }
    }
}
