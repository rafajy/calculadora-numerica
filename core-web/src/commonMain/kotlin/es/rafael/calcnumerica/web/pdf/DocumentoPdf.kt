package es.rafael.calcnumerica.web.pdf

import kotlin.math.roundToLong

/**
 * Un documento PDF 1.7 escrito a mano (sin bibliotecas), para la versión web: páginas de [ancho] × [alto] puntos con texto, líneas,
 * rectángulos rellenos e imágenes JPEG. Las letras TrueType van incrustadas como Type0/CIDFontType2 con solo los glifos usados
 * ([FuenteTrueType.subconjunto]), sus anchos y un ToUnicode (el texto se puede copiar y buscar). Las coordenadas que recibe son las de la
 * maquetación: en puntos desde la esquina superior izquierda. Referencia: ISO 32000-1 (PDF 1.7), §7 (sintaxis), §9.7 (CIDFonts), §9.10
 * (ToUnicode), §8.9 (imágenes).
 */
class DocumentoPdf(private val ancho: Float, private val alto: Float) {
    private class Letra(val nombre: String, val ttf: FuenteTrueType) {
        val unicode = HashMap<Int, Int>()
    }

    private class Imagen(val jpeg: ByteArray, val anchoPx: Int, val altoPx: Int)

    private val letras = ArrayList<Letra>()
    private val imagenes = ArrayList<Imagen>()
    private val paginas = ArrayList<StringBuilder>()
    private val letrasDePagina = ArrayList<HashSet<Int>>()
    private val imagenesDePagina = ArrayList<HashSet<Int>>()

    /** Añade una letra TrueType y devuelve su número (para [texto]). */
    fun letra(nombre: String, ttf: ByteArray): Int {
        letras.add(Letra(nombre, FuenteTrueType(ttf)))
        return letras.size - 1
    }

    /** ¿Tiene la letra [l] el carácter [cp]? */
    fun tiene(l: Int, cp: Int): Boolean = letras[l].ttf.glifo(cp) != 0

    /** El ancho de [texto] escrito todo con la letra [l] a [tamano] puntos (los caracteres que no tiene, como su glifo «vacío»). */
    fun ancho(texto: String, l: Int, tamano: Float): Float {
        val f = letras[l].ttf
        var s = 0L
        var i = 0
        while (i < texto.length) {
            val cp = puntoDeCodigo(texto, i)
            i += if (cp > 0xFFFF) 2 else 1
            s += f.avanceMilesimas(f.glifo(cp))
        }
        return s / 1000f * tamano
    }

    fun nuevaPagina() {
        paginas.add(StringBuilder())
        letrasDePagina.add(HashSet())
        imagenesDePagina.add(HashSet())
    }

    private val actual: StringBuilder get() = paginas.last()

    /** [texto] con la letra [l] a [tamano] puntos, con la línea base en ([x], [y]) y del color ARGB [color]. Devuelve lo que avanzó. */
    fun texto(x: Float, y: Float, texto: String, l: Int, tamano: Float, color: Int): Float {
        val letra = letras[l]
        val hex = StringBuilder()
        var i = 0
        while (i < texto.length) {
            val cp = puntoDeCodigo(texto, i)
            i += if (cp > 0xFFFF) 2 else 1
            val g = letra.ttf.glifo(cp)
            if (g != 0) letra.unicode.getOrPut(g) { cp }
            hex.append(g.toString(16).padStart(4, '0'))
        }
        letrasDePagina.last().add(l)
        actual.append(rgb(color)).append(" rg\nBT /F").append(l).append(' ').append(num(tamano)).append(" Tf ")
            .append(num(x)).append(' ').append(num(alto - y)).append(" Td <").append(hex).append("> Tj ET\n")
        return ancho(texto, l, tamano)
    }

    fun linea(x1: Float, y1: Float, x2: Float, y2: Float, grosor: Float, color: Int) {
        actual.append(rgb(color)).append(" RG ").append(num(grosor)).append(" w ").append(num(x1)).append(' ').append(num(alto - y1)).append(" m ")
            .append(num(x2)).append(' ').append(num(alto - y2)).append(" l S\n")
    }

