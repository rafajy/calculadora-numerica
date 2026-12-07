package es.rafael.calcnumerica.core.plataforma

import es.rafael.calcnumerica.web.java.textoDoubleJava

/** En la web todo corre en un solo hilo: no hace falta cerrojo. */
inline fun <R> sincronizado(@Suppress("UNUSED_PARAMETER") cerrojo: Any, bloque: () -> R): R = bloque()

/** El texto de Java de un Double (el de Android y el de ordenador), no el de Kotlin en la web. */
fun textoDouble(x: Double): String = textoDoubleJava(x)

/** `@Synchronized` no existe en la web (un solo hilo): sin efecto. */
@Target(AnnotationTarget.FUNCTION, AnnotationTarget.PROPERTY_GETTER, AnnotationTarget.PROPERTY_SETTER)
annotation class Sincronizada

/** Una excepción para salir de un cálculo (en la web no hay constructor sin traza de pila: una normal). */
open class ExcepcionLigera(mensaje: String?) : RuntimeException(mensaje)

/** Como [ExcepcionLigera], pero una `Exception`. */
open class ExcepcionComprobadaLigera(mensaje: String?) : Exception(mensaje)

/** `@Volatile` en la web: sin efecto. */
@Target(AnnotationTarget.FIELD, AnnotationTarget.PROPERTY)
annotation class Volatil

/** Como [ExcepcionLigera], pero un `Error`. */
open class ErrorLigero(mensaje: String?) : Error(mensaje)

/** Los recursos del motor, incrustados al compilar (`generarRecursosMotor` en `core-web/build.gradle.kts`). */
fun leerRecursoTexto(ruta: String): String? = RECURSOS_MOTOR[ruta]

/** Leer un número como Java (gramática y redondeo al más cercano), no como el `toDouble` de Kotlin en la web. */
fun String.toDouble(): Double = es.rafael.calcnumerica.web.java.LecturaDouble.leer(this)

fun String.toDoubleOrNull(): Double? = es.rafael.calcnumerica.web.java.LecturaDouble.leerONulo(this)
