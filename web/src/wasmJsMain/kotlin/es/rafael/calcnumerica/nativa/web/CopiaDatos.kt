package es.rafael.calcnumerica.nativa.web

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlin.js.JsAny
import kotlin.js.JsString
import kotlin.js.Promise
import kotlinx.coroutines.await

/*
 * El archivo de datos (Chrome, Edge y Opera de ordenador: File System Access API). El «asa» del archivo se guarda en IndexedDB (almacén
 * «enlaces»), así que el enlace dura entre sesiones; el navegador puede volver a pedir permiso al abrir la página.
 */

private fun jsPuedeEnlazar(): Boolean = js("typeof showSaveFilePicker === 'function' && typeof FileSystemFileHandle === 'function'")
private fun jsElegirParaGuardar(nombre: String): Promise<JsAny?> = js(
    """showSaveFilePicker({ suggestedName: nombre, types: [{ description: 'Datos de la Calculadora Numérica', accept: { 'application/json': ['.json'] } }] })
        .then((h) => h, () => null)"""
)
private fun jsElegirParaAbrir(): Promise<JsAny?> = js(
    """showOpenFilePicker({ types: [{ description: 'Datos de la Calculadora Numérica', accept: { 'application/json': ['.json'] } }] })
        .then((l) => l[0], () => null)"""
)
private fun jsNombreAsa(h: JsAny): String = js("h.name")
private fun jsLeerAsa(h: JsAny): Promise<JsString?> = js("h.getFile().then((f) => f.text()).catch(() => null)")
private fun jsPermiso(h: JsAny, pedir: Boolean): Promise<JsString> = js(
    """(async () => {
        try {
            const o = { mode: 'readwrite' };
            let p = await h.queryPermission(o);
            if (p !== 'granted' && pedir) p = await h.requestPermission(o);
            return p;
        } catch (e) { return 'denied'; }
    })()"""
)
private fun jsEscribirAsa(h: JsAny, texto: String): Promise<JsString> = js(
    """(async () => {
        try { const w = await h.createWritable(); await w.write(texto); await w.close(); return ''; }
        catch (e) { return String((e && (e.name || e.message)) || e || 'error'); }
    })()"""
)
private fun jsEnlaceGuardar(h: JsAny?): Promise<JsAny?> = js(
    """new Promise((ok) => {
        try {
            const t = globalThis.calcDb.transaction('enlaces', 'readwrite');
            if (h) t.objectStore('enlaces').put(h, 'datos'); else t.objectStore('enlaces').delete('datos');
            t.oncomplete = () => ok(null); t.onerror = () => ok(null); t.onabort = () => ok(null);
        } catch (e) { ok(null); }
    })"""
)
private fun jsEnlaceLeer(): Promise<JsAny?> = js(
    """new Promise((ok) => {
        try {
            const q = globalThis.calcDb.transaction('enlaces', 'readonly').objectStore('enlaces').get('datos');
            q.onsuccess = () => ok(q.result || null); q.onerror = () => ok(null);
        } catch (e) { ok(null); }
    })"""
)
private fun jsAhora(): Double = js("Date.now()")
private fun jsHoy(): String = js("(() => { const d = new Date(); return d.getFullYear() + '-' + String(d.getMonth() + 1).padStart(2, '0') + '-' + String(d.getDate()).padStart(2, '0'); })()")
private fun jsRecargar(): Unit = js("location.reload()")

/**
 * Las copias de los datos de la web en archivos: descargar una copia de todo y cargarla (en cualquier navegador), y el archivo de datos que
 * se reescribe solo tras cada cambio (donde el navegador lo permite). Una copia es un JSON con [FORMATO], la fecha y todas las claves de
 * [Navegador.Almacen.PREFIJOS] (proyectos, variables, historial, cuadernos, ajustes y copias de recuperación), tal cual.
 */
