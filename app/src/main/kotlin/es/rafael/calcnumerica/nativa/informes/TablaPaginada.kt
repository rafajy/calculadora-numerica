package es.rafael.calcnumerica.nativa.informes

import kotlin.math.max
import kotlin.math.min

/**
 * Una tabla del informe repartida en páginas. El ancho de cada columna es el de su texto más largo; si la tabla no cabe se reduce la letra
 * (de 8,5 a 6,5 pt) y, si aún no cabe, se parte en grupos de columnas que se ponen uno tras otro, repitiendo en cada grupo la primera
 * columna (k, x, t…) para que cada fila se pueda identificar. A lo alto, cada página repite la cabecera, y el título dice «(continúa)».
 * Una celda que no cabe ni en una columna del ancho de la página se recorta con «…» (la tabla entera, con toda la precisión, sale en CSV).
 */
internal object TablaPaginada {
    const val TAM_MAXIMO = 8.5f
    const val TAM_MINIMO = 6.5f
    private const val RELLENO = 3f
    private const val ALTO_FILA = 1.45f
    private const val REFERENCIA = 10f
    private const val CABECERA = 0xFFE6E6E6.toInt()
    private const val CEBRA = 0xFFF6F6F6.toInt()

    /** Un grupo de columnas (índices en la tabla) con el ancho de cada una. */
    class Grupo(val columnas: List<Int>, val anchos: List<Float>)

    class Plan(val tamano: Float, val grupos: List<Grupo>)

    /** Qué tamaño de letra y qué grupos de columnas caben en [disponible] puntos. */
    fun planear(columnas: List<String>, filas: List<List<String>>, disponible: Float, medidor: Medidor): Plan {
        val n = columnas.size
        // los anchos se miden una vez a 10 pt y se escalan (el ancho del texto es proporcional al cuerpo)
        val base = FloatArray(n) { j ->
            max(medidor.ancho(columnas[j], REFERENCIA, Fuente.NEGRITA), filas.maxOfOrNull { medidor.ancho(it.getOrElse(j) { "" }, REFERENCIA, Fuente.MONO) } ?: 0f)
        }
        // (un 3 % de holgura: con la letra real el ancho no es exactamente proporcional al cuerpo)
        fun anchos(t: Float) = base.map { it * t / REFERENCIA * 1.03f + 2 * RELLENO }
        var t = TAM_MAXIMO
        while (t >= TAM_MINIMO - 1e-3f) {
            val a = anchos(t)
            if (a.sum() <= disponible) return Plan(t, listOf(Grupo((0 until n).toList(), a)))
            t -= 0.5f
        }
        t = TAM_MINIMO
        val a = anchos(t)
        if (n == 1) return Plan(t, listOf(Grupo(listOf(0), listOf(min(a[0], disponible)))))
        val primera = min(a[0], disponible / 3f)
        val resto = disponible - primera
        val grupos = ArrayList<Grupo>()
        var j = 1
        while (j < n) {
            val cols = arrayListOf(0)
            val anch = arrayListOf(primera)
            var usado = 0f
            while (j < n) {
                val w = min(a[j], resto)
                if (cols.size > 1 && usado + w > resto) break
                cols.add(j)
                anch.add(w)
                usado += w
                j++
            }
            grupos.add(Grupo(cols, anch))
        }
        return Plan(t, grupos)
    }

    fun dibujar(c: MaquetadorPdf.Cursor, tabla: BloqueInforme.Tabla, modelo: ModeloInforme) {
        val f = c.formato
        val plan = planear(tabla.columnas, tabla.filas, f.anchoUtil, c.medidor)
        val t = plan.tamano
        val alto = t * ALTO_FILA
        val tamTitulo = 9.5f
        val n = tabla.columnas.size
        for (g in plan.grupos) {
            val etiquetaGrupo = if (plan.grupos.size > 1) modelo.columnasDe(g.columnas[1] + 1, g.columnas.last() + 1, n) else null
            val titulo = listOfNotNull(tabla.titulo, etiquetaGrupo).joinToString(" · ")
            val xs = FloatArray(g.columnas.size)
            var x = f.margenIzquierdo
            for (i in g.columnas.indices) { xs[i] = x; x += g.anchos[i] }
            val derecha = x

            fun tituloYCabecera(continua: Boolean) {
                val texto = if (continua) modelo.continua(titulo.ifEmpty { c.seccion.orEmpty() }) else titulo
                if (texto.isNotEmpty()) {
                    for (l in MaquetadorPdf.partir(texto, f.anchoUtil, tamTitulo, Fuente.NEGRITA, c.medidor)) {
                        c.ops.add(OpTexto(f.margenIzquierdo, c.y + tamTitulo, l, tamTitulo, Fuente.NEGRITA, MaquetadorPdf.NEGRO))
                        c.y += tamTitulo * 1.35f
                    }
                    c.y += 1f
                }
                c.ops.add(OpRect(f.margenIzquierdo, c.y, derecha, c.y + alto, CABECERA))
                for (i in g.columnas.indices) {
                    val txt = MaquetadorPdf.recortar(tabla.columnas[g.columnas[i]], g.anchos[i] - 2 * RELLENO, t, Fuente.NEGRITA, c.medidor)
                    c.ops.add(OpTexto(xs[i] + RELLENO, c.y + t * 1.1f, txt, t, Fuente.NEGRITA, MaquetadorPdf.NEGRO))
                }
                c.y += alto
                c.ops.add(OpLinea(f.margenIzquierdo, c.y, derecha, c.y, 0.6f, MaquetadorPdf.GRIS))
            }

            // el título, la cabecera y al menos dos filas van juntos
            val altoTitulo = if (titulo.isNotEmpty()) tamTitulo * 1.35f + 1f else 0f
            c.reservar(altoTitulo + alto * 3)
            tituloYCabecera(continua = false)
            for ((k, fila) in tabla.filas.withIndex()) {
                if (!c.cabe(alto)) {
                    c.cerrarPagina()
                    tituloYCabecera(continua = true)
                }
                if (k % 2 == 1) c.ops.add(OpRect(f.margenIzquierdo, c.y, derecha, c.y + alto, CEBRA))
                for (i in g.columnas.indices) {
                    val celda = fila.getOrElse(g.columnas[i]) { "" }
                    if (celda.isEmpty()) continue
                    val txt = MaquetadorPdf.recortar(celda, g.anchos[i] - 2 * RELLENO, t, Fuente.MONO, c.medidor)
                    c.ops.add(OpTexto(xs[i] + RELLENO, c.y + t * 1.1f, txt, t, Fuente.MONO, MaquetadorPdf.NEGRO))
                }
                c.y += alto
            }
            c.ops.add(OpLinea(f.margenIzquierdo, c.y, derecha, c.y, 0.6f, MaquetadorPdf.GRIS))
            c.y += 10f
        }
    }
}
