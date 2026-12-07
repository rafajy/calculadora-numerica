package java.util

/*
 * `java.util.TreeSet` y `TreeMap` en la web: listas ordenadas con búsqueda binaria, con el orden natural (`compareTo`, el mismo que en Java
 * para Double, String, BigInteger…) o un comparador. Recorrerlas da los elementos en orden, como en Java.
 */

@Suppress("UNCHECKED_CAST")
private fun <T> comparar(c: Comparator<in T>?, a: T, b: T): Int = c?.compare(a, b) ?: (a as Comparable<T>).compareTo(b)

private fun <T> buscar(lista: List<T>, x: T, c: Comparator<in T>?): Int {
    var bajo = 0
    var alto = lista.size - 1
    while (bajo <= alto) {
        val medio = (bajo + alto) ushr 1
        val r = comparar(c, lista[medio], x)
        when {
            r < 0 -> bajo = medio + 1
            r > 0 -> alto = medio - 1
            else -> return medio
        }
    }
    return -(bajo + 1)
}

class TreeSet<E>(private val comparador: Comparator<in E>? = null) : AbstractMutableSet<E>() {
    private val l = ArrayList<E>()
    override val size: Int get() = l.size

    override fun add(element: E): Boolean {
        val i = buscar(l, element, comparador)
        if (i >= 0) return false
        l.add(-(i + 1), element)
        return true
    }

    override fun contains(element: E) = buscar(l, element, comparador) >= 0

    override fun remove(element: E): Boolean {
        val i = buscar(l, element, comparador)
        if (i < 0) return false
        l.removeAt(i)
        return true
    }

    override fun clear() = l.clear()

    override fun iterator(): MutableIterator<E> = l.iterator()
    fun first(): E = if (l.isEmpty()) throw NoSuchElementException() else l.first()
    fun last(): E = if (l.isEmpty()) throw NoSuchElementException() else l.last()
}

class TreeMap<K, V>(private val comparador: Comparator<in K>? = null) : AbstractMutableMap<K, V>() {
    private val claves = ArrayList<K>()
    private val valores = ArrayList<V>()
    override val size: Int get() = claves.size

    override fun put(key: K, value: V): V? {
        val i = buscar(claves, key, comparador)
        if (i >= 0) {
            val antes = valores[i]
            valores[i] = value
            return antes
        }
        claves.add(-(i + 1), key)
        valores.add(-(i + 1), value)
        return null
    }

    override fun get(key: K): V? = buscar(claves, key, comparador).let { if (it >= 0) valores[it] else null }
    override fun containsKey(key: K) = buscar(claves, key, comparador) >= 0

    override fun remove(key: K): V? {
        val i = buscar(claves, key, comparador)
        if (i < 0) return null
        claves.removeAt(i)
        return valores.removeAt(i)
    }

    override fun clear() {
        claves.clear()
        valores.clear()
    }

    fun firstKey(): K = if (claves.isEmpty()) throw NoSuchElementException() else claves.first()
    fun lastKey(): K = if (claves.isEmpty()) throw NoSuchElementException() else claves.last()

    override val entries: MutableSet<MutableMap.MutableEntry<K, V>>
        get() = object : AbstractMutableSet<MutableMap.MutableEntry<K, V>>() {
            override val size: Int get() = claves.size
            override fun add(element: MutableMap.MutableEntry<K, V>): Boolean = throw UnsupportedOperationException()
            override fun iterator(): MutableIterator<MutableMap.MutableEntry<K, V>> = object : MutableIterator<MutableMap.MutableEntry<K, V>> {
                private var i = 0
                override fun hasNext() = i < claves.size
                override fun next(): MutableMap.MutableEntry<K, V> {
                    val k = i++
                    return object : MutableMap.MutableEntry<K, V> {
                        override val key: K get() = claves[k]
                        override val value: V get() = valores[k]
                        override fun setValue(newValue: V): V = valores[k].also { valores[k] = newValue }
                    }
                }
                override fun remove() {
                    i--
                    claves.removeAt(i)
                    valores.removeAt(i)
                }
            }
        }
}
