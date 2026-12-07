package java.lang

import kotlin.time.TimeSource

/** `java.lang.System` en la web: lo que usa el motor (copiar arrays, el reloj, un número por objeto). */
object System {
    private val inicio = TimeSource.Monotonic.markNow()

    /** Nanosegundos desde un instante fijo (solo sirven para medir intervalos, como en Java). */
    fun nanoTime(): kotlin.Long = inicio.elapsedNow().inWholeNanoseconds

    fun currentTimeMillis(): kotlin.Long = ahoraMs().toLong()

    /** En la web los objetos sin `hashCode` propio ya tienen uno por identidad; si lo tienen, este vale igual para separar instancias. */
    fun identityHashCode(o: Any?): kotlin.Int = o?.hashCode() ?: 0

    fun lineSeparator(): kotlin.String = "\n"

    /** Copia como Java (bien aunque origen y destino se solapen). */
    fun arraycopy(origen: Any, desde: kotlin.Int, destino: Any, a: kotlin.Int, n: kotlin.Int) {
        when (origen) {
            is DoubleArray -> origen.copyInto(destino as DoubleArray, a, desde, desde + n)
            is IntArray -> origen.copyInto(destino as IntArray, a, desde, desde + n)
            is LongArray -> origen.copyInto(destino as LongArray, a, desde, desde + n)
            is BooleanArray -> origen.copyInto(destino as BooleanArray, a, desde, desde + n)
            is CharArray -> origen.copyInto(destino as CharArray, a, desde, desde + n)
            is ByteArray -> origen.copyInto(destino as ByteArray, a, desde, desde + n)
            is FloatArray -> origen.copyInto(destino as FloatArray, a, desde, desde + n)
            is ShortArray -> origen.copyInto(destino as ShortArray, a, desde, desde + n)
            is Array<*> -> {
                @Suppress("UNCHECKED_CAST")
                (origen as Array<Any?>).copyInto(destino as Array<Any?>, a, desde, desde + n)
            }
            else -> throw IllegalArgumentException("arraycopy: no es un array")
        }
    }
}

private fun ahoraMs(): kotlin.Double = js("Date.now()")
