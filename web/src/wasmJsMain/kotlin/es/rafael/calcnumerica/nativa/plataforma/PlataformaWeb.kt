package es.rafael.calcnumerica.nativa.plataforma

import android.content.ContentResolver
import android.content.Context
import android.content.res.Resources
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.text.font.FontFamily
import es.rafael.calcnumerica.nativa.dominio.Modulo
import es.rafael.calcnumerica.nativa.web.Fuentes
import es.rafael.calcnumerica.nativa.web.Navegador
import es.rafael.calcnumerica.nativa.web.Textos
import java.io.IOException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/*
 * La plataforma en la web: los archivos van y vienen por el navegador (guardar = descargar; abrir = elegir con su selector), sin atajos de
 * Android, con las letras que da la página y los textos generados como código.
 */

class ArchivoNoLegible(mensaje: String, causa: Throwable? = null) : IOException(mensaje, causa)

object Documentos {
    const val MAX_BYTES = 20_000_000

    fun leerTexto(resolver: ContentResolver, uri: Uri, maxBytes: Int = MAX_BYTES): String {
        val bytes = try {
            resolver.openInputStream(uri).use { it.readBytes() }
        } catch (e: IOException) {
            throw ArchivoNoLegible("no se pudo leer el archivo (${e.message ?: "error de lectura"})", e)
        }
        if (bytes.size > maxBytes) throw ArchivoNoLegible("el archivo es demasiado grande (más de ${maxBytes / 1_000_000} MB)")
        return decodificar(bytes)
    }

    @Suppress("UNUSED_PARAMETER")
    fun nombre(resolver: ContentResolver, uri: Uri): String? = uri.nombre

    fun escribirTexto(resolver: ContentResolver, uri: Uri, texto: String) = escribirBytes(resolver, uri, texto.encodeToByteArray())

    fun escribirBytes(resolver: ContentResolver, uri: Uri, bytes: ByteArray) = escribirCon(resolver, uri) { it.write(bytes) }

    fun escribirCon(resolver: ContentResolver, uri: Uri, escribir: (java.io.OutputStream) -> Unit) {
        try {
            resolver.openOutputStream(uri, "wt").use { escribir(it) }
        } catch (e: IOException) {
            throw ArchivoNoLegible("no se pudo guardar el archivo (${e.message ?: "error de escritura"})", e)
        }
    }

    /** UTF-8 si lo es (sin la marca BOM); si no, Windows-1252 (lo que guarda Excel en español), como en Android. */
    fun decodificar(bytes: ByteArray): String {
        val texto = try {
            bytes.decodeToString(throwOnInvalidSequence = true)
        } catch (e: CharacterCodingException) {
            windows1252(bytes)
        }
        return if (texto.isNotEmpty() && texto[0].code == 0xFEFF) texto.substring(1) else texto
    }

    private const val ALTOS_1252 = "€\u0081‚ƒ„…†‡ˆ‰Š‹Œ\u008DŽ\u008F\u0090‘’“”•–—˜™š›œ\u009DžŸ"

    private fun windows1252(bytes: ByteArray): String = buildString {
        for (b in bytes) {
            val v = b.toInt() and 0xFF
            append(if (v in 0x80..0x9F) ALTOS_1252[v - 0x80] else v.toChar())
        }
    }
}

private fun extension(tipoMime: String): String? = when {
    tipoMime == "application/pdf" -> "pdf"
    tipoMime == "image/png" -> "png"
    tipoMime == "application/json" -> "json"
    tipoMime.startsWith("text/csv") || tipoMime == "text/comma-separated-values" -> "csv"
    tipoMime.startsWith("text/") -> "txt"
    else -> null
}

/** «Guardar como…»: en la web, el archivo se descarga con ese nombre cuando la app termina de escribirlo. */
@Composable
fun rememberCrearDocumento(tipoMime: String, alElegir: (Uri?) -> Unit): (String) -> Unit {
    val actual = rememberUpdatedState(alElegir)
    return { nombre ->
        val ext = extension(tipoMime)
        val conExtension = if (ext != null && !nombre.endsWith(".$ext", ignoreCase = true)) "$nombre.$ext" else nombre
        actual.value(Uri(conExtension, alEscribir = { bytes -> Navegador.descargar(conExtension, tipoMime, bytes) }))
    }
}

/** «Abrir…»: el selector de archivos del navegador; la app recibe el archivo (con su contenido) o `null`. */
@Composable
fun rememberAbrirDocumento(tiposMime: Array<String>, alElegir: (Uri?) -> Unit): () -> Unit {
    val actual = rememberUpdatedState(alElegir)
    val ambito = rememberCoroutineScope()
    return {
        val aceptar = (tiposMime.mapNotNull { extension(it)?.let { e -> ".$e" } } + tiposMime.filter { '/' in it && '*' !in it }).joinToString(",")
        ambito.launch {
            val elegido = Navegador.elegirArchivo(aceptar)
            actual.value(elegido?.let { (nombre, bytes) -> Uri(nombre, bytes) })
        }
    }
}

object Atajos {
    fun moduloDe(ruta: String?): Modulo? = Modulo.entries.firstOrNull { it.ruta == ruta && it != Modulo.CALCULADORA }

    @Suppress("UNUSED_PARAMETER")
    fun actualizarUltimo(context: Context, modulo: Modulo) = Unit
}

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

/** El entorno en la web: el navegador y su sistema (no hay permisos de Android). */
@Suppress("UNUSED_PARAMETER")
fun leerInfoEntorno(context: Context): InfoEntorno = InfoEntorno(
    versionName = es.rafael.calcnumerica.nativa.VersionApp.NOMBRE,
    versionCode = es.rafael.calcnumerica.nativa.VersionApp.CODIGO.toLong(),
    applicationId = "es.rafael.calcnumerica.nativa (web)",
    modelo = Navegador.nombre(),
    release = Navegador.nombre(),
    api = 0,
    abi = "wasm",
    permisos = emptyList(),
    permisosDeclarados = emptyList(),
)

/** En la web no hay `Dispatchers.IO` (un solo hilo): el de por omisión. */
val DespachadorES: CoroutineDispatcher = Dispatchers.Default

/** En la web la letra monoespaciada la da la página: DejaVu Sans Mono. */
val FamiliaMonoespaciada: FontFamily by lazy {
    FontFamily(androidx.compose.ui.text.platform.Font("dejavu-mono", Fuentes.bytes("DejaVuSansMono.ttf")))
}

/** El texto de `R.raw.x`, generado como código. */
@Suppress("UNUSED_PARAMETER")
fun textoRaw(res: Resources, id: Int): String = Textos.raw(id)

/** El portapapeles del navegador. */
@Suppress("UNUSED_PARAMETER")
fun portapapeles(contexto: Context): android.content.ClipboardManager? = android.content.ClipboardManager()

/** En la web no hay pruebas instrumentadas de Android. */
fun pruebasInstrumentadas(): Boolean = false
