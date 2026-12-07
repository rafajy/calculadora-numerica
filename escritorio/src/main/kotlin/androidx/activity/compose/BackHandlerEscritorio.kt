package androidx.activity.compose

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState

/**
 * Capa de compatibilidad (ordenador): «Atrás» es la tecla Escape. Cada `BackHandler` activo se apila; la ventana llama a [ManejadoresAtras.atras]
 * al pulsar Escape y lo atiende el último que se puso (como en Android).
 */
object ManejadoresAtras {
    class Manejador(var activo: Boolean, var accion: () -> Unit)

    private val pila = ArrayList<Manejador>()

    internal fun poner(m: Manejador) = synchronized(pila) { pila += m }

    internal fun quitar(m: Manejador) = synchronized(pila) { pila -= m }

    /** Atiende «Atrás»: devuelve `false` si ningún manejador activo lo quiso. */
    fun atras(): Boolean {
        val m = synchronized(pila) { pila.lastOrNull { it.activo } } ?: return false
        m.accion()
        return true
    }
}

@Composable
fun BackHandler(enabled: Boolean = true, onBack: () -> Unit) {
    val accion = rememberUpdatedState(onBack)
    val manejador = remember { ManejadoresAtras.Manejador(enabled) { accion.value() } }
    SideEffect { manejador.activo = enabled }
    DisposableEffect(manejador) {
        ManejadoresAtras.poner(manejador)
        onDispose { ManejadoresAtras.quitar(manejador) }
    }
}