object CopiaDatos {
    const val FORMATO = "calculadora-numerica/copia"
    private const val META_DESCARGA = Navegador.Almacen.PREFIJO_META + "ultima-descarga"
    private const val META_GUARDADO = Navegador.Almacen.PREFIJO_META + "ultimo-guardado-archivo"

    /** El estado del archivo de datos, para Ajustes y el aviso de la parte de abajo. */
    sealed interface Enlace {
        data object Ninguno : Enlace
        data class Conectado(val nombre: String, val ultimo: String?, val error: String?) : Enlace
        data class SinPermiso(val nombre: String) : Enlace
    }

    val puedeEnlazar: Boolean by lazy { runCatching { jsPuedeEnlazar() }.getOrDefault(false) }
    private val _enlace = MutableStateFlow<Enlace>(Enlace.Ninguno)
    val enlace: StateFlow<Enlace> = _enlace
    private var asa: JsAny? = null
    private var sucio = false

    // ---- la copia en sí

    fun json(): String {
        val a = Navegador.Almacen
        val claves = a.claves().filter { k -> a.PREFIJOS.any { k.startsWith(it) } }.sorted()
        return JsonObject(
            mapOf(
                "formato" to JsonPrimitive(FORMATO),
                "version" to JsonPrimitive(1),
                "fecha" to JsonPrimitive(jsAhora().toLong()),
                "claves" to JsonObject(claves.associateWith { JsonPrimitive(a.leer(it)) }),
            ),
        ).toString()
    }

    /** Lo que dice una copia antes de cargarla: su fecha (texto) y cuántos proyectos tiene. */
    data class Resumen(val fecha: String, val proyectos: Int, val claves: Map<String, String>)

    /** Comprueba que [texto] es una copia y la resume; si no lo es, el motivo. */
    fun leerCopia(texto: String): Result<Resumen> = runCatching {
        val d = runCatching { Json.parseToJsonElement(texto).jsonObject }.getOrElse { throw IllegalArgumentException("no es JSON") }
        require(d["formato"]?.jsonPrimitive?.content == FORMATO) { "le falta la marca «$FORMATO»" }
        val claves = (d["claves"] as? JsonObject ?: throw IllegalArgumentException("no tiene datos")).mapValues { it.value.jsonPrimitive.content }
        require(claves.keys.all { k -> Navegador.Almacen.PREFIJOS.any { k.startsWith(it) } }) { "tiene claves que no son de la calculadora" }
        val proyectos = claves["calculadora/datos"]?.let { runCatching { Json.parseToJsonElement(it).jsonObject.getValue("proyectos").jsonArray.size }.getOrNull() }
            ?: throw IllegalArgumentException("no tiene proyectos")
        val fecha = d["fecha"]?.jsonPrimitive?.long?.let { jsFechaHora(it.toDouble()) } ?: "?"
        Resumen(fecha, proyectos, claves)
    }

    /** Sustituye todos los datos por los de [r] y vuelve a abrir la página (la app los lee al empezar). */
    suspend fun cargarYReabrir(r: Resumen) {
        val a = Navegador.Almacen
        for (k in a.claves()) if (a.PREFIJOS.any { k.startsWith(it) } && k !in r.claves) a.borrar(k)
        for ((k, v) in r.claves) a.escribir(k, v)
        esperarEscritura()
        jsRecargar()
    }

    /** Espera (como mucho 3 s) a que IndexedDB haya escrito lo pendiente. */
    suspend fun esperarEscritura() {
        repeat(60) {
            if (Navegador.Almacen.pendientes == 0) return
            delay(50)
        }
    }

    fun descargar() {
        Navegador.descargar("calculadora-datos-${jsHoy()}.json", "application/json", json().encodeToByteArray())
        Navegador.Almacen.escribir(META_DESCARGA, jsAhora().toLong().toString())
    }

    val ultimaDescarga: String? get() = Navegador.Almacen.leer(META_DESCARGA)?.toDoubleOrNull()?.let { jsFechaHora(it) }

