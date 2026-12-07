package es.rafael.calcnumerica.core.testutil

/**
 * El texto (UTF-8) de un recurso de las utilidades de prueba (las referencias de mpmath, la huella de prácticas) o del motor, o `null`. En
 * la JVM y en el móvil se lee del classpath, con el cargador de estas utilidades; la versión web de las pruebas los lleva incrustados.
 */
fun textoRecurso(ruta: String): String? =
    RecursosFixtureAncla::class.java.getResourceAsStream(ruta)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }

private class RecursosFixtureAncla
