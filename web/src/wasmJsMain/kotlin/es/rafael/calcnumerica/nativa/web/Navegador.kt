package es.rafael.calcnumerica.nativa.web

import kotlin.js.JsAny
import kotlin.js.JsString
import kotlinx.coroutines.await
import kotlin.js.Promise

/*
 * Lo que la app pide al navegador, por el puente de JavaScript de Kotlin/Wasm: el portapapeles, descargar un archivo, elegir uno para
 * abrirlo, el almacenamiento local (localStorage), descargar las letras y el nombre del navegador.
 */

private fun jsCopiar(t: String): Unit = js("(() => { try { navigator.clipboard.writeText(t); } catch (e) {} })()")
private fun jsAgente(): String = js("navigator.userAgent")
private fun jsPlataforma(): String = js("(navigator.userAgentData && navigator.userAgentData.platform) || navigator.platform || ''")
private fun jsBytesNuevos(n: Int): JsAny = js("new Uint8Array(n)")
private fun jsPonerByte(a: JsAny, i: Int, b: Int): Unit = js("a[i] = b")
private fun jsByte(a: JsAny, i: Int): Int = js("a[i]")
private fun jsLongitud(a: JsAny): Int = js("a.length")
private fun jsDescargar(nombre: String, tipo: String, datos: JsAny): Unit = js(
    """(() => {
        const url = URL.createObjectURL(new Blob([datos], { type: tipo }));
        const a = document.createElement('a');
        a.href = url; a.download = nombre; document.body.appendChild(a); a.click(); a.remove();
        setTimeout(() => URL.revokeObjectURL(url), 10000);
    })()"""
)
private fun jsElegirArchivo(tipos: String): Promise<JsAny?> = js(
    """new Promise((resolver) => {
        const e = document.createElement('input');
        e.type = 'file'; if (tipos) e.accept = tipos;
        e.onchange = () => {
            const f = e.files && e.files[0];
            if (!f) { resolver(null); return; }
            f.arrayBuffer().then((b) => resolver({ nombre: f.name, datos: new Uint8Array(b) }), () => resolver(null));
        };
        e.click();
    })"""
)
private fun jsNombre(o: JsAny): String = js("o.nombre")
private fun jsDatos(o: JsAny): JsAny = js("o.datos")
private fun jsDescargarBytes(url: String): Promise<JsAny?> = js("fetch(url).then((r) => r.ok ? r.arrayBuffer() : null).then((b) => b ? new Uint8Array(b) : null)")

object Navegador {
    fun copiar(texto: String) = jsCopiar(texto)
    fun agente(): String = jsAgente()

    /** El navegador, en palabras («Chrome 120», «Firefox 121»…), sacado del agente de usuario. */
    fun nombre(): String {
        val a = agente()
        for ((marca, clave) in listOf("Edge" to "Edg/", "Opera" to "OPR/", "Chrome" to "Chrome/", "Firefox" to "Firefox/", "Safari" to "Version/")) {
            val i = a.indexOf(clave)
            if (i >= 0) return marca + " " + a.substring(i + clave.length).takeWhile { it.isDigit() }
        }
        return "navegador"
    }

    fun sistema(): String = jsPlataforma()

    /**
     * Lo que la app guarda en el navegador, como claves de texto: en IndexedDB si se puede (cabe mucho más que en localStorage, que da
     * unos 5 MB) y si no en localStorage; si tampoco, solo en memoria ([modo] lo dice, y Ajustes avisa). Se lee todo al abrir la página
     * ([preparar], antes de crear la app) y luego se lee de memoria; cada cambio se escribe enseguida (IndexedDB, en segundo plano).
     */
    object Almacen {
        enum class Modo { INDEXEDDB, LOCALSTORAGE, MEMORIA }

        /** Lo que se guarda (y entra en las copias): datos de la sesión, ajustes de la web y copias de recuperación. */
        val PREFIJOS = listOf("calculadora/", "recuperacion/")

        var modo = Modo.MEMORIA
            private set
        private val datos = HashMap<String, String>()
        private var errorLs = ""
        private val escuchas = ArrayList<() -> Unit>()

