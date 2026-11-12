package es.rafael.calcnumerica.nativa.dominio

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode

/** Cómo se escriben los números en pantalla (fase 17A). */
enum class Notacion {
    /** Normal si el número cabe en las cifras elegidas; científica si no (como hasta ahora). */
    AUTOMATICA,

    /** Siempre sin exponente (salvo números enormes o diminutos, que no caben). */
    NORMAL,

    /** d,ddd·10ⁿ, escrito `d,dddEn`. */
    CIENTIFICA,

    /** Como la científica, con el exponente múltiplo de 3 (k, M, m, μ…) y la mantisa en [1, 1000). */
    INGENIERIA,
}

/**
 * El formato de los números que se MUESTRAN (fase 17A). La precisión interna no cambia: lo que se inserta, se copia, se guarda o se exporta a CSV
 * lleva siempre todos los dígitos.
 *
 * @param cifras cifras significativas mostradas (una de [CIFRAS]); 0 = todas, la representación más corta que recupera el mismo `double`.
 * @param comaDecimal `true`: coma española; `false`: punto.
 */
data class FormatoNumeros(val cifras: Int = 0, val notacion: Notacion = Notacion.AUTOMATICA, val comaDecimal: Boolean = true) {
    val separador: Char get() = if (comaDecimal) ',' else '.'

    /** Con el formato por omisión los números salen exactamente como antes de la fase 17A (lo que dan las pruebas y los informes). */
    val esPorOmision: Boolean get() = cifras == 0 && notacion == Notacion.AUTOMATICA

    /**
     * [x] escrito con este formato. El redondeo es el del valor binario EXACTO a la mitad hacia arriba (2,675 es 2,67499… y queda 2,67), y el exponente se
     * cuenta después de redondear (9,9999 a 3 cifras es 10). Los no finitos no cambian (`NaN`, `Infinity`); −0 es 0.
     */
    fun formatear(x: Double): String {
        if (!x.isFinite()) return x.toString()
        if (esPorOmision) {
            val t = if (x == Math.rint(x) && kotlin.math.abs(x) < 1e15) x.toLong().toString() else x.toString()
            return t.replace('.', separador)
        }
        if (x == 0.0) return "0"
        val redondeado = if (cifras == 0) BigDecimal(x.toString()) else BigDecimal(x).round(MathContext(cifras, RoundingMode.HALF_UP))
        val d = redondeado.stripTrailingZeros()
        val exponente = d.precision() - d.scale() - 1 // el de la primera cifra: 1234 → 3, 0,05 → −2
        val n = if (cifras == 0) d.precision() else cifras
        val modo = when (notacion) {
            Notacion.AUTOMATICA -> if (exponente in -5 until maxOf(n, 6)) Notacion.NORMAL else Notacion.CIENTIFICA
            Notacion.NORMAL -> if (exponente in -15..20) Notacion.NORMAL else Notacion.CIENTIFICA
            else -> notacion
        }
        val texto = when (modo) {
            Notacion.NORMAL -> d.toPlainString()
            Notacion.INGENIERIA -> {
                val e3 = Math.floorDiv(exponente, 3) * 3
                d.movePointLeft(e3).stripTrailingZeros().toPlainString() + "E" + e3
            }
            else -> d.movePointLeft(exponente).stripTrailingZeros().toPlainString() + "E" + exponente
        }
        return texto.replace('.', separador)
    }

    companion object {
        /** Las cifras significativas que se pueden elegir (0 = todas). */
        val CIFRAS: List<Int> = listOf(0, 4, 6, 8, 10, 12, 15)
    }
}

/**
 * El formato en uso, el de Ajustes. Es estado de Compose: un texto que formatea un número durante la composición se vuelve a dibujar solo al cambiar
 * el ajuste; fuera de la composición (informes PDF) se lee el valor del momento.
 */
object FormatoActual {
    var formato: FormatoNumeros by mutableStateOf(FormatoNumeros())
}
