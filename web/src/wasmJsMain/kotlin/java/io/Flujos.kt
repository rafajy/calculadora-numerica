package java.io

/*
 * Capa de compatibilidad (web): los flujos de bytes de `java.io` que usan las pantallas (leer y escribir archivos en memoria) y sus
 * excepciones.
 */

open class IOException(mensaje: String? = null, causa: Throwable? = null) : Exception(mensaje, causa)

abstract class InputStream : AutoCloseable {
    abstract fun read(): Int
    open fun readBytes(): ByteArray {
        val r = ArrayList<Byte>()
        while (true) {
            val b = read()
            if (b < 0) break
            r.add(b.toByte())
        }
        return r.toByteArray()
    }
    override fun close() {}
}

open class ByteArrayInputStream(private val datos: ByteArray) : InputStream() {
    private var i = 0
    override fun read(): Int = if (i < datos.size) datos[i++].toInt() and 0xFF else -1
    override fun readBytes(): ByteArray = datos.copyOfRange(i, datos.size).also { i = datos.size }
}

abstract class OutputStream : AutoCloseable {
    abstract fun write(b: Int)
    open fun write(b: ByteArray) {
        for (x in b) write(x.toInt())
    }
    open fun write(b: ByteArray, desde: Int, n: Int) {
        for (k in desde until desde + n) write(b[k].toInt())
    }
    open fun flush() {}
    override fun close() {}
}

open class ByteArrayOutputStream(capacidad: Int = 32) : OutputStream() {
    private var buf = ByteArray(maxOf(capacidad, 1))
    private var n = 0
    override fun write(b: Int) {
        if (n == buf.size) buf = buf.copyOf(buf.size * 2)
        buf[n++] = b.toByte()
    }
    override fun write(b: ByteArray, desde: Int, n: Int) {
        while (this.n + n > buf.size) buf = buf.copyOf(buf.size * 2)
        b.copyInto(buf, this.n, desde, desde + n)
        this.n += n
    }
    fun toByteArray(): ByteArray = buf.copyOf(n)
    fun size() = n
    override fun toString(): String = buf.copyOf(n).decodeToString()
}

/** Solo el nombre (las copias de recuperación de la web se guardan en el navegador, no en archivos). */
class File(val path: String) {
    constructor(padre: File, hijo: String) : this(padre.path + "/" + hijo)
    val name: String get() = path.substringAfterLast('/')
    override fun toString() = path
    override fun equals(other: Any?) = other is File && other.path == path
    override fun hashCode() = path.hashCode()
}
