package es.rafael.calcnumerica.nativa.informes

import es.rafael.calcnumerica.core.plot.PlotScene
import es.rafael.calcnumerica.nativa.ui.IndicesTexto
import kotlin.math.max
import kotlin.math.min

/** Los tres tipos de letra del informe. */
enum class Fuente { NORMAL, NEGRITA, MONO }

/** Mide el ancho de un texto en puntos (el real usa `Paint.measureText`; las pruebas, uno falso). */
fun interface Medidor {
    fun ancho(texto: String, tamano: Float, fuente: Fuente): Float
}

/** Una página en puntos PostScript (1/72 de pulgada), que es la unidad de `PdfDocument`, con sus márgenes. */
class FormatoPagina(
    val ancho: Float,
    val alto: Float,
    val margenIzquierdo: Float,
    val margenDerecho: Float,
    val margenSuperior: Float,
    val margenInferior: Float,
) {
    val anchoUtil: Float get() = ancho - margenIzquierdo - margenDerecho

    companion object {
        /** A4 (210 × 297 mm = 595 × 842 pt) con márgenes de 17 mm a los lados. */
        val A4 = FormatoPagina(595f, 842f, 48f, 48f, 50f, 56f)
    }
}

/** Lo que se dibuja en una página, ya colocado (coordenadas en puntos desde la esquina superior izquierda; [y] de un texto es su línea base). */
sealed interface Operacion
class OpTexto(val x: Float, val y: Float, val texto: String, val tamano: Float, val fuente: Fuente, val color: Int, val pie: Boolean = false) : Operacion
class OpLinea(val x1: Float, val y1: Float, val x2: Float, val y2: Float, val grosor: Float, val color: Int) : Operacion
class OpRect(val izquierda: Float, val arriba: Float, val derecha: Float, val abajo: Float, val color: Int) : Operacion
class OpGrafico(val escena: PlotScene, val izquierda: Float, val arriba: Float, val ancho: Float, val alto: Float) : Operacion

class PaginaMaquetada(val numero: Int, val operaciones: List<Operacion>)

/**
 * Reparte un [ModeloInforme] en páginas: geometría pura, sin Android (se prueba en la JVM con un [Medidor] falso; el PDF lo escribe
 * [EscritorPdf] ejecutando las operaciones sobre el lienzo de `PdfDocument`). Los párrafos se ajustan al ancho por palabras (y una palabra
 * más larga que la línea se corta), un título de sección no se queda solo al pie de una página, una gráfica que no cabe pasa a la siguiente
 * y las tablas se reparten con [TablaPaginada]. El pie de cada página lleva el [ModeloInforme.pie] y «página i de n».
 */
object MaquetadorPdf {
    internal const val NEGRO = 0xFF202020.toInt()
    internal const val GRIS = 0xFF606060.toInt()
    internal const val GRIS_CLARO = 0xFFB0B0B0.toInt()
    private const val AVISO = 0xFF8A4B00.toInt()

    private const val TAM_TITULO = 16f
    private const val TAM_SUBTITULO = 12f
    private const val TAM_SECCION = 12.5f
    private const val TAM_TEXTO = 9.5f
    private const val TAM_NUMERO = 9f
    private const val TAM_PEQUENO = 8f
    private const val TAM_PIE = 8f
    private const val INTERLINEA = 1.35f

    fun maquetar(original: ModeloInforme, medidor: Medidor, formato: FormatoPagina = FormatoPagina.A4): List<PaginaMaquetada> {
        val modelo = sinIndicesDelicados(original)
        val c = Cursor(formato, medidor)
        c.lineas(modelo.titulo, TAM_TITULO, Fuente.NEGRITA, NEGRO)
        modelo.subtitulo?.let { c.lineas(it, TAM_SUBTITULO, Fuente.NORMAL, GRIS) }
        c.y += 4f
        c.ops.add(OpLinea(formato.margenIzquierdo, c.y, formato.ancho - formato.margenDerecho, c.y, 0.8f, GRIS_CLARO))
        c.y += 8f
        for (b in modelo.bloques) {
            when (b) {
                is BloqueInforme.Seccion -> {
                    // el título no se queda solo al pie: necesita sitio para él y unas líneas de lo que sigue
                    if (!c.alPrincipio()) c.y += 8f
                    c.reservar(TAM_SECCION * INTERLINEA + 3 * TAM_TEXTO * INTERLINEA)
                    c.lineas(b.titulo, TAM_SECCION, Fuente.NEGRITA, NEGRO)
                    c.seccion = b.titulo
                    c.y += 2f
                }
                is BloqueInforme.Parrafo -> {
                    val (tam, fuente, color) = when (b.estilo) {
                        EstiloTexto.NORMAL -> Triple(TAM_TEXTO, Fuente.NORMAL, NEGRO)
                        EstiloTexto.NUMERICO -> Triple(TAM_NUMERO, Fuente.MONO, NEGRO)
                        EstiloTexto.PEQUENO -> Triple(TAM_PEQUENO, Fuente.NORMAL, GRIS)
                        EstiloTexto.AVISO -> Triple(TAM_TEXTO, Fuente.NORMAL, AVISO)
                    }
                    c.lineas(b.texto, tam, fuente, color)
                    c.y += 2f
                }
                is BloqueInforme.Datos -> datos(c, b)
                is BloqueInforme.Tabla -> TablaPaginada.dibujar(c, b, modelo)
                is BloqueInforme.Grafico -> grafico(c, b)
            }
        }
        c.cerrarPagina()
        return pie(c.paginas, modelo, formato, medidor)
    }

