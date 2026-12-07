package es.rafael.calcnumerica.core.formato

import java.util.Locale

/*
 * Formatear textos con números (`"%.3g".formatearRaiz(x)`) en todas las plataformas. En la JVM (Android y ordenador) es `String.format` de
 * Java, tal cual: los resultados no cambian. En la web (donde no existe) será [FormateadorPropio], que da el mismo texto (FormateadorPropioTest).
 */

private val ESPANOL: Locale = Locale.forLanguageTag("es-ES")

/** `String.format(this, *args)`: en el idioma del sistema (en la web, español). */
fun String.formatear(vararg args: Any?): String = String.format(this, *args)

/** `String.format(Locale.ROOT, this, *args)`: sin idioma, con punto decimal (lo que se exporta o se vuelve a leer: CSV, expresiones, JSON). */
fun String.formatearRaiz(vararg args: Any?): String = String.format(Locale.ROOT, this, *args)

/** `String.format(es-ES, this, *args)`: en español, con coma decimal (lo que lee la persona). */
fun String.formatearEs(vararg args: Any?): String = String.format(ESPANOL, this, *args)
