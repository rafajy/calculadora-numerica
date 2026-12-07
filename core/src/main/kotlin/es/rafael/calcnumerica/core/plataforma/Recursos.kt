package es.rafael.calcnumerica.core.plataforma

/**
 * El texto (UTF-8) de un recurso del motor (`core/src/main/resources`, p. ej. «/referencias/funciones.csv»), o `null` si no existe. En la
 * JVM se lee del classpath; la versión web los lleva incrustados en el código.
 */
fun leerRecursoTexto(ruta: String): String? =
    ExcepcionLigera::class.java.getResourceAsStream(ruta)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
