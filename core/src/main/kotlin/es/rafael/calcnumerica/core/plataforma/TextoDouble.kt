package es.rafael.calcnumerica.core.plataforma

/**
 * El texto de un Double como lo escribe Java (`Double.toString`: «1.0E-5», «100.0»), que es el de Android y el de ordenador. Aquí es
 * exactamente `toString()`. La versión web del motor (`:core-web`) trae la suya, porque allí Kotlin escribe los números de otra forma.
 */
fun textoDouble(x: Double): String = x.toString()