    fun rectangulo(izquierda: Float, arriba: Float, derecha: Float, abajo: Float, color: Int) {
        actual.append(rgb(color)).append(" rg ").append(num(izquierda)).append(' ').append(num(alto - abajo)).append(' ')
            .append(num(derecha - izquierda)).append(' ').append(num(abajo - arriba)).append(" re f\n")
    }

    /** Una imagen JPEG de [anchoPx] × [altoPx] píxeles, en el rectángulo dado (en puntos). */
    fun imagenJpeg(jpeg: ByteArray, anchoPx: Int, altoPx: Int, izquierda: Float, arriba: Float, w: Float, h: Float) {
        imagenes.add(Imagen(jpeg, anchoPx, altoPx))
        val n = imagenes.size - 1
        imagenesDePagina.last().add(n)
        actual.append("q ").append(num(w)).append(" 0 0 ").append(num(h)).append(' ').append(num(izquierda)).append(' ').append(num(alto - arriba - h))
            .append(" cm /Im").append(n).append(" Do Q\n")
    }

    /** El documento entero. */
    fun bytes(): ByteArray {
        val salida = Bytes()
        val offsets = ArrayList<Int>()
        // números de objeto: 1 catálogo, 2 árbol de páginas, luego páginas (página + contenido), imágenes, letras (5 cada una), info
        val primeraPagina = 3
        val primeraImagen = primeraPagina + 2 * paginas.size
        val primeraLetra = primeraImagen + imagenes.size
        val info = primeraLetra + 5 * letras.size
        fun objeto(n: Int, cuerpo: Bytes.() -> Unit) {
            while (offsets.size < n) offsets.add(0)
            offsets[n - 1] = salida.tam
            salida.texto("$n 0 obj\n")
            salida.cuerpo()
            salida.texto("\nendobj\n")
        }
        fun flujo(dic: String, datos: ByteArray): Bytes.() -> Unit = {
            texto("<< $dic /Length ${datos.size} >>\nstream\n")
            bytes(datos, 0, datos.size)
            texto("\nendstream")
        }
        salida.texto("%PDF-1.7\n%")
        for (c in intArrayOf(0xE2, 0xE3, 0xCF, 0xD3)) salida.u8(c)
        salida.texto("\n")
        objeto(1) { texto("<< /Type /Catalog /Pages 2 0 R >>") }
        objeto(2) { texto("<< /Type /Pages /Kids [" + paginas.indices.joinToString(" ") { "${primeraPagina + 2 * it} 0 R" } + "] /Count ${paginas.size} >>") }
        for (p in paginas.indices) {
            val fuentes = letrasDePagina[p].sorted().joinToString(" ") { "/F$it ${primeraLetra + 5 * it} 0 R" }
            val ims = imagenesDePagina[p].sorted().joinToString(" ") { "/Im$it ${primeraImagen + it} 0 R" }
            objeto(primeraPagina + 2 * p) {
                texto("<< /Type /Page /Parent 2 0 R /MediaBox [0 0 ${num(ancho)} ${num(alto)}] /Resources << /Font << $fuentes >> /XObject << $ims >> >> /Contents ${primeraPagina + 2 * p + 1} 0 R >>")
            }
            objeto(primeraPagina + 2 * p + 1, flujo("", paginas[p].toString().encodeToByteArray()))
        }
        for ((k, im) in imagenes.withIndex()) {
            objeto(primeraImagen + k, flujo("/Type /XObject /Subtype /Image /Width ${im.anchoPx} /Height ${im.altoPx} /ColorSpace /DeviceRGB /BitsPerComponent 8 /Filter /DCTDecode", im.jpeg))
        }
        for ((k, l) in letras.withIndex()) {
            val n = primeraLetra + 5 * k
            val f = l.ttf
            val nombre = etiquetaSubconjunto(k) + "+" + l.nombre
            val usados = l.unicode.keys.sorted()
            val escala = { v: Int -> (v * 1000L / f.unidadesPorEm).toInt() }
            objeto(n) { texto("<< /Type /Font /Subtype /Type0 /BaseFont /$nombre /Encoding /Identity-H /DescendantFonts [${n + 1} 0 R] /ToUnicode ${n + 4} 0 R >>") }
            val anchos = usados.joinToString(" ") { "$it [${f.avanceMilesimas(it)}]" }
            objeto(n + 1) {
                texto("<< /Type /Font /Subtype /CIDFontType2 /BaseFont /$nombre /CIDSystemInfo << /Registry (Adobe) /Ordering (Identity) /Supplement 0 >> ")
                texto("/FontDescriptor ${n + 2} 0 R /DW ${f.avanceMilesimas(0)} /W [$anchos] /CIDToGIDMap /Identity >>")
            }
            objeto(n + 2) {
                texto("<< /Type /FontDescriptor /FontName /$nombre /Flags 32 /FontBBox [${f.caja.joinToString(" ") { escala(it).toString() }}] /ItalicAngle 0 ")
                texto("/Ascent ${escala(f.ascendente)} /Descent ${escala(f.descendente)} /CapHeight ${escala(f.altoMayusculas)} /StemV 80 /FontFile2 ${n + 3} 0 R >>")
            }
            val sub = f.subconjunto(usados.toSet())
            objeto(n + 3, flujo("/Length1 ${sub.size}", sub))
            objeto(n + 4, flujo("", aUnicode(l.unicode).encodeToByteArray()))
        }
        objeto(info) { texto("<< /Producer (Calculadora Numerica) >>") }
        val xref = salida.tam
        salida.texto("xref\n0 ${info + 1}\n0000000000 65535 f \n")
        for (o in offsets) salida.texto(o.toString().padStart(10, '0') + " 00000 n \n")
        salida.texto("trailer\n<< /Size ${info + 1} /Root 1 0 R /Info $info 0 R >>\nstartxref\n$xref\n%%EOF\n")
        return salida.aArray()
    }

