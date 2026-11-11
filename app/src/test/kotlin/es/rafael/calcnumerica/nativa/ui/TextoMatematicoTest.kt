package es.rafael.calcnumerica.nativa.ui

import es.rafael.calcnumerica.nativa.ui.IndicesTexto.Tipo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Subíndices y superíndices que se ven con cualquier fuente: los tramos con letras índice (ᵢ ⱼ ₖ ᵀ ⁽ ⁾…), que en un Xiaomi con MiSans salían como
 * rectángulos, se dibujan con letras normales desplazadas (pantalla) o se escriben `x_k` / `A^T` (PDF). Y la guarda: todo carácter de los textos
 * de la app se ve en ese móvil o se convierte.
 */
class TextoMatematicoTest {
    private fun tramos(s: String, todos: Boolean = true) = IndicesTexto.tramos(s, todos).map { it.texto to it.tipo }

    @Test
    fun enPantallaTodosLosIndicesSeSeparanTambienLasCifras() {
        assertEquals(listOf("x" to Tipo.NORMAL, "i" to Tipo.SUBINDICE, "(k+1)" to Tipo.SUPERINDICE), tramos("xᵢ⁽ᵏ⁺¹⁾"))
        assertEquals(listOf("A" to Tipo.NORMAL, "T" to Tipo.SUPERINDICE, "B" to Tipo.NORMAL), tramos("AᵀB"))
        assertEquals(listOf("C" to Tipo.NORMAL, "2n−1" to Tipo.SUBINDICE), tramos("C₂ₙ₋₁"))
        // la letra monoespaciada del móvil no tiene ₁ (k₁ de RK4 salía en blanco): las cifras también se separan
        assertEquals(listOf("k" to Tipo.NORMAL, "1" to Tipo.SUBINDICE, " = f(t" to Tipo.NORMAL, "n" to Tipo.SUBINDICE, ")" to Tipo.NORMAL), tramos("k₁ = f(tₙ)"))
        assertEquals(listOf("4" to Tipo.NORMAL, "j" to Tipo.SUPERINDICE, " y 2" to Tipo.NORMAL, "s" to Tipo.SUPERINDICE), tramos("4ʲ y 2ˢ"))
        // las primas múltiples, como primas sueltas
        assertEquals(listOf("f′′′(x) y f′′′′(x)" to Tipo.NORMAL), tramos("f‴(x) y f⁗(x)"))
        assertEquals(listOf("ñandú: á é" to Tipo.NORMAL), tramos("ñandú: á é"))
    }

    @Test
    fun enElTextoNormalDelPdfSoloSeSeparanLosDelicados() {
        assertEquals(listOf("x² + h₁ + 2⁻⁵³ + xⁿ" to Tipo.NORMAL), tramos("x² + h₁ + 2⁻⁵³ + xⁿ", todos = false))
        assertEquals(listOf("y" to Tipo.NORMAL, "n+1" to Tipo.SUBINDICE, " = y" to Tipo.NORMAL, "n" to Tipo.SUBINDICE), tramos("yₙ₊₁ = yₙ", todos = false))
    }

    @Test
    fun enPantallaLosIndicesSonLetrasNormalesConEstilo() {
        val a = "Hₖ₊₁ = (I − ρsyᵀ)".conIndices()
        assertEquals("Hk+1 = (I − ρsyT)", a.text)
        assertEquals(2, a.spanStyles.size)
        assertEquals(1 until 4, a.spanStyles[0].start until a.spanStyles[0].end)
        val b = "x² + y₁".conIndices()
        assertEquals("x2 + y1", b.text)
        assertEquals(2, b.spanStyles.size)
        // sin índices, el mismo texto sin estilos
        val c = "ñandú ≤ √2".conIndices()
        assertEquals("ñandú ≤ √2", c.text)
        assertTrue(c.spanStyles.isEmpty())
    }

    @Test
    fun enElPdfSeEscribenComoGuionBajoYCircunflejo() {
        assertEquals("x_i^(k+1) = (b_i − Σ a_(ij)x_j)/a_(ii)", IndicesTexto.indicesPlanos("xᵢ⁽ᵏ⁺¹⁾ = (bᵢ − Σ aᵢⱼxⱼ)/aᵢᵢ"))
        assertEquals("A = A^T", IndicesTexto.indicesPlanos("A = Aᵀ"))
        assertEquals("(b − a)/2^k", IndicesTexto.indicesPlanos("(b − a)/2ᵏ"))
        // en el texto normal las cifras se quedan; en el monoespaciado, también se escriben
        assertEquals("sin cambios: x² h₁", IndicesTexto.indicesPlanos("sin cambios: x² h₁"))
        assertEquals("x^2 h_1 k_1", IndicesTexto.indicesPlanos("x² h₁ k₁", todos = true))
    }

    /** Los literales "…" de una línea de código que no es comentario. */
    private fun literales(archivo: File): List<String> = archivo.readLines().flatMap { l ->
        val t = l.trim()
        if (t.startsWith("*") || t.startsWith("/*") || t.startsWith("//")) emptyList() else Regex("\"([^\"\\\\]|\\\\.)*\"").findAll(t).map { it.value }.toList()
    }

    @Test
    fun todoCaracterDeLosTextosSeVeEnElMovilOSeConvierte() {
        fun lista(nombre: String) = File(javaClass.classLoader!!.getResource("fuentes/$nombre")!!.toURI()).readLines().last { !it.startsWith("#") }.toSet()
        // un texto puede acabar en la letra normal (MiSans + símbolos) o en la monoespaciada (DroidSansMono + respaldo Noto): debe verse en las dos
        val normal = lista("caracteres_movil_xiaomi.txt")
        val mono = lista("caracteres_movil_xiaomi_mono.txt")
        val fuentes = ArrayList<Pair<String, String>>()
        fuentes.add("strings.xml" to File("src/main/res/values/strings.xml").readText())
        fuentes.add("fichas.json" to File("src/main/res/raw/fichas.json").readText())
        for (raiz in listOf("src/main/kotlin", "../core/src/main/kotlin")) {
            File(raiz).walkTopDown().filter { it.extension == "kt" }.forEach { f -> fuentes.add(f.name to literales(f).joinToString("\n")) }
        }
        val malos = HashMap<Char, MutableSet<String>>()
        for ((nombre, texto) in fuentes) for (c in texto) {
            if (c.code < 0xA0 || (c in normal && c in mono) || IndicesTexto.seConvierte(c) || c.isSurrogate() || c.code > 0x2FFF) continue
            malos.getOrPut(c) { HashSet() }.add(nombre)
        }
        assertTrue(
            "caracteres que en el móvil saldrían como rectángulos: " + malos.entries.joinToString { (c, d) -> "U+%04X %s en %s".format(c.code, c, d.take(3)) },
            malos.isEmpty(),
        )
    }
}
