package java.util

import es.rafael.calcnumerica.web.java.ArraysJava
import es.rafael.calcnumerica.web.java.ColaPrioridadJava

/** `java.util.Arrays` en la web: igualdad, hash y orden con las reglas de Java ([ArraysJava]). */
object Arrays {
    fun equals(a: DoubleArray?, b: DoubleArray?) = ArraysJava.equals(a, b)
    fun equals(a: IntArray?, b: IntArray?) = ArraysJava.equals(a, b)
    fun equals(a: LongArray?, b: LongArray?) = ArraysJava.equals(a, b)
    fun hashCode(a: DoubleArray?) = ArraysJava.hashCode(a)
    fun hashCode(a: IntArray?) = ArraysJava.hashCode(a)
    fun hashCode(a: LongArray?) = ArraysJava.hashCode(a)
    fun sort(a: DoubleArray) = ArraysJava.sort(a)
    fun sort(a: IntArray) = ArraysJava.sort(a)
    fun sort(a: LongArray) = ArraysJava.sort(a)
    fun sort(a: IntArray, desde: Int, hasta: Int) = ArraysJava.sort(a, desde, hasta)
    fun sort(a: LongArray, desde: Int, hasta: Int) = ArraysJava.sort(a, desde, hasta)
    fun sort(a: DoubleArray, desde: Int, hasta: Int) = ArraysJava.sort(a, desde, hasta)
    fun binarySearch(a: DoubleArray, clave: Double) = ArraysJava.binarySearch(a, clave)
    fun fill(a: DoubleArray, v: Double) = ArraysJava.fill(a, v)
    fun fill(a: DoubleArray, desde: Int, hasta: Int, v: Double) = ArraysJava.fill(a, desde, hasta, v)
    fun fill(a: IntArray, v: Int) = ArraysJava.fill(a, v)
    fun fill(a: IntArray, desde: Int, hasta: Int, v: Int) = ArraysJava.fill(a, desde, hasta, v)
    fun fill(a: LongArray, v: Long) = ArraysJava.fill(a, v)
    fun fill(a: BooleanArray, v: Boolean) = ArraysJava.fill(a, v)
    fun fill(a: CharArray, v: Char) = ArraysJava.fill(a, v)
    fun <T> fill(a: Array<T>, v: T) = ArraysJava.fill(a, v)
}

/** `java.util.PriorityQueue` en la web: el mismo montículo que Java ([ColaPrioridadJava]). */
typealias PriorityQueue<E> = ColaPrioridadJava<E>

/** `java.util.Locale` en la web: solo su nombre (el idioma de los formatos lo decide `formatear…`). */
class Locale private constructor(private val etiqueta: String) {
    fun toLanguageTag() = etiqueta
    override fun toString() = etiqueta.replace('-', '_')
    override fun equals(other: Any?) = other is Locale && other.etiqueta == etiqueta
    override fun hashCode() = etiqueta.hashCode()

    companion object {
        val ROOT = Locale("")
        val US = Locale("en-US")
        val ENGLISH = Locale("en")
        fun forLanguageTag(t: String) = Locale(t)
        fun getDefault() = Locale("es-ES")
    }
}

/** `java.util.ArrayDeque` en la web: la cola doble de Kotlin con los nombres de Java (offer/poll/peek/push/pop…). */
class ArrayDeque<E>() : AbstractMutableCollection<E>() {
    constructor(capacidad: Int) : this()
    constructor(c: Collection<E>) : this() {
        addAll(c)
    }

    private val d = kotlin.collections.ArrayDeque<E>()
    override val size: Int get() = d.size
    override fun add(element: E): Boolean {
        d.addLast(element)
        return true
    }
    override fun clear() = d.clear()
    override fun iterator(): MutableIterator<E> = d.iterator()
    fun addFirst(e: E) = d.addFirst(e)
    fun addLast(e: E) = d.addLast(e)
    fun offer(e: E) = add(e)
    fun offerFirst(e: E): Boolean {
        d.addFirst(e)
        return true
    }
    fun offerLast(e: E) = add(e)
    fun push(e: E) = d.addFirst(e)
    fun pop(): E = removeFirst()
    fun removeFirst(): E = if (d.isEmpty()) throw NoSuchElementException() else d.removeFirst()
    fun removeLast(): E = if (d.isEmpty()) throw NoSuchElementException() else d.removeLast()
    fun poll(): E? = d.removeFirstOrNull()
    fun pollFirst(): E? = d.removeFirstOrNull()
    fun pollLast(): E? = d.removeLastOrNull()
    fun peek(): E? = d.firstOrNull()
    fun peekFirst(): E? = d.firstOrNull()
    fun peekLast(): E? = d.lastOrNull()
    fun getFirst(): E = if (d.isEmpty()) throw NoSuchElementException() else d.first()
    fun getLast(): E = if (d.isEmpty()) throw NoSuchElementException() else d.last()
    fun element(): E = getFirst()
    fun remove(): E = removeFirst()
}

/**
 * `java.util.IdentityHashMap` en la web: claves comparadas por identidad (`===`). El hash es el de la propia clave (dos objetos idénticos
 * tienen el mismo); dos distintos con el mismo contenido caen juntos pero no se confunden.
 */
class IdentityHashMap<K, V> : AbstractMutableMap<K, V>() {
    private class Clave<K>(val k: K) {
        override fun equals(other: Any?) = other is Clave<*> && other.k === k
        override fun hashCode() = k?.hashCode() ?: 0
    }

    private val m = LinkedHashMap<Clave<K>, V>()

    override fun put(key: K, value: V): V? = m.put(Clave(key), value)
    override fun get(key: K): V? = m[Clave(key)]
    override fun containsKey(key: K) = m.containsKey(Clave(key))
    override fun remove(key: K): V? = m.remove(Clave(key))
    override fun clear() = m.clear()
    override val size: Int get() = m.size

    override val entries: MutableSet<MutableMap.MutableEntry<K, V>>
        get() = m.entries.map { e ->
            object : MutableMap.MutableEntry<K, V> {
                override val key: K get() = e.key.k
                override val value: V get() = e.value
                override fun setValue(newValue: V): V = e.setValue(newValue)
            }
        }.toMutableSet()
}
