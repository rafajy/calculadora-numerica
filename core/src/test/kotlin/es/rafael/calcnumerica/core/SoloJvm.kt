package es.rafael.calcnumerica.core

/**
 * Una prueba que solo tiene sentido en la JVM (Android y ordenador): la versión web de las pruebas del motor (`:core-web`) la salta (allí
 * esta anotación es `kotlin.test.Ignore`). En la JVM no hace nada. Junto a cada uso, un comentario dice por qué.
 */
@Target(AnnotationTarget.FUNCTION, AnnotationTarget.CLASS)
annotation class SoloJvm
