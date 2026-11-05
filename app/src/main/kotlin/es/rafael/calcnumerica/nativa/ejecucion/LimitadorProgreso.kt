package es.rafael.calcnumerica.nativa.ejecucion

import es.rafael.calcnumerica.core.common.Reloj

/**
 * Limita los avisos de progreso a uno cada [intervaloMs] (unos 10 por segundo) para no inundar la
 * interfaz. Siempre deja pasar el primero, los cambios de etapa y el 100 %. No es seguro entre hilos:
 * lo usa solo el hilo del cálculo (uno por trabajo).
 */
class LimitadorProgreso(private val reloj: Reloj, private val intervaloMs: Long = 100L) {
    private var ultimoNs: Long = 0L
    private var hayUltimo = false
    private var ultimaEtapa: String? = null

    fun permitir(fraccion: Double?, etapa: String?): Boolean {
        val ahora = reloj.nanos()
        val pasa = !hayUltimo ||
            etapa != ultimaEtapa ||
            (fraccion != null && fraccion >= 1.0) ||
            (ahora - ultimoNs) >= intervaloMs * 1_000_000L
        if (pasa) {
            hayUltimo = true
            ultimoNs = ahora
            ultimaEtapa = etapa
        }
        return pasa
    }
}
