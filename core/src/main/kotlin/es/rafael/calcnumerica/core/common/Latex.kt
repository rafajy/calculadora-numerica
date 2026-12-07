package es.rafael.calcnumerica.core.common

import es.rafael.calcnumerica.core.plataforma.toDoubleOrNull
import es.rafael.calcnumerica.core.plataforma.textoDouble
import es.rafael.calcnumerica.core.formato.formatearRaiz

/**
 * Fase 25I (PH06): un valor como **LaTeX** (números con coma decimal `{,}` y notación ×10ⁿ, fracciones y múltiplos de π exactos, complejos,
 * vectores y matrices con `pmatrix`, tablas con `tabular`) con los caracteres especiales escapados. Con «todas las cifras» cada número se escribe
 * con la representación más corta que vuelve al mismo double ([leerNumero] lo recupera bit a bit).
 */
object Latex {
    fun escapar(t: String): String = buildString {
        for (c in t) append(
            when (c) {
                '\\' -> "\\textbackslash{}"
                '&', '%', '$', '#', '_', '{', '}' -> "\\$c"
                '~' -> "\\textasciitilde{}"
                '^' -> "\\textasciicircum{}"
                else -> c.toString()
            },
        )
    }

    /** Mantisa y exponente decimales: (−)d.ddd y e, de la representación que vuelve al mismo double (o con 10 cifras). */
    internal fun partes(x: Double, todas: Boolean): Pair<String, Int?> {
        val s = if (todas) textoDouble(x) else "%.10g".formatearRaiz(x)
        val i = s.indexOfFirst { it == 'E' || it == 'e' }
        var m = if (i >= 0) s.substring(0, i) else s
        val e = if (i >= 0) s.substring(i + 1).toInt() else null
        if ('.' in m) m = m.trimEnd('0').trimEnd('.')
        if (m == "-0") m = "0"
        // sin exponente pero muy grande o muy pequeño con %g: ya viene en notación científica; con toString, decimal entre 1e-3 y 1e7
        return m to e?.takeIf { it != 0 }
    }

    fun numero(x: Double, todasLasCifras: Boolean = true, comaDecimal: Boolean = true): String {
        if (x.isNaN()) return "\\text{NaN}"
        if (x.isInfinite()) return if (x > 0) "\\infty" else "-\\infty"
        val (m, e) = partes(x, todasLasCifras)
        val mm = if (comaDecimal) m.replace(".", "{,}") else m
        return if (e == null) mm else "$mm \\times 10^{$e}"
    }

    /** El número de un texto de [numero] (también con punto decimal), o null. */
    fun leerNumero(t: String): Double? {
        val s = t.trim().replace("{,}", ".").replace(Regex("\\s*\\\\times\\s*10\\^\\{(-?\\d+)\\}"), "e$1")
        return when (s) { "\\infty" -> Double.POSITIVE_INFINITY; "-\\infty" -> Double.NEGATIVE_INFINITY; else -> s.toDoubleOrNull() }
    }

    private fun exacto(e: Exacto): String {
        val signo = if (e.num < 0) "-" else ""
        val a = kotlin.math.abs(e.num)
        return when (e) {
            is Exacto.Racional -> if (e.den == 1L) "${e.num}" else "$signo\\frac{$a}{${e.den}}"
            is Exacto.MultiploDePi -> {
                val coef = if (a == 1L) "\\pi" else "$a\\pi"
                if (e.den == 1L) signo + coef else "$signo\\frac{$coef}{${e.den}}"
            }
        }
    }

    fun complejo(re: Double, im: Double, todas: Boolean = true): String {
        val ti = when (im) { 1.0 -> "i"; -1.0 -> "-i"; else -> numero(im, todas) + "i" }
        if (im == 0.0) return numero(re, todas)
        if (re == 0.0) return ti
        return numero(re, todas) + (if (im < 0) " - " + ti.removePrefix("-") else " + $ti")
    }

    fun valor(v: Valor, todasLasCifras: Boolean = true): String {
        val t = todasLasCifras
        return when (v) {
            is Valor.Escalar -> v.exacto?.let { exacto(it) } ?: numero(v.valor, t)
            is Valor.Complejo -> complejo(v.re, v.im, t)
            is Valor.Vector -> "\\begin{pmatrix}" + (0 until v.tamano).joinToString(" & ") { numero(v[it], t) } + "\\end{pmatrix}"
            is Valor.VectorComplejo -> "\\begin{pmatrix}" + (0 until v.tamano).joinToString(" & ") { complejo(v.re(it), v.im(it), t) } + "\\end{pmatrix}"
            is Valor.Matriz -> "\\begin{pmatrix}" + (0 until v.filas).joinToString("\\\\ ") { i -> (0 until v.columnas).joinToString(" & ") { j -> numero(v[i, j], t) } } + "\\end{pmatrix}"
            is Valor.Tabla -> buildString {
                append("\\begin{tabular}{").append("r".repeat(v.columnas.size)).append("}\n")
                append(v.columnas.joinToString(" & ") { escapar(it) }).append(" \\\\\n\\hline\n")
                for (i in 0 until v.numFilas) append(v.columnas.indices.joinToString(" & ") { numero(v[i, it], t) }).append(" \\\\\n")
                append("\\end{tabular}")
            }
            else -> "\\text{" + escapar(v.toString()) + "}"
        }
    }
}

/** Fase 25I: un valor como **Markdown** (números con coma decimal; vectores, matrices y tablas como tablas con `|`). */
object Markdown {
    fun escapar(t: String): String = t.replace("\\", "\\\\").replace("|", "\\|")

    fun numero(x: Double, todasLasCifras: Boolean = true): String {
        if (!x.isFinite()) return if (x.isNaN()) "NaN" else if (x > 0) "∞" else "-∞"
        val (m, e) = Latex.partes(x, todasLasCifras)
        return m.replace('.', ',') + (e?.let { "e$it" } ?: "")
    }

    fun leerNumero(t: String): Double? = t.trim().replace(',', '.').toDoubleOrNull()

    private fun tabla(cabecera: List<String>, filas: List<List<String>>): String = buildString {
        append("| ").append(cabecera.joinToString(" | ") { escapar(it) }).append(" |\n")
        append("|").append(cabecera.joinToString("|") { "---" }).append("|")
        for (f in filas) append("\n| ").append(f.joinToString(" | ")).append(" |")
    }

    fun valor(v: Valor, todasLasCifras: Boolean = true): String {
        val t = todasLasCifras
        fun c(re: Double, im: Double) = Latex.complejo(re, im, t).replace("{,}", ",").replace(Regex(" \\\\times 10\\^\\{(-?\\d+)\\}"), "e$1")
        return when (v) {
            is Valor.Escalar -> v.exacto?.aTexto() ?: numero(v.valor, t)
            is Valor.Complejo -> c(v.re, v.im)
            is Valor.Vector -> tabla(listOf("k", "valor"), (0 until v.tamano).map { listOf("${it + 1}", numero(v[it], t)) })
            is Valor.VectorComplejo -> tabla(listOf("k", "valor"), (0 until v.tamano).map { listOf("${it + 1}", c(v.re(it), v.im(it))) })
            is Valor.Matriz -> tabla((1..v.columnas).map { "$it" }, (0 until v.filas).map { i -> (0 until v.columnas).map { j -> numero(v[i, j], t) } })
            is Valor.Tabla -> tabla(v.columnas, (0 until v.numFilas).map { i -> v.columnas.indices.map { numero(v[i, it], t) } })
            else -> escapar(v.toString())
        }
    }
}
