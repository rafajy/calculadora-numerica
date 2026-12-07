package es.rafael.calcnumerica.core.formato

/*
 * Formatear en la web: el formateador propio, que da el mismo texto que `String.format` de Java (FormateadorPropioTest). El idioma «del
 * sistema» es el español, el de la app.
 */

fun String.formatear(vararg args: Any?): String = FormateadorPropio.formatear(IdiomaFormato.ESPANOL, this, *args)
fun String.formatearRaiz(vararg args: Any?): String = FormateadorPropio.formatear(IdiomaFormato.RAIZ, this, *args)
fun String.formatearEs(vararg args: Any?): String = FormateadorPropio.formatear(IdiomaFormato.ESPANOL, this, *args)
