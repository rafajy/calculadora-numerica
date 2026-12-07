package es.rafael.calcnumerica.core.plataforma

/**
 * `synchronized(cerrojo) { … }` de Kotlin, que solo existe en la JVM. Aquí (Android y ordenador) es exactamente eso: se compila en línea y
 * toma el monitor de [cerrojo]. La versión web del motor (`:core-web`) trae la suya, sin cerrojo (allí todo corre en un solo hilo).
 */
@Suppress("NOTHING_TO_INLINE")
inline fun <R> sincronizado(cerrojo: Any, bloque: () -> R): R = synchronized(cerrojo, bloque)

/** `@Synchronized` (el método toma el monitor de su objeto). En la web es una anotación sin efecto: allí todo corre en un solo hilo. */
typealias Sincronizada = kotlin.jvm.Synchronized

/**
 * Una excepción para salir de un cálculo (control de flujo), sin traza de pila ni excepciones suprimidas: en la JVM, el constructor de cuatro
 * argumentos de Java, que la hace barata. En la web, una excepción normal.
 */
open class ExcepcionLigera(mensaje: String?) : RuntimeException(mensaje, null, false, false)

/** Como [ExcepcionLigera], pero una `Exception` (no una `RuntimeException`). */
open class ExcepcionComprobadaLigera(mensaje: String?) : Exception(mensaje, null, false, false)

/** `@Volatile` (el campo se lee y escribe sin cachés entre hilos). En la web, sin efecto: allí todo corre en un solo hilo. */
typealias Volatil = kotlin.jvm.Volatile

/** Como [ExcepcionLigera], pero un `Error` (no lo atrapa un `catch (e: Exception)`). */
open class ErrorLigero(mensaje: String?) : Error(mensaje, null, false, false)
