package es.rafael.calcnumerica.nativa.escritorio

import es.rafael.calcnumerica.nativa.R
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import org.junit.Test
import org.w3c.dom.Element
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * En ordenador la app no habla del móvil ni de Android: los textos que lo hacen tienen su versión de ordenador (`recursos-escritorio/strings.xml`,
 * con el mismo nombre) y la ayuda, sus frases cambiadas (`recursos-escritorio/sustituciones-raw.json`). «Media móvil» (el suavizado) no es el
 * móvil y se queda. Así un texto nuevo de la app que diga «móvil» no se cuela sin su versión de ordenador.
 */
class TextosOrdenadorTest {
    private val app = File("../app/src/main/res/values/strings.xml")
    private val ordenador = File("src/main/resources/recursos-escritorio/strings.xml")

    /** «móvil», «móviles» o «Android», sin contar «media móvil». */
    private val delMovil = Regex("""\b(m[óo]vil(es)?|Android)\b""", RegexOption.IGNORE_CASE)

    private fun hablaDelMovil(t: String) = delMovil.containsMatchIn(t.replace(Regex("media m[óo]vil", RegexOption.IGNORE_CASE), ""))

    private fun cadenas(f: File): Map<String, String> {
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(f)
        val nodos = doc.getElementsByTagName("string")
        return (0 until nodos.length).associate { val e = nodos.item(it) as Element; e.getAttribute("name") to e.textContent }
    }

    private val marcador = Regex("""%\d+\$[sdf]""")

    @Test
    fun `todo texto de la app que habla del móvil tiene su versión de ordenador`() {
        val propios = cadenas(ordenador)
        val faltan = cadenas(app).filter { (n, t) -> hablaDelMovil(t) && n !in propios }.keys
        assertTrue(faltan.isEmpty(), "sin versión de ordenador: $faltan")
    }

    @Test
    fun `las versiones de ordenador no hablan del móvil, existen en la app y no piden datos nuevos`() {
        val originales = cadenas(app)
        for ((n, t) in cadenas(ordenador)) {
            val original = originales[n]
            assertTrue(original != null, "«$n» no existe en la app")
            assertTrue(!hablaDelMovil(t), "«$n» sigue hablando del móvil: $t")
            // los datos que recibe son los mismos que en Android (puede no usar alguno, pero no uno que no le llega)
            val nuevos = marcador.findAll(t).map { it.value }.toSet() - marcador.findAll(original).map { it.value }.toSet()
            assertTrue(nuevos.isEmpty(), "«$n» usa $nuevos, que no le llegan")
        }
    }

    @Test
    fun `en ordenador los ajustes dicen «este ordenador»`() {
        assertEquals("La app y este ordenador", Textos.cadena(R.string.aj_sec_app))
        assertEquals("Comprobar este ordenador", Textos.cadena(R.string.aj_comprobar_movil))
        assertEquals("Correctas en este ordenador: 3 de 4", Textos.cadena(R.string.av_resumen, 3, 4))
        // lo que no habla del móvil, como en Android
        assertEquals("Media móvil centrada", Textos.cadena(R.string.metodo_suavizado_media_movil))
    }

    @Test
    fun `la ayuda en ordenador no habla del móvil y sigue siendo JSON válido`() {
        val texto = Textos.abrirRaw(R.raw.ayuda).use { it.readBytes().toString(Charsets.UTF_8) }
        val sinMedia = texto.replace(Regex("media m[óo]vil", RegexOption.IGNORE_CASE), "")
        val restos = delMovil.findAll(sinMedia).map { sinMedia.substring((it.range.first - 60).coerceAtLeast(0), (it.range.last + 60).coerceAtMost(sinMedia.lastIndex)) }.toList()
        assertTrue(restos.isEmpty(), "la ayuda aún dice:\n" + restos.joinToString("\n"))
        Json.parseToJsonElement(texto) as JsonElement
        assertTrue("teclado del ordenador" in texto)
    }

    @Test
    fun `cada frase que se cambia en la ayuda sigue estando en la de la app`() {
        // si la ayuda de la app cambia esa frase, la sustitución dejaría de aplicarse sin avisar: esta prueba lo avisa
        val original = File("../app/src/main/res/raw/ayuda.json").readText()
        for ((buscar, _) in Textos.sustitucionesRaw.getValue("ayuda")) assertTrue(buscar in original, "ya no está en ayuda.json: «$buscar»")
    }
}
