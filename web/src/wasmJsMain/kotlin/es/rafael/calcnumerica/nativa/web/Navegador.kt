package es.rafael.calcnumerica.nativa.web

import kotlin.js.JsAny
import kotlinx.coroutines.await
import kotlin.js.Promise

/*
 * Lo que la app pide al navegador, por el puente de JavaScript de Kotlin/Wasm: el portapapeles, descargar un archivo, elegir uno para
 * abrirlo, el almacenamiento local (localStorage), descargar las letras y el nombre del navegador.
 */

private fun jsCopiar(t: String): Unit = js("(() => { try { navigator.clipboard.writeText(t); } catch (e) {} })()")
private fun jsAgente(): String = js("navigator.userAgent")
private fun jsPlataforma(): String = js("(navigator.userAgentData && navigator.userAgentData.platform) || navigator.platform || ''")
private fun jsLsLeer(k: String): String? = js("localStorage.getItem(k)")
private fun jsLsEscribir(k: String, v: String): Unit = js("localStorage.setItem(k, v)")
private fun jsLsBorrar(k: String): Unit = js("localStorage.removeItem(k)")
private fun jsLsClaves(): String = js("JSON.stringify(Object.keys(localStorage))")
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

    object Almacen {
        fun leer(clave: String): String? = jsLsLeer(clave)
        fun escribir(clave: String, valor: String) = jsLsEscribir(clave, valor)
        fun borrar(clave: String) = jsLsBorrar(clave)
        fun claves(): List<String> = jsLsClaves().removeSurrounding("[", "]").split(',').filter { it.isNotBlank() }.map { it.trim().removeSurrounding("\"") }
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
