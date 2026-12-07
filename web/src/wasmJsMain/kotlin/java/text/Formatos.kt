package java.text

import es.rafael.calcnumerica.web.java.FormatoDecimalJava
import es.rafael.calcnumerica.web.java.IdiomaJava
import es.rafael.calcnumerica.web.java.SimbolosDecimalesJava
import java.util.Locale

/* Capa de compatibilidad (web): los formatos de `java.text` que usan las pantallas, con la semántica de Java (FormatoDecimalJavaTest). */

typealias DecimalFormat = FormatoDecimalJava

private fun idioma(l: Locale) = if (l.toLanguageTag().startsWith("es")) IdiomaJava.ESPANOL else IdiomaJava.RAIZ

/** `new DecimalFormatSymbols(locale)`. */
fun DecimalFormatSymbols(l: Locale): SimbolosDecimalesJava = SimbolosDecimalesJava(idioma(l))

object NumberFormat {
    fun getIntegerInstance(l: Locale): FormatoDecimalJava = FormatoDecimalJava.entero(idioma(l))
}

/** `SimpleDateFormat` con los campos que usa la app (dd, MM, yyyy, HH, mm, ss), en la hora local del navegador. */
class SimpleDateFormat(private val patron: String, @Suppress("UNUSED_PARAMETER") l: Locale? = null) {
    fun format(fecha: java.util.Date): String {
        val c = fecha.campos()
        var r = patron
        for ((clave, v) in listOf("yyyy" to c[0].toString().padStart(4, '0'), "MM" to c[1].toString().padStart(2, '0'), "dd" to c[2].toString().padStart(2, '0'),
            "HH" to c[3].toString().padStart(2, '0'), "mm" to c[4].toString().padStart(2, '0'), "ss" to c[5].toString().padStart(2, '0'))) r = r.replace(clave, v)
        return r
    }
}
