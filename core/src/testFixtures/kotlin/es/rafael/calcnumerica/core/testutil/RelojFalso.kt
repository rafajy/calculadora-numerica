package es.rafael.calcnumerica.core.testutil

import es.rafael.calcnumerica.core.plataforma.Volatil
import es.rafael.calcnumerica.core.common.Reloj

/**
 * Reloj controlado por la prueba. Cada lectura avanza [pasoMs] milisegundos (0 = el tiempo solo
 * avanza con [avanzar]), de modo que los límites de tiempo se prueban sin dormir ni depender de la CPU.
 */
class RelojFalso(private val pasoMs: Long = 0L, inicioMs: Long = 0L) : Reloj {
    @Volatil
    var ms: Long = inicioMs
        private set

    fun avanzar(milisegundos: Long) {
        ms += milisegundos
    }

    override fun nanos(): Long {
        val actual = ms
        ms += pasoMs
        return actual * 1_000_000L
    }
}