    /**
     * El modelo con los subíndices y superíndices escritos como `x_k`, `A^T`, `x^(k+1)` ([IndicesTexto.indicesPlanos]): el PDF incrusta las
     * fuentes del móvil, y en los que no los tienen saldrían rectángulos (en la letra normal, las letras índice; en la monoespaciada, todos).
     */
    internal fun sinIndicesDelicados(m: ModeloInforme): ModeloInforme {
        // el texto normal (sans) solo pierde los índices delicados; el monoespaciado (valores, celdas, párrafos numéricos), todos
        val p = { t: String -> IndicesTexto.indicesPlanos(t, todos = false) }
        val mono = { t: String -> IndicesTexto.indicesPlanos(t, todos = true) }
        val bloques = m.bloques.map { b ->
            when (b) {
                is BloqueInforme.Seccion -> BloqueInforme.Seccion(p(b.titulo))
                is BloqueInforme.Parrafo -> BloqueInforme.Parrafo(if (b.estilo == EstiloTexto.NUMERICO) mono(b.texto) else p(b.texto), b.estilo)
                is BloqueInforme.Datos -> BloqueInforme.Datos(b.filas.map { p(it.first) to mono(it.second) })
                is BloqueInforme.Tabla -> BloqueInforme.Tabla(b.columnas.map(p), b.filas.map { f -> f.map(mono) }, b.titulo?.let(p))
                is BloqueInforme.Grafico -> BloqueInforme.Grafico(b.escena, b.titulo?.let(p))
            }
        }
        return ModeloInforme(p(m.titulo), m.subtitulo?.let(p), p(m.pie), bloques, m.paginaDe, m.continua, m.columnasDe)
    }

    /** Las filas «nombre: valor»: el nombre en negrita en su columna (como mucho el 35 % del ancho) y el valor, monoespaciado, al lado. */
    private fun datos(c: Cursor, b: BloqueInforme.Datos) {
        val f = c.formato
        val anchoClave = min(b.filas.maxOfOrNull { c.medidor.ancho(it.first, TAM_TEXTO, Fuente.NEGRITA) } ?: 0f, f.anchoUtil * 0.35f)
        val xValor = f.margenIzquierdo + anchoClave + 10f
        val anchoValor = f.ancho - f.margenDerecho - xValor
        for ((clave, valor) in b.filas) {
            val lc = partir(clave, anchoClave, TAM_TEXTO, Fuente.NEGRITA, c.medidor)
            val lv = partir(valor, anchoValor, TAM_NUMERO, Fuente.MONO, c.medidor)
            val alto = TAM_TEXTO * INTERLINEA
            for (i in 0 until max(lc.size, lv.size)) {
                c.reservar(alto)
                val base = c.y + TAM_TEXTO
                lc.getOrNull(i)?.let { c.ops.add(OpTexto(f.margenIzquierdo, base, it, TAM_TEXTO, Fuente.NEGRITA, NEGRO)) }
                lv.getOrNull(i)?.let { c.ops.add(OpTexto(xValor, base, it, TAM_NUMERO, Fuente.MONO, NEGRO)) }
                c.y += alto
            }
            c.y += 1.5f
        }
        c.y += 2f
    }

    /** Una gráfica a todo el ancho con proporción 0,62 (como mucho 300 pt de alto), con su título encima en la misma página. */
    private fun grafico(c: Cursor, b: BloqueInforme.Grafico) {
        val f = c.formato
        val ancho = f.anchoUtil
        val alto = min(ancho * 0.62f, 300f)
        val titulo = b.titulo?.let { partir(it, ancho, TAM_TEXTO, Fuente.NEGRITA, c.medidor) }.orEmpty()
        c.reservar(titulo.size * TAM_TEXTO * INTERLINEA + alto + 4f)
        for (l in titulo) {
            c.ops.add(OpTexto(f.margenIzquierdo, c.y + TAM_TEXTO, l, TAM_TEXTO, Fuente.NEGRITA, NEGRO))
            c.y += TAM_TEXTO * INTERLINEA
        }
        c.y += 2f
        c.ops.add(OpGrafico(b.escena, f.margenIzquierdo, c.y, ancho, alto))
        c.y += alto + 10f
    }

