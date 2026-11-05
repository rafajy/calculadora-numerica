package es.rafael.calcnumerica.nativa.ui

import es.rafael.calcnumerica.core.common.Valor
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.abs

private val ES: Locale = Locale.forLanguageTag("es-ES")

/**
 * Precisión completa (la más corta que reproduce el double) con coma decimal. Los enteros se muestran
 * sin «,0» (512, no 512,0); -0 se muestra como 0.
 */
fun Double.aTexto(): String =
    if (this == Math.rint(this) && abs(this) < 1e15) toLong().toString() else toString().replace('.', ',')

fun Long.agrupado(): String = NumberFormat.getIntegerInstance(ES).format(this)

fun Double.conDecimales(n: Int): String = String.format(ES, "%.${n}f", this)

/** Presentación provisional de un [Valor]; el formato final (redondeo, notación) llega en la fase 2B. */
fun Valor.comoTexto(): String = when (this) {
    is Valor.Escalar -> valor.aTexto()
    is Valor.Complejo -> "${re.aTexto()} ${if (im < 0) "−" else "+"} ${abs(im).aTexto()}i"
    is Valor.Vector -> (0 until tamano).joinToString(", ", "[", "]") { this[it].aTexto() }
    is Valor.Matriz -> (0 until filas).joinToString(", ", "[", "]") { i ->
        (0 until columnas).joinToString(", ", "[", "]") { j -> this[i, j].aTexto() }
    }
    is Valor.FuncionDefinida -> descripcion
    else -> toString()
}
