package android.net

/**
 * Capa de compatibilidad (web): un archivo que el usuario eligió para abrir ([contenido], sus bytes) o para guardar ([alEscribir] recibe
 * los bytes al cerrar lo escrito y el navegador los descarga con [nombre]).
 */
class Uri(val nombre: String, var contenido: ByteArray? = null, val alEscribir: ((ByteArray) -> Unit)? = null) {
    override fun toString(): String = nombre
}
