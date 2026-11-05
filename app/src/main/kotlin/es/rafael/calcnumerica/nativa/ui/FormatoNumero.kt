package es.rafael.calcnumerica.nativa.ui

import es.rafael.calcnumerica.core.common.Valor
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.abs

private val ES: Locale = Locale.forLanguageTag("es-ES")

/** Precisión completa (la más corta que reproduce el double) con coma decimal. */
fun Double.aTexto(): String = toString().replace('.', ',')

fun Long.agrupado(): String = NumberFormat.getIntegerInstance(ES).format(this)

fun Double.conDecimales(n: Int): String = String.format(ES, "%.${n}f", this)

/** Presentación provisional de un [Valor]; el formato completo de vectores y matrices llega en la fase 2B. */
fun Valor.comoTexto(): String = when (this) {
    is Valor.Escalar -> valor.aTexto()
    is Valor.Complejo -> "${re.aTexto()} ${if (im < 0) "−" else "+"} ${abs(im).aTexto()}i"
    else -> toString()
}
