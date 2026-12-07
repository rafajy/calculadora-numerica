package es.rafael.calcnumerica.core.plataforma

import kotlin.text.toDoubleOrNull as toDoubleOrNullDeKotlin

/*
 * Leer un número de un texto. En la JVM (Android y ordenador) son exactamente `toDouble()` y `toDoubleOrNull()` de Kotlin (`Double.parseDouble`
 * de Java). En la web el `toDouble` de Kotlin no siempre da el Double más cercano, y la versión web del motor trae otro, con la gramática y
 * el redondeo de Java. Los archivos del motor que leen números importan estas funciones: así, con el import explícito, `"1.5".toDouble()`
 * es esta en todas las plataformas (`5.toDouble()` sigue siendo la del entero).
 */

fun String.toDouble(): Double = java.lang.Double.parseDouble(this)

fun String.toDoubleOrNull(): Double? = toDoubleOrNullDeKotlin()
