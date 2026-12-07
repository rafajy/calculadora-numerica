package es.rafael.calcnumerica.core.plataforma

/**
 * `synchronized(cerrojo) { … }` de Kotlin, que solo existe en la JVM. Aquí (Android y ordenador) es exactamente eso: se compila en línea y
 * toma el monitor de [cerrojo]. La versión web del motor (`:core-web`) trae la suya, sin cerrojo (allí todo corre en un solo hilo).
 */
@Suppress("NOTHING_TO_INLINE")
inline fun <R> sincronizado(cerrojo: Any, bloque: () -> R): R = synchronized(cerrojo, bloque)
