package es.rafael.calcnumerica.nativa.dominio

import kotlin.math.abs
import kotlin.math.log10

/**
 * Fase 30A (usabilidad, decisión 7): qué cifras de un número avala su error estimado. La cifra principal de un resultado se escribe con las
 * dudosas en gris (o se ocultan, según Ajustes); lo que se copia o se guarda no cambia.
 *
 * Método: con un error absoluto e, las cifras significativas correctas de x son unas ⌊log₁₀(|x|/e)⌋ (Higham, *Accuracy and Stability of
 * Numerical Algorithms*, 2.ª ed., §1.2), acotadas a [1, 16] (las de un double). Es la misma cuenta que la frase «Cifras correctas según el error
 * estimado: unas N» de Raíces.
 */
object CifrasFiables {
    /** Las cifras significativas de [x] que avala el error absoluto [error]; `null` si no se puede decir (sin error, error 0, x = 0 o no finito). */
    fun cuantas(x: Double, error: Double?): Int? {
        if (error == null || error <= 0.0 || !error.isFinite() || x == 0.0 || !x.isFinite()) return null
        return log10(abs(x) / error).toInt().coerceIn(1, 16)
    }

    /** Un número escrito, partido en lo que el error avala ([fiable]), lo que no ([dudosa]) y el exponente ([cola]). Juntas dan el texto original. */
    data class Partes(val fiable: String, val dudosa: String, val cola: String) {
        /** Cuántas cifras hay en la parte dudosa (para «+N cifras»). */
        val dudosasCifras: Int get() = dudosa.count { it.isDigit() }
    }

    /**
     * Parte [texto] (un número ya escrito con el formato de Ajustes: «1,2880913132118377», «-0,000123», «1,5E-8», «2,25×10⁻⁸») tras sus [n]
     * primeras cifras significativas. Los ceros de delante no cuentan; el exponente (desde «E», «e» o «×») va siempre en la cola.
     */
    fun partir(texto: String, n: Int): Partes {
        val finMantisa = finDeMantisa(texto)
        val mantisa = texto.substring(0, finMantisa)
        var significativas = 0
        var corte = mantisa.length
        for ((i, c) in mantisa.withIndex()) {
            if (!c.isDigit()) continue
            if (significativas == 0 && c == '0') continue
            significativas++
            if (significativas == n) { corte = i + 1; break }
        }
        return Partes(mantisa.substring(0, corte), mantisa.substring(corte), texto.substring(finMantisa))
    }

    /** Dónde empieza el exponente: la «E» o «e» seguida de signo o cifra, o el «×» de «×10⁻⁸»; si no hay, el final. */
    private fun finDeMantisa(t: String): Int {
        for ((i, c) in t.withIndex()) {
            if (c == '×') return i
            if ((c == 'E' || c == 'e') && i > 0 && i + 1 < t.length && (t[i + 1].isDigit() || t[i + 1] == '-' || t[i + 1] == '+' || t[i + 1] == '−')) return i
        }
        return t.length
    }
}
