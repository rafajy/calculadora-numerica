package java.util.concurrent.atomic

/** `AtomicBoolean` en la web (un solo hilo): una variable. */
class AtomicBoolean(private var v: Boolean = false) {
    fun get() = v
    fun set(n: Boolean) {
        v = n
    }
    fun getAndSet(n: Boolean) = v.also { v = n }
    fun compareAndSet(esperado: Boolean, nuevo: Boolean): Boolean {
        if (v != esperado) return false
        v = nuevo
        return true
    }
}
