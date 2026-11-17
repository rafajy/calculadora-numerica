package es.rafael.calcnumerica.nativa.plataforma

import android.content.ContentResolver
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction

/** Un archivo que no se puede leer: [message] está en español y se muestra tal cual. */
class ArchivoNoLegible(mensaje: String, causa: Throwable? = null) : IOException(mensaje, causa)

/**
 * Leer y escribir archivos que elige el usuario con el selector de documentos del sistema (`ACTION_OPEN_DOCUMENT` y
 * `ACTION_CREATE_DOCUMENT`): la app no pide ningún permiso de almacenamiento ni de Internet. Un archivo se lee con un
 * LÍMITE de tamaño y se decodifica como UTF-8; si no lo es (los CSV de Excel en español suelen estar en Windows-1252),
 * como Windows-1252.
 */
object Documentos {
    /** Más grande que esto no es un proyecto ni un CSV razonables (el JSON tiene su propio límite de caracteres). */
    const val MAX_BYTES = 20_000_000

    fun leerTexto(resolver: ContentResolver, uri: Uri, maxBytes: Int = MAX_BYTES): String {
        val bytes = try {
            val entrada = resolver.openInputStream(uri) ?: throw ArchivoNoLegible("no se pudo abrir el archivo")
            entrada.use { leerLimitado(it, maxBytes) }
        } catch (e: ArchivoNoLegible) {
            throw e
        } catch (e: IOException) {
            throw ArchivoNoLegible("no se pudo leer el archivo (${e.message ?: "error de lectura"})", e)
        } catch (e: SecurityException) {
            throw ArchivoNoLegible("no se tiene permiso para leer el archivo", e)
        }
        return decodificar(bytes)
    }

    /** El nombre visible del documento elegido (`OpenableColumns.DISPLAY_NAME`), o `null` si el proveedor no lo da. */
    fun nombre(resolver: ContentResolver, uri: Uri): String? = try {
        resolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst() && !c.isNull(0)) c.getString(0) else null
        }
    } catch (e: RuntimeException) {
        null
    }

    fun escribirTexto(resolver: ContentResolver, uri: Uri, texto: String) = escribirBytes(resolver, uri, texto.toByteArray(Charsets.UTF_8))

    /** Escribe [bytes] tal cual (una imagen PNG, por ejemplo) en el documento elegido, sustituyendo lo que hubiera. */
    fun escribirBytes(resolver: ContentResolver, uri: Uri, bytes: ByteArray) {
        try {
            val salida = resolver.openOutputStream(uri, "wt") ?: throw ArchivoNoLegible("no se pudo abrir el archivo para escribir")
            salida.use { it.write(bytes) }
        } catch (e: ArchivoNoLegible) {
            throw e
        } catch (e: IOException) {
            throw ArchivoNoLegible("no se pudo guardar el archivo (${e.message ?: "error de escritura"})", e)
        } catch (e: SecurityException) {
            throw ArchivoNoLegible("no se tiene permiso para escribir el archivo", e)
        }
    }

    /** Escribe en el documento elegido lo que [escribir] mande al flujo (un PDF, que se genera página a página), sustituyendo lo que hubiera. */
    fun escribirCon(resolver: ContentResolver, uri: Uri, escribir: (java.io.OutputStream) -> Unit) {
        try {
            val salida = resolver.openOutputStream(uri, "wt") ?: throw ArchivoNoLegible("no se pudo abrir el archivo para escribir")
            salida.use { escribir(it) }
        } catch (e: ArchivoNoLegible) {
            throw e
        } catch (e: IOException) {
            throw ArchivoNoLegible("no se pudo guardar el archivo (${e.message ?: "error de escritura"})", e)
        } catch (e: SecurityException) {
            throw ArchivoNoLegible("no se tiene permiso para escribir el archivo", e)
        }
    }

    /** Lee como mucho [maxBytes]; un byte más es «demasiado grande» (se corta sin cargar el resto en memoria). */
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

    /** UTF-8 estricto; si hay bytes que no lo son, Windows-1252. Sin el BOM inicial. */
    fun decodificar(bytes: ByteArray): String {
        val texto = try {
            Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(bytes)).toString()
        } catch (e: CharacterCodingException) {
            String(bytes, Charset.forName("windows-1252"))
        }
        // (el BOM de UTF-8 es el carácter 0xFEFF; se compara por código para no escribirlo suelto en el archivo)
        return if (texto.isNotEmpty() && texto[0].code == 0xFEFF) texto.substring(1) else texto
    }
}

/** Lanza el selector para CREAR un documento: se invoca con el nombre sugerido y [alElegir] recibe su `Uri` (o `null` si se cancela). */
@Composable
fun rememberCrearDocumento(tipoMime: String, alElegir: (Uri?) -> Unit): (String) -> Unit {
    val actual = rememberUpdatedState(alElegir)
    val lanzador = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(tipoMime)) { actual.value(it) }
    return { nombre -> lanzador.launch(nombre) }
}

/** Lanza el selector para ABRIR un documento (de uno de los [tiposMime]); [alElegir] recibe su `Uri` (o `null` si se cancela). */
@Composable
fun rememberAbrirDocumento(tiposMime: Array<String>, alElegir: (Uri?) -> Unit): () -> Unit {
    val actual = rememberUpdatedState(alElegir)
    val lanzador = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { actual.value(it) }
    return { lanzador.launch(tiposMime) }
}