    /** El pie de cada página: una raya, el texto del informe a la izquierda y «página i de n» a la derecha. */
    private fun pie(paginas: List<List<Operacion>>, modelo: ModeloInforme, f: FormatoPagina, medidor: Medidor): List<PaginaMaquetada> {
        val n = paginas.size
        val yRaya = f.alto - f.margenInferior + 14f
        val base = yRaya + 12f
        return paginas.mapIndexed { i, ops ->
            val numero = modelo.paginaDe(i + 1, n)
            val anchoNumero = medidor.ancho(numero, TAM_PIE, Fuente.NORMAL)
            val izquierdo = recortar(modelo.pie, f.anchoUtil - anchoNumero - 12f, TAM_PIE, Fuente.NORMAL, medidor)
            PaginaMaquetada(
                i + 1,
                ops + listOf(
                    OpLinea(f.margenIzquierdo, yRaya, f.ancho - f.margenDerecho, yRaya, 0.5f, GRIS_CLARO),
                    OpTexto(f.margenIzquierdo, base, izquierdo, TAM_PIE, Fuente.NORMAL, GRIS, pie = true),
                    OpTexto(f.ancho - f.margenDerecho - anchoNumero, base, numero, TAM_PIE, Fuente.NORMAL, GRIS, pie = true),
                ),
            )
        }
    }

    /**
     * Parte [texto] en líneas de como mucho [ancho] puntos: por palabras, y una palabra más larga que la línea, por caracteres
     * (sin partir un par sustituto). Un salto de línea del texto empieza otra línea; una línea vacía se conserva.
     */
    internal fun partir(texto: String, ancho: Float, tamano: Float, fuente: Fuente, medidor: Medidor): List<String> {
        val lineas = ArrayList<String>()
        for (parrafo in texto.split('\n')) {
            var actual = StringBuilder()
            fun cabe(s: CharSequence) = medidor.ancho(s.toString(), tamano, fuente) <= ancho
            for (palabra in parrafo.split(' ')) {
                val propuesta = if (actual.isEmpty()) palabra else "$actual $palabra"
                if (cabe(propuesta)) {
                    actual = StringBuilder(propuesta)
                    continue
                }
                if (actual.isNotEmpty()) lineas.add(actual.toString())
                // la palabra sola: si no cabe, a trozos
                var resto = palabra
                while (!cabe(resto)) {
                    var corte = resto.length - 1
                    while (corte > 1 && !cabe(resto.substring(0, corte))) corte--
                    if (corte < resto.length && java.lang.Character.isLowSurrogate(resto[corte])) corte--
                    corte = corte.coerceAtLeast(1)
                    lineas.add(resto.substring(0, corte))
                    resto = resto.substring(corte)
                }
                actual = StringBuilder(resto)
            }
            lineas.add(actual.toString())
        }
        return lineas
    }

    /** [texto] recortado con «…» para que quepa en [ancho]. */
    internal fun recortar(texto: String, ancho: Float, tamano: Float, fuente: Fuente, medidor: Medidor): String {
        if (medidor.ancho(texto, tamano, fuente) <= ancho) return texto
        var n = texto.length
        while (n > 0 && medidor.ancho(texto.substring(0, n) + "…", tamano, fuente) > ancho) n--
        if (n > 0 && java.lang.Character.isHighSurrogate(texto[n - 1])) n--
        return if (n == 0) "" else texto.substring(0, n) + "…"
    }

    /** La posición de escritura: la página en curso, la altura [y] y las páginas ya cerradas. */
    internal class Cursor(val formato: FormatoPagina, val medidor: Medidor) {
        val paginas = ArrayList<List<Operacion>>()
        var ops = ArrayList<Operacion>()
        var y = formato.margenSuperior

        /** El título de la última sección (una tabla sin título lo repite al continuar en otra página). */
        var seccion: String? = null
        private val fondo get() = formato.alto - formato.margenInferior

        fun alPrincipio() = y <= formato.margenSuperior + 0.01f
        fun cabe(alto: Float) = y + alto <= fondo + 0.01f

        /** Si no caben [alto] puntos más, pasa a la página siguiente (salvo que ya esté al principio de una). Devuelve si cambió. */
        fun reservar(alto: Float): Boolean {
            if (cabe(alto) || alPrincipio()) return false
            cerrarPagina()
            return true
        }

        fun cerrarPagina() {
            paginas.add(ops)
            ops = ArrayList()
            y = formato.margenSuperior
        }

        /** Un texto ajustado al ancho útil, línea a línea (cambiando de página cuando haga falta). */
        fun lineas(texto: String, tamano: Float, fuente: Fuente, color: Int) {
            for (l in partir(texto, formato.anchoUtil, tamano, fuente, medidor)) {
                reservar(tamano * INTERLINEA)
                ops.add(OpTexto(formato.margenIzquierdo, y + tamano, l, tamano, fuente, color))
                y += tamano * INTERLINEA
            }
        }
    }
}