    /** El CMap ToUnicode: de cada glifo usado, el carácter (en UTF-16). */
    private fun aUnicode(m: Map<Int, Int>): String {
        val sb = StringBuilder("/CIDInit /ProcSet findresource begin\n12 dict begin\nbegincmap\n")
        sb.append("/CIDSystemInfo << /Registry (Adobe) /Ordering (UCS) /Supplement 0 >> def\n/CMapName /Adobe-Identity-UCS def\n/CMapType 2 def\n")
        sb.append("1 begincodespacerange\n<0000> <FFFF>\nendcodespacerange\n")
        for (bloque in m.entries.sortedBy { it.key }.chunked(100)) {
            sb.append(bloque.size).append(" beginbfchar\n")
            for ((g, cp) in bloque) sb.append('<').append(g.toString(16).padStart(4, '0')).append("> <").append(utf16(cp)).append(">\n")
            sb.append("endbfchar\n")
        }
        sb.append("endcmap\nCMapName currentdict /CMap defineresource pop\nend\nend\n")
        return sb.toString()
    }

    companion object {
        /** El punto de código en [i] (con los pares sustitutos). */
        fun puntoDeCodigo(s: String, i: Int): Int {
            val c = s[i]
            if (c.isHighSurrogate() && i + 1 < s.length && s[i + 1].isLowSurrogate()) return 0x10000 + ((c.code - 0xD800) shl 10) + (s[i + 1].code - 0xDC00)
            return c.code
        }

        private fun utf16(cp: Int): String = if (cp <= 0xFFFF) cp.toString(16).padStart(4, '0') else {
            val v = cp - 0x10000
            ((0xD800 + (v shr 10)).toString(16) + (0xDC00 + (v and 0x3FF)).toString(16)).uppercase()
        }

        private fun etiquetaSubconjunto(k: Int): String = "CALC" + ('A' + (k / 26) % 26) + ('A' + k % 26)

        /** Un número con a lo sumo 3 decimales y sin exponente (la sintaxis de los números del PDF). */
        internal fun num(x: Float): String {
            val m = (x * 1000.0).roundToLong()
            val signo = if (m < 0) "-" else ""
            val a = kotlin.math.abs(m)
            val ent = a / 1000
            val frac = (a % 1000).toString().padStart(3, '0').trimEnd('0')
            return signo + ent + (if (frac.isEmpty()) "" else ".$frac")
        }

        private fun rgb(argb: Int): String {
            fun c(v: Int) = num((v and 0xFF) / 255f)
            return c(argb shr 16) + " " + c(argb shr 8) + " " + c(argb)
        }
    }
}
