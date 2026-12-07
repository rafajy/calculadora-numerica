package es.rafael.calcnumerica.core.numtheory

import java.math.BigInteger

/** Un número leído en una base: el valor, o el error con la posición (desde 0) del carácter que no vale. */
sealed interface LecturaBase {
    data class Ok(val valor: BigInteger) : LecturaBase
    data class Error(val posicion: Int, val mensaje: String) : LecturaBase
}

/**
 * Conversión de enteros entre las bases 2 a 36 (fase 21C) con cifras 0–9 y letras a–z (mayúsculas o minúsculas), signo opcional y
 * espacios o guiones bajos como separadores de grupos (`1111_0000`, `ff ff`). Enteros de cualquier tamaño.
 *
 * También las operaciones de bits de la calculadora sobre enteros de 64 bits en complemento a dos: `band`, `bor`, `bxor`, `shl`, `shr`.
 */
object Bases {
    const val MIN = 2
    const val MAX = 36

    fun leer(texto: String, base: Int): LecturaBase {
        require(base in MIN..MAX) { "la base debe estar entre 2 y 36" }
        var i = 0
        while (i < texto.length && texto[i].isWhitespace()) i++
        var negativo = false
        if (i < texto.length && (texto[i] == '-' || texto[i] == '−' || texto[i] == '+')) {
            negativo = texto[i] != '+'
            i++
        }
        var valor = BigInteger.ZERO
        val b = BigInteger.valueOf(base.toLong())
        var cifras = 0
        for (k in i until texto.length) {
            val c = texto[k]
            if (c == ' ' || c == '_') continue
            val d = java.lang.Character.digit(c, base)
            if (d < 0) {
                val motivo = if (java.lang.Character.digit(c, MAX) >= 0) "«$c» no es una cifra en base $base (las cifras van de 0 a ${java.lang.Character.forDigit(base - 1, base)})"
                else "«$c» no es una cifra"
                return LecturaBase.Error(k, motivo)
            }
            valor = valor.multiply(b).add(BigInteger.valueOf(d.toLong()))
            cifras++
        }
        if (cifras == 0) return LecturaBase.Error(texto.length, "falta el número")
        return LecturaBase.Ok(if (negativo) valor.negate() else valor)
    }

    /** n en la base [base], en minúsculas, con el signo delante. */
    fun escribir(n: BigInteger, base: Int): String {
        require(base in MIN..MAX) { "la base debe estar entre 2 y 36" }
        return n.toString(base)
    }

    // ---------- bits (enteros de 64 bits con signo) ----------

    fun y(a: Long, b: Long): Long = a and b

    fun o(a: Long, b: Long): Long = a or b

    fun oExclusivo(a: Long, b: Long): Long = a xor b

    /** a·2ᵏ (desplazamiento a la izquierda), o `null` si el resultado no cabe en 64 bits con signo; 0 ≤ k ≤ 63. */
    fun izquierda(a: Long, k: Int): Long? {
        require(k in 0..63) { "desplazamiento entre 0 y 63" }
        if (a == 0L || k == 0) return a
        val r = a shl k
        return if (r shr k == a && (r < 0) == (a < 0)) r else null
    }

    /** ⌊a/2ᵏ⌋ (desplazamiento aritmético a la derecha: conserva el signo); 0 ≤ k ≤ 63. */
    fun derecha(a: Long, k: Int): Long {
        require(k in 0..63) { "desplazamiento entre 0 y 63" }
        return a shr k
    }
}
