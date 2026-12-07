package java.lang

/** En la web un desbordamiento de la pila no llega como excepción de Kotlin; la clase existe para que el motor compile. */
class StackOverflowError : Error()

/** `java.lang.ThreadLocal` en la web (un solo hilo): una variable. */
class ThreadLocal<T>() {
    private var inicial: (() -> T)? = null
    private var hay = false
    private var valor: T? = null

    @Suppress("UNCHECKED_CAST")
    fun get(): T {
        if (!hay) {
            valor = inicial?.invoke()
            hay = true
        }
        return valor as T
    }

    fun set(v: T) {
        valor = v
        hay = true
    }

    fun remove() {
        hay = false
        valor = null
    }

    companion object {
        fun <S> withInitial(f: () -> S): ThreadLocal<S> = ThreadLocal<S>().also { it.inicial = f }
    }
}
