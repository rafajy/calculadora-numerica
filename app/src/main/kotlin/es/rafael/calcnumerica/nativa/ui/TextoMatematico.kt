package es.rafael.calcnumerica.nativa.ui

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.em
import es.rafael.calcnumerica.nativa.dominio.Exponente
import es.rafael.calcnumerica.nativa.dominio.FormatoActual
import es.rafael.calcnumerica.nativa.dominio.FormatoNumeros

/**
 * Subíndices y superíndices que no dependen de la fuente.
 *
 * Los caracteres índice de Unicode no están en todas las fuentes. En un Xiaomi con MiSans (MIUI) faltan las letras índice (ᵢ ⱼ ₖ ₙ ᵀ ⁽ ⁾ ₊…) en
 * la letra normal, y en la MONOESPACIADA (DroidSansMono, cuyo respaldo no pasa por MiSans) faltan además casi todas las cifras índice (₀ ₁ ₅…,
 * ⁰ ⁵…), ⁺ ⁻ ⁱ y la triple prima ‴: salen como rectángulos o en blanco. Por eso en pantalla TODOS los tramos de índices se dibujan con letras
 * normales, más pequeñas y desplazadas ([conIndices]); en el PDF, que incrusta las fuentes del móvil, se escriben `x_(k+1)` / `A^T`
 * ([indicesPlanos]): todos en el texto monoespaciado y solo los delicados en el normal. Los textos de origen no cambian.
 */
object IndicesTexto {
    enum class Tipo { NORMAL, SUBINDICE, SUPERINDICE }

    class Tramo(val texto: String, val tipo: Tipo)

    /** Subíndice: U+2080–U+209C (cifras, signos y letras), ᵢ ᵣ ᵤ ᵥ ᵦ ᵧ ᵨ ᵩ ᵪ (U+1D62–U+1D6A) y ⱼ (U+2C7C). */
    fun esSubindice(c: Char): Boolean = c.code in 0x2080..0x209C || c.code in 0x1D62..0x1D6A || c.code == 0x2C7C

    /** Superíndice: U+2070–U+207F, ¹ ² ³, ʰ…ʸ (U+02B0–U+02B8), ˠ…ˤ (U+02E0–U+02E4) y las letras modificadoras U+1D2C–U+1D61 y U+1D9B–U+1DBF. */
    fun esSuperindice(c: Char): Boolean = c.code in 0x2070..0x207F || c == '¹' || c == '²' || c == '³' || c.code in 0x02B0..0x02B8 ||
        c.code in 0x02E0..0x02E4 || c.code in 0x1D2C..0x1D61 || c.code in 0x1D9B..0x1DBF

    fun esIndice(c: Char): Boolean = esSubindice(c) || esSuperindice(c)

    /** Los que faltan incluso en la letra normal de algunos móviles: todo índice menos las cifras, ⁺ ⁻ ⁿ ⁱ. */
    fun esDelicado(c: Char): Boolean = (esSubindice(c) && c.code !in 0x2080..0x2089) || (esSuperindice(c) && c !in SEGUROS_SUPER)

    private val SEGUROS_SUPER = setOf('⁰', '¹', '²', '³', '⁴', '⁵', '⁶', '⁷', '⁸', '⁹', '⁺', '⁻', 'ⁿ', 'ⁱ')

    /** Primas múltiples que no están en todas las fuentes: se escriben como primas sueltas (′, que sí está en todas). */
    private val PRIMAS = mapOf('‴' to "′′′", '⁗' to "′′′′")

    /** ¿Se escribe de otra manera al mostrarse? (lo usa la prueba que vigila los caracteres de los textos). */
    fun seConvierte(c: Char): Boolean = esIndice(c) || c in PRIMAS

    /** La letra o el signo normal de un índice: ₖ → k, ᵀ → T, ⁽ → (. */
    fun base(c: Char): String = when (c) {
        '⁽', '₍' -> "("
        '⁾', '₎' -> ")"
        '⁺', '₊' -> "+"
        '⁻', '₋' -> "−"
        '⁼', '₌' -> "="
        else -> java.text.Normalizer.normalize(c.toString(), java.text.Normalizer.Form.NFKD).ifEmpty { c.toString() }
    }