    /** Elige un archivo con el selector y devuelve su texto (en cualquier navegador). */
    suspend fun elegirCopia(): String? = Navegador.elegirArchivo(".json,application/json")?.second?.decodeToString()

    // ---- el archivo de datos

    /** Al abrir la página: recupera el enlace guardado, y empieza a guardar en él tras cada cambio. */
    suspend fun iniciar() {
        Navegador.Almacen.alCambiar { sucio = true }
        if (!puedeEnlazar || Navegador.Almacen.modo != Navegador.Almacen.Modo.INDEXEDDB) return
        val h = jsEnlaceLeer().await<JsAny?>() ?: return
        asa = h
        val p = jsPermiso(h, pedir = false).await<JsString>().toString()
        _enlace.value = if (p == "granted") conectado(null) else Enlace.SinPermiso(jsNombreAsa(h))
    }

    /** El bucle que reescribe el archivo de datos tras los cambios (agrupados: como mucho, una vez cada 2 s). */
    suspend fun guardarEnSegundoPlano() {
        while (true) {
            delay(2000)
            if (sucio && _enlace.value is Enlace.Conectado) {
                sucio = false
                escribirArchivo()
            }
        }
    }

    private fun conectado(error: String?): Enlace.Conectado {
        val ultimo = Navegador.Almacen.leer(META_GUARDADO)?.toDoubleOrNull()?.let { jsFechaHora(it) }
        return Enlace.Conectado(jsNombreAsa(asa!!), ultimo, error)
    }

    private suspend fun escribirArchivo() {
        val h = asa ?: return
        val e = jsEscribirAsa(h, json()).await<JsString>().toString()
        if (e.isEmpty()) Navegador.Almacen.escribir(META_GUARDADO, jsAhora().toLong().toString())
        _enlace.value = if (e == "NotAllowedError") Enlace.SinPermiso(jsNombreAsa(h)) else conectado(e.ifEmpty { null })
    }

    /** Usa [h] como archivo de datos: lo recuerda y escribe ya en él. */
    suspend fun enlazarCon(h: JsAny) {
        asa = h
        jsEnlaceGuardar(h).await<JsAny?>()
        _enlace.value = conectado(null)
        escribirArchivo()
    }

    /** «Guardar también en un archivo…»: el selector de guardar, y desde ahí se guarda solo. */
    suspend fun enlazarNuevo() {
        val h = jsElegirParaGuardar("calculadora-datos.json").await<JsAny?>() ?: return
        enlazarCon(h)
    }

    /** «Abrir un archivo de datos…»: el texto del archivo elegido (para confirmar que se carga) y su asa. */
    suspend fun elegirArchivoDeDatos(): Pair<String, JsAny>? {
        val h = jsElegirParaAbrir().await<JsAny?>() ?: return null
        val t = jsLeerAsa(h).await<JsString?>()?.toString() ?: return null
        return t to h
    }

    /** Tras confirmar: carga el archivo elegido y lo deja como archivo de datos. */
    suspend fun cargarArchivoDeDatos(r: Resumen, h: JsAny) {
        asa = h
        jsEnlaceGuardar(h).await<JsAny?>()
        cargarYReabrir(r)
    }

    /** Vuelve a pedir permiso (debe llamarse al tocar un botón: el navegador solo lo pregunta tras un gesto). */
    suspend fun pedirPermiso() {
        val h = asa ?: return
        val p = jsPermiso(h, pedir = true).await<JsString>().toString()
        if (p == "granted") {
            _enlace.value = conectado(null)
            escribirArchivo()
        }
    }

    /** Deja de guardar en el archivo (el archivo se queda como está). */
    suspend fun desenlazar() {
        asa = null
        jsEnlaceGuardar(null).await<JsAny?>()
        _enlace.value = Enlace.Ninguno
    }

    /** Para la autoprueba: el contenido actual del archivo de datos. */
    suspend fun leerArchivoEnlazado(): String? = asa?.let { jsLeerAsa(it).await<JsString?>()?.toString() }
}
