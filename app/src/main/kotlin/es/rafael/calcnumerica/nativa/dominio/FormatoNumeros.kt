package es.rafael.calcnumerica.nativa.dominio

import es.rafael.calcnumerica.core.plataforma.toDoubleOrNull
import java.lang.Math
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

/** Fase 29A: cómo se escribe el exponente de un número en pantalla. */
enum class Exponente {
    /** `1,5E-8` (como hasta ahora). */
    E,

    /** `1,5×10⁻⁸`. */
    POTENCIA,
}

/**
 * El formato de los números que se MUESTRAN (fase 17A). La precisión interna no cambia: lo que se inserta, se copia, se guarda o se exporta a CSV
 * lleva siempre todos los dígitos.
 *
 * @param cifras cifras significativas mostradas (una de [CIFRAS]); 0 = todas, la representación más corta que recupera el mismo `double`.
 * @param comaDecimal `true`: coma española; `false`: punto.
 * @param exponente fase 29A: `E` o potencia de 10; solo cambia lo que se ve ([conPotencias] se aplica al dibujar el texto), no lo que se copia.
 */
data class FormatoNumeros(val cifras: Int = 0, val notacion: Notacion = Notacion.AUTOMATICA, val comaDecimal: Boolean = true, val exponente: Exponente = Exponente.E) {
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
            // auditoría 2026-11-29 (BUG-007): sin el «.0» que Double.toString pone antes de la E (1.0E-20 → 1E-20)
            val t = if (x == Math.rint(x) && kotlin.math.abs(x) < 1e15) x.toLong().toString() else x.toString().replace(".0E", "E")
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

    /**
     * Auditoría 2026-11-29 (BUG-005): [texto] (un mensaje, un aviso o un criterio del motor, que escribe los números con punto y con la notación de
     * Kotlin: «2.0», «1.0E-10», «7.8e-13») con cada número decimal escrito con el separador de este formato y sin ceros de sobra. Los enteros, los
     * nombres con cifras (x2, log2) y lo que va entre «…» (lo que escribió el usuario, que se lee con punto) no cambian. Las cifras no se recortan:
     * un mensaje conserva su precisión.
     */
    fun numerosDelMotor(texto: String): String {
        if (texto.none { it == '.' || it == 'e' || it == 'E' }) return texto
        val completo = FormatoNumeros(comaDecimal = comaDecimal)
        val partes = CITA.split(texto)
        val citas = CITA.findAll(texto).map { it.value }.toList()
        return buildString {
            for ((i, p) in partes.withIndex()) {
                append(NUMERO_MOTOR.replace(p) { m -> m.value.toDoubleOrNull()?.let { completo.formatear(it) } ?: m.value })
                if (i < citas.size) append(citas[i])
            }
        }
    }

    companion object {
        private val CITA = Regex("«[^»]*»")
        /** Un número del motor con parte decimal o exponente (no un entero suelto), que no forma parte de un nombre. */
        private val NUMERO_MOTOR = Regex("(?<![\\p{L}\\p{N}_.])(?:\\d+\\.\\d+(?:[eE][-+]?\\d+)?|\\d+[eE][-+]?\\d+)(?![\\p{L}\\p{N}_])")

        /** Las cifras significativas que se pueden elegir (0 = todas). */
        val CIFRAS: List<Int> = listOf(0, 4, 6, 8, 10, 12, 15)

        /**
         * Un número en notación E dentro de un texto: mantisa (con coma o punto) pegada a `e`/`E`, signo opcional y exponente. No puede ir pegado a
         * una letra, cifra, punto o coma por delante (`x1e2` o `0x1E5` no son números), ni a una letra o cifra por detrás.
         */
        private val NUMERO_E = Regex("""(?<![\p{L}\p{N}_.,])(\d+(?:[.,]\d+)?)[eE]([+\-−]?)(\d+)(?![\p{L}\p{N}_])""")

        private const val SUPER = "⁰¹²³⁴⁵⁶⁷⁸⁹"

        /** Fase 29A: [s] con cada número en notación E escrito como potencia de 10: `1,5E-8` → `1,5×10⁻⁸`, `2e+05` → `2×10⁵`, `3E0` → `3`. */
        fun conPotencias(s: String): String {
            if (s.none { it == 'e' || it == 'E' }) return s
            return NUMERO_E.replace(s) { m ->
                val (mantisa, signo, cifras) = m.destructured
                val e = cifras.trimStart('0')
                if (e.isEmpty()) mantisa else mantisa + "×10" + (if (signo == "-" || signo == "−") "⁻" else "") + e.map { SUPER[it - '0'] }.joinToString("")
            }
        }
    }
}

/**
 * El formato en uso, el de Ajustes. Es estado de Compose: un texto que formatea un número durante la composición se vuelve a dibujar solo al cambiar
 * el ajuste; fuera de la composición (informes PDF) se lee el valor del momento.
 */
object FormatoActual {
    var formato: FormatoNumeros by mutableStateOf(FormatoNumeros())
}
