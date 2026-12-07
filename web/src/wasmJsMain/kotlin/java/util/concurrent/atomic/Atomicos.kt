package java.util.concurrent.atomic

/* Capa de compatibilidad (web): en el navegador todo corre en un hilo; un «atómico» es una variable. */

class AtomicReference<V>(private var v: V) {
    fun get(): V = v
    fun set(n: V) {
        v = n
    }
    fun getAndSet(n: V): V = v.also { v = n }
    fun compareAndSet(esperado: V, nuevo: V): Boolean {
        if (v !== esperado) return false
        v = nuevo
        return true
    }
    fun updateAndGet(f: (V) -> V): V = f(v).also { v = it }
    fun getAndUpdate(f: (V) -> V): V = v.also { v = f(it) }
}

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

class AtomicInteger(private var v: Int = 0) {
    fun get() = v
    fun set(n: Int) {
        v = n
    }
    fun incrementAndGet() = ++v
    fun getAndIncrement() = v++
    fun addAndGet(d: Int): Int {
        v += d
        return v
    }
}

class AtomicLong(private var v: Long = 0) {
    fun get() = v
    fun set(n: Long) {
        v = n
    }
    fun incrementAndGet() = ++v
    fun getAndIncrement() = v++
}
