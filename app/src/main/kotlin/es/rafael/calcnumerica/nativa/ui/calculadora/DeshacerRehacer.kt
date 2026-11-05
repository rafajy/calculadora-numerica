package es.rafael.calcnumerica.nativa.ui.calculadora

/**
 * Historial de deshacer/rehacer con un máximo de [limite] pasos (SPEC §3: 80). Guarda estados completos e
 * inmutables, así que deshacer es exacto (texto y cursor) y no depende de cómo se llegó a él.
 *
 * Uso: antes de cambiar el estado, [registrar] el estado actual; para volver atrás, [deshacer] con el estado
 * actual (se guarda para rehacer) y se obtiene el anterior. Un cambio nuevo borra lo rehacible.
 */
class DeshacerRehacer<T>(val limite: Int = 80) {
    private val pasado = ArrayDeque<T>()
    private val futuro = ArrayDeque<T>()

    val puedeDeshacer: Boolean get() = pasado.isNotEmpty()
    val puedeRehacer: Boolean get() = futuro.isNotEmpty()
    val pasosDeshacibles: Int get() = pasado.size

    /** Guarda [anterior], el estado justo ANTES de un cambio. */
    fun registrar(anterior: T) {
        pasado.addLast(anterior)
        if (pasado.size > limite) pasado.removeFirst()
        futuro.clear()
    }

    /** El estado anterior a [actual], o `null` si no hay nada que deshacer. */
    fun deshacer(actual: T): T? {
        val previo = pasado.removeLastOrNull() ?: return null
        futuro.addLast(actual)
        return previo
    }

    /** El estado que se deshizo, o `null` si no hay nada que rehacer. */
    fun rehacer(actual: T): T? {
        val siguiente = futuro.removeLastOrNull() ?: return null
        pasado.addLast(actual)
        return siguiente
    }

    fun vaciar() {
        pasado.clear()
        futuro.clear()
    }
}
