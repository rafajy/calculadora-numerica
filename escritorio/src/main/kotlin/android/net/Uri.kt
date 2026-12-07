package android.net

import java.io.File

/** Capa de compatibilidad (ordenador): un documento elegido en el selector de archivos es un archivo del disco. */
class Uri(val archivo: File) {
    override fun toString(): String = archivo.toURI().toString()

    override fun equals(other: Any?): Boolean = other is Uri && other.archivo == archivo

    override fun hashCode(): Int = archivo.hashCode()
}
