package es.rafael.calcnumerica.nativa.escritorio

import java.io.ByteArrayInputStream
import java.io.InputStream
import java.util.Locale
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element

/**
 * Los textos de la app (los mismos `strings.xml` que Android) para la versión de ordenador: por el número de `R.string.x` (o `R.plurals.x`)
 * se busca su nombre en `recursos/ids_<tipo>.txt` (generado junto a `R`) y su texto en `recursos/strings.xml`, salvo los que en ordenador se
 * dicen de otra forma (los que hablan del móvil o de Android), que están en `recursos-escritorio/strings.xml`.
 *
 * Se procesan como lo hace `aapt` al compilar la app: secuencias de escape (`\'`, `\"`, `\n`, `\t`, `\uXXXX`), espacios repetidos colapsados
 * fuera de comillas y comillas dobles quitadas. Y se formatean como `Resources.getString`: sin argumentos, el texto tal cual (un `%%` se queda
 * así); con argumentos, `String.format` en español de España.
 */
object Textos {
    /** El idioma de los textos (y de `String.format`, como en un móvil en español). */
    val LOCALE: Locale = Locale.forLanguageTag("es-ES")

    private fun ids(tipo: String): List<String> =
        Textos::class.java.getResourceAsStream("/recursos/ids_$tipo.txt")!!.bufferedReader(Charsets.UTF_8).use { it.readText() }.split('\n').filter { it.isNotEmpty() }

    private fun documento(ruta: String) =
        Textos::class.java.getResourceAsStream(ruta)!!.use { DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(it) }

    /** Los de la app y, encima, los de ordenador (`recursos-escritorio/strings.xml`: los que en la app hablan del móvil o de Android). */
    private val documentos by lazy { listOf(documento("/recursos/strings.xml"), documento("/recursos-escritorio/strings.xml")) }

    private val cadenas: Map<String, String> by lazy {
        documentos.fold(emptyMap()) { acumulado, doc ->
            val nodos = doc.getElementsByTagName("string")
            acumulado + (0 until nodos.length).associate { val e = nodos.item(it) as Element; e.getAttribute("name") to desescapar(e.textContent) }
        }
    }

    private val plurales: Map<String, Map<String, String>> by lazy {
        documentos.fold(emptyMap()) { acumulado, doc ->
            val nodos = doc.getElementsByTagName("plurals")
            acumulado + (0 until nodos.length).associate { i ->
                val e = nodos.item(i) as Element
                val items = e.getElementsByTagName("item")
                e.getAttribute("name") to (0 until items.length).associate { val it2 = items.item(it) as Element; it2.getAttribute("quantity") to desescapar(it2.textContent) }
            }
        }
    }

    /**
     * Las frases de los archivos de `res/raw` que en ordenador se dicen de otra forma (las que hablan del móvil), por archivo: pares [frase de la
     * app, frase para ordenador] de `recursos-escritorio/sustituciones-raw.json`.
     */
    internal val sustitucionesRaw: Map<String, List<Pair<String, String>>> by lazy {
        val texto = Textos::class.java.getResourceAsStream("/recursos-escritorio/sustituciones-raw.json")!!.use { it.readBytes().toString(Charsets.UTF_8) }
        Json.parseToJsonElement(texto).jsonObject.filterKeys { !it.startsWith("_") }.mapValues { (_, pares) ->
            pares.jsonArray.map { p -> p.jsonArray.let { it[0].jsonPrimitive.content to it[1].jsonPrimitive.content } }
        }
    }

    /** `R.raw.x` como lo lee `Resources.openRawResource` en ordenador: el archivo de la app con sus [sustitucionesRaw] aplicadas. */
    fun abrirRaw(id: Int): InputStream {
        val ruta = rutaRaw(id)
        val nombre = ruta.substringAfterLast('/').substringBefore('.')
        val pares = sustitucionesRaw[nombre] ?: return Textos::class.java.getResourceAsStream(ruta)!!
        var texto = Textos::class.java.getResourceAsStream(ruta)!!.use { it.readBytes().toString(Charsets.UTF_8) }
        for ((buscar, poner) in pares) texto = texto.replace(buscar, poner)
        return ByteArrayInputStream(texto.toByteArray(Charsets.UTF_8))
    }

