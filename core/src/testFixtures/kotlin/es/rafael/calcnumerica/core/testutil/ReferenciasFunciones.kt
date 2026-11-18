package es.rafael.calcnumerica.core.testutil

import es.rafael.calcnumerica.core.common.BateriaReferencias

/**
 * Valores de referencia de las funciones del lenguaje (resources/referencias/funciones.csv de :core, generados por
 * tools/referencia/funciones.py con mpmath y redondeados correctamente a double). Los comparten las pruebas de
 * la JVM, las de dispositivo (ART) y la autoverificación de la app (21E): la fuente es [BateriaReferencias].
 */
object ReferenciasFunciones {
    /** Tolerancia en ulps: las funciones del sistema aseguran 1 ulp; asinh/acosh/atanh y log(x,b) son propias. */
    fun ulpsPara(expresion: String): Int = BateriaReferencias.ulpsFuncion(expresion).toInt()

    /** Pares (expresión, valor esperado). */
    fun cargar(): List<Pair<String, Double>> = BateriaReferencias.leerFunciones().also {
        check(it.size >= 150) { "se esperaban al menos 150 referencias y hay ${it.size}" }
    }
}
