package es.rafael.calcnumerica.core.chem

import es.rafael.calcnumerica.core.plataforma.toDouble
import java.math.BigDecimal

/** Una fórmula o una reacción mal escrita: el [posicion] (desde 0) del carácter donde está el problema. */
open class FormulaInvalida(val posicion: Int, mensaje: String) : IllegalArgumentException(mensaje)

/**
 * Una fórmula química (fase 21I): los átomos de cada elemento, la carga y la masa molar. Se leen paréntesis y corchetes con su subíndice
 * (`Ca3(PO4)2`, `K4[Fe(CN)6]`), hidratos (`CuSO4·5H2O` o `CuSO4*5H2O`) y cargas al final (`Fe+3`, `SO4-2`, `NH4+`, y el electrón `e-`). Los
 * símbolos distinguen mayúsculas: `Co` es cobalto y `CO`, monóxido de carbono.
 */
class Formula private constructor(val texto: String, val atomos: Map<String, Int>, val carga: Int) {
    /** g/mol, sumando en decimal las masas de [TablaPeriodica] (el electrón no cuenta). */
    val masaMolar: Double
        get() = atomos.entries.fold(BigDecimal.ZERO) { s, (e, n) -> s + BigDecimal(TablaPeriodica.masa(e).toString()) * BigDecimal(n) }.toDouble()

    override fun toString() = texto

    companion object {
        const val MAX_SUBINDICE = 10_000

        fun leer(texto: String): Formula {
            val t = texto.trim()
            if (t.isEmpty()) throw FormulaInvalida(0, "la fórmula está vacía")
            // la carga: el primer + o − y lo que sigue, al final
            val iCarga = t.indexOfFirst { it == '+' || it == '-' || it == '−' }
            val cuerpo = if (iCarga >= 0) t.substring(0, iCarga) else t
            var carga = 0
            if (iCarga >= 0) {
                val resto = t.substring(iCarga).replace('−', '-')
                carga = when {
                    Regex("""^[+-]\d+$""").matches(resto) -> resto.substring(1).toInt() * (if (resto[0] == '+') 1 else -1)
                    Regex("""^\++$""").matches(resto) -> resto.length
                    Regex("""^-+$""").matches(resto) -> -resto.length
                    else -> throw FormulaInvalida(iCarga, "tras «${t[iCarga]}» solo puede ir la carga (Fe+3, SO4-2): para separar especies escribe « + » con espacios")
                }
                if (carga == 0) throw FormulaInvalida(iCarga, "una carga 0 no se escribe")
            }
            if (cuerpo == "e") {
                if (carga != -1) throw FormulaInvalida(0, "el electrón se escribe e-")
                return Formula(t, emptyMap(), -1)
            }
            if (cuerpo.isEmpty()) throw FormulaInvalida(0, "falta la fórmula antes de la carga")
            val atomos = LinkedHashMap<String, Int>()
            // hidratos: partes separadas por · * • fuera de paréntesis; las de después pueden empezar por un número
            var inicio = 0
            var nivel = 0
            val partes = ArrayList<Pair<Int, String>>()
            for ((k, c) in cuerpo.withIndex()) {
                when (c) {
                    '(', '[' -> nivel++
                    ')', ']' -> nivel--
                    '·', '*', '•' -> if (nivel == 0) { partes.add(inicio to cuerpo.substring(inicio, k)); inicio = k + 1 }
                }
            }
            partes.add(inicio to cuerpo.substring(inicio))
            for ((n, p) in partes.withIndex()) {
                val (desde, s) = p
                var i = 0
                var multiplicador = 1
                if (s.isNotEmpty() && s[0].isDigit()) {
                    if (n == 0) throw FormulaInvalida(desde, "una fórmula no empieza por un número (los coeficientes de la reacción se calculan)")
                    while (i < s.length && s[i].isDigit()) i++
                    multiplicador = s.substring(0, i).toInt()
                }
                if (i >= s.length) throw FormulaInvalida(desde + i, "falta la fórmula")
                val lector = Lector(s, desde, i)
                val grupo = lector.grupo(cierre = null)
                for ((e, c) in grupo) atomos[e] = (atomos[e] ?: 0) + c * multiplicador
            }
            return Formula(t, atomos, carga)
        }
    }

    private class Lector(val s: String, val base: Int, var i: Int) {
        private fun numero(): Int {
            val inicio = i
            while (i < s.length && s[i].isDigit()) i++
            if (i == inicio) return 1
            val n = s.substring(inicio, i).toIntOrNull() ?: throw FormulaInvalida(base + inicio, "subíndice demasiado grande")
            if (n == 0 || n > MAX_SUBINDICE) throw FormulaInvalida(base + inicio, "el subíndice debe estar entre 1 y $MAX_SUBINDICE")
            return n
        }

        /** Átomos hasta el [cierre] (o el final si es `null`). */
        fun grupo(cierre: Char?): Map<String, Int> {
            val r = LinkedHashMap<String, Int>()
            while (i < s.length) {
                val c = s[i]
                when {
                    c == ')' || c == ']' -> {
                        if (c != cierre) throw FormulaInvalida(base + i, "«$c» sin su paréntesis de apertura")
                        return r
                    }
                    c == '(' || c == '[' -> {
                        val abre = i
                        i++
                        val dentro = grupo(if (c == '(') ')' else ']')
                        if (i >= s.length) throw FormulaInvalida(base + abre, "falta cerrar el paréntesis «$c»")
                        i++
                        if (dentro.isEmpty()) throw FormulaInvalida(base + abre, "paréntesis vacío")
                        val n = numero()
                        for ((e, k) in dentro) r[e] = (r[e] ?: 0) + k * n
                    }
                    c.isUpperCase() -> {
                        val inicio = i
                        i++
                        while (i < s.length && s[i].isLowerCase()) i++
                        val simbolo = s.substring(inicio, i)
                        if (TablaPeriodica.elemento(simbolo) == null) throw FormulaInvalida(base + inicio, "«$simbolo» no es un elemento (los símbolos empiezan en mayúscula: Co es cobalto y CO, monóxido de carbono)")
                        val n = numero()
                        r[simbolo] = (r[simbolo] ?: 0) + n
                    }
                    else -> throw FormulaInvalida(base + i, "«$c» no se esperaba aquí (los símbolos empiezan en mayúscula)")
                }
            }
            if (cierre != null) throw FormulaInvalida(base + s.length, "falta cerrar un paréntesis")
            return r
        }
    }
}
