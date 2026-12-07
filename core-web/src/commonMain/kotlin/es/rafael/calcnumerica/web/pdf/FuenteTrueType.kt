package es.rafael.calcnumerica.web.pdf

/**
 * Una letra TrueType (.ttf) leída de sus bytes: qué glifo tiene cada carácter (tabla `cmap`, formatos 4 y 12), cuánto avanza cada glifo
 * (`hmtx`), sus medidas (`head`, `hhea`, `OS/2`) y un subconjunto con solo los glifos usados ([subconjunto]) para incrustarlo en un PDF.
 * Especificación: Apple TrueType Reference Manual y OpenType 1.9 (tablas cmap, glyf, loca, hmtx).
 */
class FuenteTrueType(private val b: ByteArray) {
    private class Tabla(val offset: Int, val longitud: Int)

    private val tablas = HashMap<String, Tabla>()

    val unidadesPorEm: Int
    val numGlifos: Int
    private val numMetricas: Int
    private val locaLarga: Boolean
    val ascendente: Int
    val descendente: Int
    val altoMayusculas: Int
    val caja: IntArray
    private val cmap = HashMap<Int, Int>()

    init {
        val n = u16(4)
        for (i in 0 until n) {
            val e = 12 + 16 * i
            val etiqueta = (0 until 4).map { (b[e + it].toInt() and 0xFF).toChar() }.joinToString("")
            tablas[etiqueta] = Tabla(u32(e + 8).toInt(), u32(e + 12).toInt())
        }
        val head = tabla("head")
        unidadesPorEm = u16(head + 18)
        caja = intArrayOf(s16(head + 36), s16(head + 38), s16(head + 40), s16(head + 42))
        locaLarga = s16(head + 50) == 1
        numGlifos = u16(tabla("maxp") + 4)
        val hhea = tabla("hhea")
        ascendente = s16(hhea + 4)
        descendente = s16(hhea + 6)
        numMetricas = u16(hhea + 34)
        val os2 = tablas["OS/2"]
        altoMayusculas = if (os2 != null && u16(os2.offset) >= 2 && os2.longitud >= 90) s16(os2.offset + 88) else ascendente
        leerCmap()
    }

    private fun u8(i: Int) = b[i].toInt() and 0xFF
    private fun u16(i: Int) = (u8(i) shl 8) or u8(i + 1)
    private fun s16(i: Int) = u16(i).toShort().toInt()
    private fun u32(i: Int) = (u16(i).toLong() shl 16) or u16(i + 2).toLong()
    private fun tabla(t: String) = tablas[t]?.offset ?: throw IllegalArgumentException("la letra no tiene la tabla $t")

    /** El glifo del carácter [cp] (0 si la letra no lo tiene). */
    fun glifo(cp: Int): Int = cmap[cp] ?: 0

    /** El avance del glifo [g] en unidades de la letra. */
    fun avance(g: Int): Int {
        val hmtx = tabla("hmtx")
        return u16(hmtx + 4 * minOf(g, numMetricas - 1))
    }

    /** El avance de [g] en milésimas del cuerpo (la unidad de los anchos en un PDF). */
    fun avanceMilesimas(g: Int): Int = (avance(g) * 1000L / unidadesPorEm).toInt()

    private fun leerCmap() {
        val c = tabla("cmap")
        val n = u16(c + 2)
        var f4 = -1
        var f12 = -1
        for (i in 0 until n) {
            val plataforma = u16(c + 4 + 8 * i)
            val codificacion = u16(c + 6 + 8 * i)
            val sub = c + u32(c + 8 + 8 * i).toInt()
            val formato = u16(sub)
            if (formato == 12 && (plataforma == 3 && codificacion == 10 || plataforma == 0)) f12 = sub
            if (formato == 4 && (plataforma == 3 && codificacion == 1 || plataforma == 0)) f4 = sub
        }
        if (f4 >= 0) formato4(f4)
        if (f12 >= 0) formato12(f12)
    }

    private fun formato4(s: Int) {
        val segmentos = u16(s + 6) / 2
        val fin = s + 14
        val inicio = fin + 2 * segmentos + 2
        val delta = inicio + 2 * segmentos
        val rango = delta + 2 * segmentos
        for (k in 0 until segmentos) {
            val a = u16(inicio + 2 * k)
            val z = u16(fin + 2 * k)
            val d = u16(delta + 2 * k)
            val r = u16(rango + 2 * k)
            if (a == 0xFFFF) continue
            for (c in a..z) {
                val g = if (r == 0) (c + d) and 0xFFFF else {
                    val dir = rango + 2 * k + r + 2 * (c - a)
                    val v = u16(dir)
                    if (v == 0) 0 else (v + d) and 0xFFFF
                }
                if (g != 0) cmap[c] = g
            }
        }
    }

    private fun formato12(s: Int) {
        val grupos = u32(s + 12).toInt()
        for (k in 0 until grupos) {
            val e = s + 16 + 12 * k
            val a = u32(e).toInt()
            val z = u32(e + 4).toInt()
            val g = u32(e + 8).toInt()
            for (c in a..z) cmap[c] = g + (c - a)
        }
    }

    private fun desplazamientoGlifo(g: Int): Pair<Int, Int> {
        val loca = tabla("loca")
        return if (locaLarga) u32(loca + 4 * g).toInt() to u32(loca + 4 * g + 4).toInt() else 2 * u16(loca + 2 * g) to 2 * u16(loca + 2 * g + 2)
    }

