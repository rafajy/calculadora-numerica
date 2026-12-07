package es.rafael.calcnumerica.core

/**
 * El texto (UTF-8) de un recurso de las pruebas (`core/src/test/resources`) o del motor, o `null` si no existe. En la JVM se lee del
 * classpath; la versión web de las pruebas los lleva incrustados en el código.
 */
fun recursoDePrueba(ruta: String): String? =
    RecursoDePruebaAncla::class.java.getResourceAsStream(ruta)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }

private class RecursoDePruebaAncla
