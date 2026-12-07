package es.rafael.calcnumerica.nativa.plataforma

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState
import es.rafael.calcnumerica.nativa.dominio.Modulo
import java.awt.FileDialog
import java.awt.Frame
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction

/** Un archivo que no se puede leer: [message] está en español y se muestra tal cual. */
class ArchivoNoLegible(mensaje: String, causa: Throwable? = null) : IOException(mensaje, causa)

/**
 * Leer y escribir los archivos que elige el usuario (en ordenador, con el diálogo de archivos del sistema), con la MISMA API que en Android: un
 * archivo se lee con un límite de tamaño y se decodifica como UTF-8 o, si no lo es, como Windows-1252.
 */
object Documentos {
    const val MAX_BYTES = 20_000_000

    fun leerTexto(resolver: ContentResolver, uri: Uri, maxBytes: Int = MAX_BYTES): String {
        val bytes = try {
            resolver.openInputStream(uri).use { leerLimitado(it, maxBytes) }
        } catch (e: ArchivoNoLegible) {
            throw e
        } catch (e: IOException) {
            throw ArchivoNoLegible("no se pudo leer el archivo (${e.message ?: "error de lectura"})", e)
        }
        return decodificar(bytes)
    }

    /** El nombre del archivo elegido. */
    @Suppress("UNUSED_PARAMETER")
    fun nombre(resolver: ContentResolver, uri: Uri): String? = uri.archivo.name

    fun escribirTexto(resolver: ContentResolver, uri: Uri, texto: String) = escribirBytes(resolver, uri, texto.toByteArray(Charsets.UTF_8))

    fun escribirBytes(resolver: ContentResolver, uri: Uri, bytes: ByteArray) = escribirCon(resolver, uri) { it.write(bytes) }

    fun escribirCon(resolver: ContentResolver, uri: Uri, escribir: (java.io.OutputStream) -> Unit) {
        try {
            resolver.openOutputStream(uri, "wt").use { escribir(it) }
        } catch (e: IOException) {
            throw ArchivoNoLegible("no se pudo guardar el archivo (${e.message ?: "error de escritura"})", e)
        }
    }

    internal fun leerLimitado(entrada: java.io.InputStream, maxBytes: Int): ByteArray {
        val salida = ByteArrayOutputStream()
        val bufer = ByteArray(64 * 1024)
        var total = 0
        while (true) {
            val n = entrada.read(bufer)
            if (n < 0) break
            total += n
            if (total > maxBytes) throw ArchivoNoLegible("el archivo es demasiado grande (más de ${maxBytes / 1_000_000} MB)")
            salida.write(bufer, 0, n)
        }
        return salida.toByteArray()
    }

    fun decodificar(bytes: ByteArray): String {
        val texto = try {
            Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(bytes)).toString()
        } catch (e: CharacterCodingException) {
            String(bytes, Charset.forName("windows-1252"))
        }
        return if (texto.isNotEmpty() && texto[0].code == 0xFEFF) texto.substring(1) else texto
    }
}

/** La extensión de los archivos de un tipo MIME (para el filtro y el nombre del diálogo). */
private fun extension(tipoMime: String): String? = when {
    tipoMime == "application/pdf" -> "pdf"
    tipoMime == "image/png" -> "png"
    tipoMime == "application/json" -> "json"
    tipoMime.startsWith("text/csv") || tipoMime == "text/comma-separated-values" -> "csv"
    tipoMime.startsWith("text/") -> "txt"
    else -> null
}

/** Abre el diálogo de archivos del sistema para guardar ([guardar]) o abrir; devuelve el archivo elegido o `null` si se cancela. */
private fun dialogo(guardar: Boolean, sugerido: String?, extensiones: List<String>): File? {
    val d = FileDialog(null as Frame?, if (guardar) "Guardar" else "Abrir", if (guardar) FileDialog.SAVE else FileDialog.LOAD)
    if (sugerido != null) d.file = sugerido
    if (!guardar && extensiones.isNotEmpty()) d.setFilenameFilter { _, nombre -> extensiones.any { nombre.endsWith(".$it", ignoreCase = true) } }
    d.isVisible = true
    val nombre = d.file ?: return null
    return File(d.directory, nombre)
}

/** El diálogo para CREAR un archivo: se invoca con el nombre sugerido y [alElegir] recibe su [Uri] (o `null` si se cancela). */
@Composable
fun rememberCrearDocumento(tipoMime: String, alElegir: (Uri?) -> Unit): (String) -> Unit {
    val actual = rememberUpdatedState(alElegir)
    return { nombre ->
        val ext = extension(tipoMime)
        val conExtension = if (ext != null && !nombre.endsWith(".$ext", ignoreCase = true)) "$nombre.$ext" else nombre
        actual.value(dialogo(true, conExtension, listOfNotNull(ext))?.let { Uri(it) })
    }
}

/** El diálogo para ABRIR un archivo (de uno de los [tiposMime]); [alElegir] recibe su [Uri] (o `null` si se cancela). */
@Composable
fun rememberAbrirDocumento(tiposMime: Array<String>, alElegir: (Uri?) -> Unit): () -> Unit {
    val actual = rememberUpdatedState(alElegir)
    return { actual.value(dialogo(false, null, tiposMime.mapNotNull { extension(it) })?.let { Uri(it) }) }
}

/** Los accesos directos del icono son de Android: en ordenador no hay. */
object Atajos {
    fun moduloDe(ruta: String?): Modulo? = Modulo.entries.firstOrNull { it.ruta == ruta && it != Modulo.CALCULADORA }

    @Suppress("UNUSED_PARAMETER")
    fun actualizarUltimo(context: Context, modulo: Modulo) = Unit
}

/** Lo que se sabe del entorno (Ajustes → «Acerca de», Diagnóstico): en ordenador, el sistema operativo y Java. */
data class InfoEntorno(
    val versionName: String,
    val versionCode: Long,
    val applicationId: String,
    val modelo: String,
    val release: String,
    val api: Int,
    val abi: String,
    val permisos: List<String>,
    val permisosDeclarados: List<String>,
) {
    val permisosAjenos: List<String> get() = permisos.filterNot { it in permisosDeclarados }
    val permisosPropios: List<String> get() = permisos.filter { it in permisosDeclarados }
}

@Suppress("UNUSED_PARAMETER")
fun leerInfoEntorno(context: Context): InfoEntorno = InfoEntorno(
    versionName = es.rafael.calcnumerica.nativa.VersionApp.NOMBRE,
    versionCode = es.rafael.calcnumerica.nativa.VersionApp.CODIGO.toLong(),
    applicationId = "es.rafael.calcnumerica.nativa (ordenador)",
    modelo = "${System.getProperty("os.name")} ${System.getProperty("os.arch")}",
    release = "Java ${System.getProperty("java.version")}",
    api = 0,
    abi = System.getProperty("os.arch") ?: "?",
    permisos = emptyList(),
    permisosDeclarados = emptyList(),
)
