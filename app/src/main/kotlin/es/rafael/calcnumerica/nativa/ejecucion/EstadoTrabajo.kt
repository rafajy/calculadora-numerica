package es.rafael.calcnumerica.nativa.ejecucion

import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.Resultado

/** Estado observable de un trabajo lanzado con [EjecutorCalculos]. */
sealed interface EstadoTrabajo<out V : ConSalidas> {
    /** Nada en marcha. */
    data object Inactivo : EstadoTrabajo<Nothing>

    /** Calculando. [fraccion] en [0, 1], o `null` si es indeterminado. */
    data class EnCurso(val fraccion: Double?, val etapa: String?) : EstadoTrabajo<Nothing>

    /** Terminó (con éxito, fallo, cancelación o límite). */
    data class Terminado<out V : ConSalidas>(val resultado: Resultado<V>) : EstadoTrabajo<V>
}
