package es.rafael.calcnumerica.core.testutil

import es.rafael.calcnumerica.core.plataforma.textoDouble

/**
 * Escalas que debe soportar todo método numérico (CLAUDE.md: "deben funcionar con datos de 1e-8 y de 1e8").
 *
 * Uso típico: el mismo problema multiplicado por la escala debe dar el mismo resultado (en x) o el
 * resultado escalado (en f):
 * ```
 * CasosDeEscala.paraCadaEscala { s -> assertCercano(raiz, biseccion { s * f(it) }, tolRel = 1e-12) }
 * ```
 */
object CasosDeEscala {
    val ESCALAS: DoubleArray = doubleArrayOf(1e-8, 1.0, 1e8)

    /** Ejecuta [caso] con cada escala. Si falla, el mensaje indica con cuál. */
    fun paraCadaEscala(escalas: DoubleArray = ESCALAS, caso: (escala: Double) -> Unit) {
        for (s in escalas) {
            try {
                caso(s)
            } catch (e: AssertionError) {
                throw AssertionError("Falló con escala ${textoDouble(s)}: ${e.message}", e)
            }
        }
    }
}