    private val nombresCadena by lazy { ids("string") }
    private val nombresPlural by lazy { ids("plurals") }
    private val nombresRaw by lazy { ids("raw") }
    private val nombresFuente by lazy { ids("font") }

    private fun indice(id: Int) = id and 0xFFFF

    /** El texto de `R.string.x` sin formatear. */
    fun cadena(id: Int): String {
        val nombre = nombresCadena.getOrNull(indice(id)) ?: error("recurso de texto desconocido: 0x${id.toString(16)}")
        return cadenas[nombre] ?: error("falta el texto «$nombre»")
    }

    /** El texto de `R.string.x` con [args], como `Resources.getString(id, args)`. */
    fun cadena(id: Int, vararg args: Any?): String = if (args.isEmpty()) cadena(id) else String.format(LOCALE, cadena(id), *args)

    /** La forma de `R.plurals.x` para [n] en español (CLDR: «one» solo para 1; si no hay la forma, «other»). */
    fun plural(id: Int, n: Int, vararg args: Any?): String {
        val nombre = nombresPlural.getOrNull(indice(id)) ?: error("recurso de plural desconocido: 0x${id.toString(16)}")
        val formas = plurales[nombre] ?: error("falta el plural «$nombre»")
        val texto = formas[if (n == 1) "one" else "other"] ?: formas.getValue("other")
        return if (args.isEmpty()) texto else String.format(LOCALE, texto, *args)
    }

    /** La ruta en el classpath de `R.raw.x` o `R.font.x`. */
    fun rutaRaw(id: Int): String = "/recursos/raw/" + archivo("raw", nombresRaw.getOrNull(indice(id)) ?: error("recurso raw desconocido"))

    fun rutaFuente(id: Int): String = "/recursos/font/" + archivo("font", nombresFuente.getOrNull(indice(id)) ?: error("fuente desconocida"))

    private val extensiones = mapOf("raw" to listOf("json", "txt"), "font" to listOf("otf", "ttf"))

    private fun archivo(carpeta: String, nombre: String): String =
        extensiones.getValue(carpeta).map { "$nombre.$it" }.first { Textos::class.java.getResource("/recursos/$carpeta/$it") != null }

    /** Lo que hace `aapt` con el texto de un recurso: escapes, espacios colapsados fuera de comillas, comillas dobles fuera. */
    internal fun desescapar(crudo: String): String {
        val sb = StringBuilder()
        var comillas = false
        var i = 0
        // los espacios que vienen de escapes no se colapsan ni se recortan: se marcan aparte
        val fijos = HashSet<Int>()
        while (i < crudo.length) {
            val c = crudo[i]
            when {
                c == '\\' && i + 1 < crudo.length -> {
                    val d = crudo[i + 1]
                    i += 2
                    when (d) {
                        'n' -> { fijos += sb.length; sb.append('\n') }
                        't' -> { fijos += sb.length; sb.append('\t') }
                        'u' -> { sb.append(crudo.substring(i, i + 4).toInt(16).toChar()); i += 4 }
                        else -> { if (d == ' ') fijos += sb.length; sb.append(d) }
                    }
                }
                c == '"' -> { comillas = !comillas; i++ }
                c.isWhitespace() && !comillas -> {
                    if (sb.isEmpty() || sb.last() != ' ' || (sb.length - 1) in fijos) sb.append(' ')
                    i++
                }
                else -> {
                    if (comillas && c.isWhitespace()) fijos += sb.length
                    sb.append(c)
                    i++
                }
            }
        }
        var ini = 0
        var fin = sb.length
        while (ini < fin && sb[ini] == ' ' && ini !in fijos) ini++
        while (fin > ini && sb[fin - 1] == ' ' && (fin - 1) !in fijos) fin--
        return sb.substring(ini, fin)
    }
}
