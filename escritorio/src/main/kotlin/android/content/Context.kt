package android.content

import android.content.res.Resources
import android.net.Uri
import java.io.File
import java.io.InputStream
import java.io.OutputStream

/** Capa de compatibilidad (ordenador): lo que la app usa de `Context` de Android. */
open class Context {
    open val applicationContext: Context get() = this
    val resources: Resources get() = Resources.instancia
    val contentResolver: ContentResolver = ContentResolver()

    /** Donde guarda sus archivos la app: `~/.calculadora-numerica` en ordenador (o la carpeta de la propiedad `calculadora.datos`, para pruebas). */
    open val filesDir: File = (System.getProperty("calculadora.datos")?.let(::File) ?: File(System.getProperty("user.home"), ".calculadora-numerica")).apply { mkdirs() }

    fun getString(id: Int): String = resources.getString(id)

    fun getString(id: Int, vararg args: Any?): String = resources.getString(id, *args)

    @Suppress("UNCHECKED_CAST")
    fun <T> getSystemService(clase: Class<T>): T? = if (clase == ClipboardManager::class.java) ClipboardManager() as T else null
}

/** Capa de compatibilidad (ordenador): leer y escribir el archivo de un [Uri]. */
class ContentResolver {
    fun openInputStream(uri: Uri): InputStream = uri.archivo.inputStream()

    fun openOutputStream(uri: Uri, @Suppress("UNUSED_PARAMETER") modo: String = "w"): OutputStream = uri.archivo.outputStream()
}

/** Capa de compatibilidad (ordenador): el portapapeles del sistema (AWT). */
class ClipboardManager {
    fun setPrimaryClip(clip: ClipData) {
        java.awt.Toolkit.getDefaultToolkit().systemClipboard.setContents(java.awt.datatransfer.StringSelection(clip.texto), null)
    }
}

class ClipData private constructor(val etiqueta: CharSequence, val texto: String) {
    companion object {
        fun newPlainText(etiqueta: CharSequence, texto: CharSequence) = ClipData(etiqueta, texto.toString())
    }
}