        /** El último error al guardar, o "" si lo último se guardó bien. */
        val error: String get() = when (modo) {
            Modo.INDEXEDDB -> jsIdbError()
            Modo.LOCALSTORAGE -> errorLs
            Modo.MEMORIA -> ""
        }

        /** Cambios aún sin escribir en IndexedDB. */
        val pendientes: Int get() = if (modo == Modo.INDEXEDDB) jsIdbPendientes() else 0

        suspend fun preparar() {
            val todo = runCatching { jsIdbAbrir().await<JsString?>()?.toString() }.getOrNull()
            if (todo != null) {
                modo = Modo.INDEXEDDB
                kotlinx.serialization.json.Json.parseToJsonElement(todo).let { it as kotlinx.serialization.json.JsonObject }
                    .forEach { (k, v) -> datos[k] = (v as kotlinx.serialization.json.JsonPrimitive).content }
                // la primera vez: lo que hubiera en localStorage (versiones anteriores) pasa a IndexedDB
                if (datos.isEmpty() && jsLsDisponible()) for (k in clavesLs()) jsLsLeer(k)?.let { escribir(k, it) }
            } else if (jsLsDisponible()) {
                modo = Modo.LOCALSTORAGE
                for (k in clavesLs()) jsLsLeer(k)?.let { datos[k] = it }
            }
            jsPedirPersistencia()
        }

        private fun clavesLs(): List<String> =
            kotlinx.serialization.json.Json.parseToJsonElement(jsLsClaves()).let { it as kotlinx.serialization.json.JsonArray }
                .map { (it as kotlinx.serialization.json.JsonPrimitive).content }
                .filter { k -> PREFIJOS.any { k.startsWith(it) } || k.startsWith(PREFIJO_META) }

        fun leer(clave: String): String? = datos[clave]

        fun escribir(clave: String, valor: String) {
            if (datos[clave] == valor) return
            datos[clave] = valor
            persistir(clave, valor)
        }

        fun borrar(clave: String) {
            if (datos.remove(clave) == null) return
            persistir(clave, null)
        }

        fun claves(): List<String> = datos.keys.toList()

        private fun persistir(clave: String, valor: String?) {
            when (modo) {
                Modo.INDEXEDDB -> jsIdbPoner(clave, valor)
                Modo.LOCALSTORAGE -> if (valor == null) jsLsBorrar(clave) else errorLs = jsLsEscribir(clave, valor)
                Modo.MEMORIA -> Unit
            }
            if (!clave.startsWith(PREFIJO_META)) for (e in escuchas.toList()) e()
        }

        /** [f] se llama tras cada cambio de los datos (no de los apuntes propios de la web, [PREFIJO_META]). */
        fun alCambiar(f: () -> Unit) {
            escuchas += f
        }

        /** Los apuntes de la web sobre sus copias (fecha de la última…): se guardan, pero no van en las copias. */
        const val PREFIJO_META = "calculadora-meta/"
    }

    internal fun aJs(b: ByteArray): JsAny {
        val a = jsBytesNuevos(b.size)
        for (i in b.indices) jsPonerByte(a, i, b[i].toInt() and 0xFF)
        return a
    }

    internal fun deJs(a: JsAny): ByteArray = ByteArray(jsLongitud(a)) { jsByte(a, it).toByte() }

    /** Entrega [bytes] para descargarlos con el [nombre] dado. */
    fun descargar(nombre: String, tipo: String, bytes: ByteArray) = jsDescargar(nombre, tipo, aJs(bytes))

    /** Abre el selector de archivos del navegador; devuelve el nombre y los bytes elegidos, o `null`. */
    suspend fun elegirArchivo(tipos: String): Pair<String, ByteArray>? {
        val r = jsElegirArchivo(tipos).await<JsAny?>() ?: return null
        return jsNombre(r) to deJs(jsDatos(r))
    }

    /** Los bytes de un archivo servido junto a la página, o `null`. */
    suspend fun bytes(url: String): ByteArray? = jsDescargarBytes(url).await<JsAny?>()?.let { deJs(it) }
}