    /**
     * El texto partido en tramos normales y tramos de índices. Con [todos], todo tramo de índices se separa; si no, solo los que contienen
     * algún carácter delicado (los demás se quedan como están). Las primas múltiples se sustituyen siempre.
     */
    fun tramos(s: String, todos: Boolean = true): List<Tramo> {
        val res = ArrayList<Tramo>()
        val normal = StringBuilder()
        var i = 0
        while (i < s.length) {
            val c = s[i]
            val tipo = when {
                esSubindice(c) -> Tipo.SUBINDICE
                esSuperindice(c) -> Tipo.SUPERINDICE
                else -> Tipo.NORMAL
            }
            if (tipo == Tipo.NORMAL) { normal.append(PRIMAS[c] ?: c.toString()); i++; continue }
            var j = i
            while (j < s.length && (if (tipo == Tipo.SUBINDICE) esSubindice(s[j]) else esSuperindice(s[j]))) j++
            val tramo = s.substring(i, j)
            if (todos || tramo.any(::esDelicado)) {
                if (normal.isNotEmpty()) { res.add(Tramo(normal.toString(), Tipo.NORMAL)); normal.clear() }
                res.add(Tramo(tramo.map(::base).joinToString(""), tipo))
            } else {
                normal.append(tramo)
            }
            i = j
        }
        if (normal.isNotEmpty()) res.add(Tramo(normal.toString(), Tipo.NORMAL))
        return res
    }

    /**
     * Para el PDF: los tramos de índices como `_k`, `_(k+1)`, `^T`, `^(k+1)` (con paréntesis si tienen más de un carácter y no los traen ya).
     * Con [todos] (texto monoespaciado), todos; si no, solo los delicados.
     */
    fun indicesPlanos(s: String, todos: Boolean = false): String {
        if (s.none { seConvierte(it) }) return s
        return tramos(s, todos).joinToString("") { t ->
            when (t.tipo) {
                Tipo.NORMAL -> t.texto
                else -> {
                    val marca = if (t.tipo == Tipo.SUBINDICE) "_" else "^"
                    val entre = t.texto.length == 1 || (t.texto.startsWith("(") && t.texto.endsWith(")") && t.texto.count { it == '(' } == 1)
                    marca + if (entre) t.texto else "(${t.texto})"
                }
            }
        }
    }
}

/** El texto con sus índices dibujados como letras pequeñas desplazadas, válido con cualquier fuente (ver [IndicesTexto]). */
fun String.conIndices(potencias: Boolean = true): AnnotatedString {
    // fase 29A: con «Exponentes: potencia de 10» en Ajustes, 1,5E-8 se ve 1,5×10⁻⁸ (y el ⁻⁸ se dibuja como los demás índices); con
    // [potencias] = false, tal cual (tras la 30E: la opción «1,5E-8» del propio ajuste debe decir E aunque esté elegida la potencia)
    val texto = if (potencias && FormatoActual.formato.exponente == Exponente.POTENCIA) FormatoNumeros.conPotencias(this) else this
    if (texto.none { IndicesTexto.seConvierte(it) }) return AnnotatedString(texto)
    return buildAnnotatedString {
        for (t in IndicesTexto.tramos(texto, todos = true)) {
            when (t.tipo) {
                IndicesTexto.Tipo.NORMAL -> append(t.texto)
                IndicesTexto.Tipo.SUBINDICE -> withStyle(SpanStyle(baselineShift = BaselineShift(-0.25f), fontSize = 0.72.em)) { append(t.texto) }
                IndicesTexto.Tipo.SUPERINDICE -> withStyle(SpanStyle(baselineShift = BaselineShift(0.45f), fontSize = 0.72.em)) { append(t.texto) }
            }
        }
    }
}
