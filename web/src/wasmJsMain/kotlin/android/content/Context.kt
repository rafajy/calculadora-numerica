package android.content

import android.content.res.Resources
import android.net.Uri
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.io.OutputStream

/**
 * Capa de compatibilidad (web): lo poco de `Context` que usan las pantallas. Los archivos van y vienen por el navegador: [ContentResolver]
 * lee los bytes que el usuario eligió (`Uri` con su contenido) y, al cerrar lo escrito, lo entrega para descargarlo.
 */
open class Context {
    open val applicationContext: Context get() = this
    val resources: Resources get() = Resources.instancia
    val contentResolver: ContentResolver = ContentResolver()

    fun getString(id: Int): String = resources.getString(id)
    fun getString(id: Int, vararg args: Any?): String = resources.getString(id, *args)
}

class ContentResolver {
    fun openInputStream(uri: Uri): InputStream = ByteArrayInputStream(uri.contenido ?: throw java.io.IOException("no se puede leer ${uri.nombre}"))

    fun openOutputStream(uri: Uri, @Suppress("UNUSED_PARAMETER") modo: String = "w"): OutputStream =
        object : java.io.ByteArrayOutputStream() {
            override fun close() {
                super.close()
                uri.alEscribir?.invoke(toByteArray())
            }
        }
}

class ClipboardManager {
    fun setPrimaryClip(clip: ClipData) = es.rafael.calcnumerica.nativa.web.Navegador.copiar(clip.texto)
}

class ClipData private constructor(val etiqueta: CharSequence, val texto: String) {
    companion object {
        fun newPlainText(etiqueta: CharSequence, texto: CharSequence) = ClipData(etiqueta, texto.toString())
    }
}
