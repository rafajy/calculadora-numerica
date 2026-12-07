package es.rafael.calcnumerica.web.pdf

import org.apache.pdfbox.Loader
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject
import org.apache.pdfbox.text.PDFTextStripper
import org.junit.Test
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * El PDF escrito a mano de la versión web ([DocumentoPdf]), leído con PDFBox (solo en las pruebas): se abre, tiene las páginas pedidas en
 * A4, el texto con símbolos matemáticos se extrae igual que se escribió (ToUnicode), las letras van incrustadas como subconjuntos pequeños,
 * la imagen está en su página y los anchos coinciden con los de la letra.
 */
class DocumentoPdfTest {
    private val dejavu = File("../escritorio/src/main/resources/fuentes-pdf")
    private fun letra(n: String) = dejavu.resolve(n).readBytes()

    private fun jpeg(): ByteArray {
        val im = BufferedImage(40, 20, BufferedImage.TYPE_INT_RGB)
        for (x in 0 until 40) for (y in 0 until 20) im.setRGB(x, y, if (x < 20) 0x1565C0 else 0xFFB74D)
        return ByteArrayOutputStream().also { ImageIO.write(im, "jpg", it) }.toByteArray()
    }

    private fun documento(): ByteArray {
        val d = DocumentoPdf(595f, 842f)
        val normal = d.letra("DejaVuSans", letra("DejaVuSans.ttf"))
        val negrita = d.letra("DejaVuSans-Bold", letra("DejaVuSans-Bold.ttf"))
        val mono = d.letra("DejaVuSansMono", letra("DejaVuSansMono.ttf"))
        d.nuevaPagina()
        d.texto(48f, 70f, "Raíces: λ₁ ≈ 0,5", negrita, 16f, 0xFF202020.toInt())
        d.texto(48f, 92f, "∫₀¹ √x dx = 2/3 · ñandú", normal, 12f, 0xFF606060.toInt())
        d.texto(48f, 110f, "x* = 1,895494267033981", mono, 9f, 0xFF202020.toInt())
        d.linea(48f, 120f, 547f, 120f, 0.8f, 0xFFB0B0B0.toInt())
        d.rectangulo(48f, 130f, 200f, 145f, 0xFFF0F0F0.toInt())
        d.imagenJpeg(jpeg(), 40, 20, 48f, 160f, 200f, 100f)
        d.nuevaPagina()
        d.texto(48f, 70f, "Página 2 de 2", normal, 8f, 0xFF606060.toInt())
        return d.bytes()
    }

    @Test
    fun `se abre con dos paginas A4 y el texto se extrae igual`() {
        val bytes = documento()
        File("build/informe-web-prueba.pdf").writeBytes(bytes)
        Loader.loadPDF(bytes).use { doc ->
            assertEquals(2, doc.numberOfPages)
            assertEquals(595f, doc.getPage(0).mediaBox.width, 0.5f)
            assertEquals(842f, doc.getPage(0).mediaBox.height, 0.5f)
            val t = PDFTextStripper().getText(doc)
            for (s in listOf("Raíces: λ₁ ≈ 0,5", "∫₀¹ √x dx = 2/3 · ñandú", "x* = 1,895494267033981", "Página 2 de 2")) assertTrue(s in t, "falta «$s» en:\n$t")
        }
    }

    @Test
    fun `las letras van incrustadas como subconjuntos pequenos`() {
        val bytes = documento()
        // tres letras de 340–760 KB: con solo los glifos usados, el PDF entero no pasa de unos cientos de KB
        assertTrue(bytes.size < 300_000, "${bytes.size} bytes")
        Loader.loadPDF(bytes).use { doc ->
            val fuentes = doc.getPage(0).resources.fontNames.map { doc.getPage(0).resources.getFont(it) }
            assertEquals(3, fuentes.size)
            for (f in fuentes) {
                assertTrue(f.isEmbedded, "${f.name} sin incrustar")
                assertTrue(f.name.startsWith("CALC"), f.name)
            }
        }
    }

    @Test
    fun `la imagen esta en su pagina`() {
        Loader.loadPDF(documento()).use { doc ->
            val r = doc.getPage(0).resources
            val ims = r.xObjectNames.map { r.getXObject(it) }.filterIsInstance<PDImageXObject>()
            assertEquals(1, ims.size)
            assertEquals(40, ims[0].width)
        }
    }

    @Test
    fun `los anchos son los de la letra`() {
        val f = FuenteTrueType(letra("DejaVuSans.ttf"))
        val pdfbox = org.apache.pdfbox.pdmodel.font.PDType0Font.load(org.apache.pdfbox.pdmodel.PDDocument(), dejavu.resolve("DejaVuSans.ttf"))
        for (c in "Aa ñλ∫√₀,.0123456789") {
            assertEquals(pdfbox.getStringWidth(c.toString()), f.avanceMilesimas(f.glifo(c.code)).toFloat(), 1f, "ancho de «$c»")
        }
    }
}