    /** [usados] más los glifos de los que están hechos (los compuestos citan otros). */
    private fun cerrar(usados: Set<Int>): Set<Int> {
        val todos = HashSet(usados)
        todos.add(0)
        val pendientes = ArrayDeque(todos)
        val glyf = tabla("glyf")
        while (pendientes.isNotEmpty()) {
            val g = pendientes.removeFirst()
            if (g >= numGlifos) continue
            val (a, z) = desplazamientoGlifo(g)
            if (z - a < 10 || s16(glyf + a) >= 0) continue
            var p = glyf + a + 10
            while (true) {
                val banderas = u16(p)
                val componente = u16(p + 2)
                if (todos.add(componente)) pendientes.addLast(componente)
                p += 4 + (if (banderas and 1 != 0) 4 else 2)
                p += when {
                    banderas and 8 != 0 -> 2
                    banderas and 0x40 != 0 -> 4
                    banderas and 0x80 != 0 -> 8
                    else -> 0
                }
                if (banderas and 0x20 == 0) break
            }
        }
        return todos
    }

    /**
     * Una letra TrueType con los mismos números de glifo pero solo los contornos de [usados] (y de los que estos citan): los demás quedan
     * vacíos. Así el PDF lleva unos kilobytes y no la letra entera, y el texto puede seguir escribiendo números de glifo (Identity).
     */
    fun subconjunto(usados: Set<Int>): ByteArray {
        val incluidos = cerrar(usados)
        val glyfOrigen = tabla("glyf")
        val glyf = Bytes()
        val loca = Bytes()
        for (g in 0 until numGlifos) {
            loca.u32(glyf.tam.toLong())
            if (g in incluidos) {
                val (a, z) = desplazamientoGlifo(g)
                glyf.bytes(b, glyfOrigen + a, z - a)
                while (glyf.tam % 4 != 0) glyf.u8(0)
            }
        }
        loca.u32(glyf.tam.toLong())
        val nuevas = HashMap<String, ByteArray>()
        for (t in listOf("cvt ", "fpgm", "prep", "hhea", "hmtx", "maxp", "OS/2", "name")) tablas[t]?.let { nuevas[t] = b.copyOfRange(it.offset, it.offset + it.longitud) }
        val head = tablas.getValue("head").let { b.copyOfRange(it.offset, it.offset + it.longitud) }
        head[8] = 0; head[9] = 0; head[10] = 0; head[11] = 0
        head[50] = 0; head[51] = 1
        nuevas["head"] = head
        nuevas["loca"] = loca.aArray()
        nuevas["glyf"] = glyf.aArray()
        // post versión 3: sin nombres de glifo
        tablas["post"]?.let { p -> nuevas["post"] = b.copyOfRange(p.offset, p.offset + 32).also { it[0] = 0; it[1] = 3; it[2] = 0; it[3] = 0 } }
        return montar(nuevas.entries.sortedBy { it.key }.map { it.key to it.value })
    }

    private fun montar(t: List<Pair<String, ByteArray>>): ByteArray {
        val r = Bytes()
        val n = t.size
        var potencia = 1
        var exp = 0
        while (potencia * 2 <= n) {
            potencia *= 2
            exp++
        }
        r.u32(0x00010000L); r.u16(n); r.u16(potencia * 16); r.u16(exp); r.u16(n * 16 - potencia * 16)
        var offset = 12 + 16 * n
        for ((etiqueta, datos) in t) {
            for (c in etiqueta) r.u8(c.code)
            r.u32(sumaControl(datos)); r.u32(offset.toLong()); r.u32(datos.size.toLong())
            offset += (datos.size + 3) / 4 * 4
        }
        for ((_, datos) in t) {
            r.bytes(datos, 0, datos.size)
            while (r.tam % 4 != 0) r.u8(0)
        }
        return r.aArray()
    }

    private fun sumaControl(d: ByteArray): Long {
        var s = 0L
        var i = 0
        while (i < d.size) {
            var v = 0L
            for (k in 0 until 4) v = (v shl 8) or (if (i + k < d.size) (d[i + k].toLong() and 0xFF) else 0L)
            s = (s + v) and 0xFFFFFFFFL
            i += 4
        }
        return s
    }
}

/** Un búfer de bytes que crece (big-endian, como TrueType y PDF). */
internal class Bytes {
    private var a = ByteArray(1024)
    var tam = 0
        private set

    private fun sitio(n: Int) {
        if (tam + n > a.size) a = a.copyOf(maxOf(a.size * 2, tam + n))
    }

    fun u8(v: Int) {
        sitio(1)
        a[tam++] = v.toByte()
    }

    fun u16(v: Int) {
        u8(v ushr 8)
        u8(v)
    }

    fun u32(v: Long) {
        u16((v ushr 16).toInt() and 0xFFFF)
        u16(v.toInt() and 0xFFFF)
    }

    fun bytes(o: ByteArray, desde: Int, n: Int) {
        sitio(n)
        o.copyInto(a, tam, desde, desde + n)
        tam += n
    }

    fun texto(s: String) {
        val t = s.encodeToByteArray()
        bytes(t, 0, t.size)
    }

    fun aArray(): ByteArray = a.copyOf(tam)
}
