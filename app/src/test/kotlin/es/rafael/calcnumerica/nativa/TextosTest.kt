package es.rafael.calcnumerica.nativa

import es.rafael.calcnumerica.core.common.MetodoId
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertTrue
import org.junit.Test

/** Normas de CLAUDE.md y PLAN.md (decisión 11): todos los textos de la interfaz viven en strings.xml. */
class TextosTest {
    private val strings = File("src/main/res/values/strings.xml")

    private fun nombresDeStrings(): Set<String> {
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(strings)
        val nodos = doc.getElementsByTagName("string")
        return (0 until nodos.length).map { nodos.item(it).attributes.getNamedItem("name").nodeValue }.toSet()
    }

    @Test
    fun `cada metodo tiene su nombre en strings xml`() {
        val nombres = nombresDeStrings()
        val faltan = MetodoId.entries.map { it.claveRecurso }.filter { it !in nombres }
        assertTrue("faltan en strings.xml: $faltan", faltan.isEmpty())
    }

    @Test
    fun `no hay textos de interfaz escritos en el codigo`() {
        // Text("..."), text = "...", contentDescription = "...", title = "...", label = "..." con literal.
        val prohibido = Regex("""(\bText\(\s*"|\b(text|title|label|placeholder|contentDescription)\s*=\s*")""")
        val culpables = File("src/main/kotlin").walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .flatMap { f -> f.readLines().withIndex().filter { (_, l) -> prohibido.containsMatchIn(l) && !l.trimStart().startsWith("//") }.map { "${f.name}:${it.index + 1}" } }
            .toList()
        assertTrue("textos fuera de strings.xml: $culpables", culpables.isEmpty())
    }

    /** Auditoría 2026-11-29, BUG-008 y BUG-009: «Hay 1 resultados más» y «La función: falta escribirlo» (los campos son de los dos géneros). */
    @Test
    fun `los avisos de busqueda tienen plural y el de campo vacio es neutro`() {
        val xml = strings.readText()
        val plural = Regex("""<plurals name="bus_mas_niveles">(.*?)</plurals>""", RegexOption.DOT_MATCHES_ALL).find(xml)
        assertTrue("bus_mas_niveles debe ser <plurals>", plural != null)
        assertTrue(plural!!.groupValues[1], Regex("""quantity="one">Hay %1\${'$'}d resultado más """).containsMatchIn(plural.groupValues[1]))
        assertTrue("rz_falta no debe tener género", !xml.contains("falta escribirlo"))
        // BUG-011: la tabla cuenta FILAS (la fila 0 es el punto inicial), no iteraciones: «4 iteraciones» y «5 iteraciones» se contradecían
        val traza = Regex("""<plurals name="rz_traza_filas">(.*?)</plurals>""", RegexOption.DOT_MATCHES_ALL).find(xml)!!.groupValues[1]
        assertTrue(traza, "fila" in traza && "iteraci" !in traza)
    }
}
