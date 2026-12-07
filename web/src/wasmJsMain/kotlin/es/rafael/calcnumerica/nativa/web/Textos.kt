package es.rafael.calcnumerica.nativa.web

import es.rafael.calcnumerica.core.formato.FormateadorPropio
import es.rafael.calcnumerica.core.formato.IdiomaFormato

/**
 * Los textos de la app en la web: los de `strings.xml` (con los de la web encima), generados como código al compilar ([CADENAS],
 * [PLURALES], [RAW]). Se procesan como lo hace `aapt` al compilar la app (escapes, espacios colapsados fuera de comillas, comillas fuera) y
 * se formatean como `Resources.getString`: sin argumentos, el texto tal cual; con argumentos, como `String.format` en español
 * ([FormateadorPropio], idéntico al de Java).
 */
object Textos {
    private val procesadas = HashMap<Int, String>()

    private fun indice(id: Int) = id and 0xFFFF

    /** El texto de `R.string.x` sin formatear. */
    fun cadena(id: Int): String = procesadas.getOrPut(indice(id)) {
        desescapar(CADENAS.getOrNull(indice(id)) ?: error("recurso de texto desconocido: 0x${id.toString(16)}"))
    }

    /** El texto de `R.string.x` con [args], como `Resources.getString(id, args)`. */
    fun cadena(id: Int, vararg args: Any?): String = if (args.isEmpty()) cadena(id) else FormateadorPropio.formatear(IdiomaFormato.ESPANOL, cadena(id), *args)

    /** La forma de `R.plurals.x` para [n] en español (CLDR: «one» solo para 1; si no hay la forma, «other»). */
    fun plural(id: Int, n: Int, vararg args: Any?): String {
        val formas = PLURALES.getOrNull(indice(id)) ?: error("recurso de plural desconocido: 0x${id.toString(16)}")
        val texto = desescapar(formas[if (n == 1) "one" else "other"] ?: formas.getValue("other"))
        return if (args.isEmpty()) texto else FormateadorPropio.formatear(IdiomaFormato.ESPANOL, texto, *args)
    }

    /** El texto de `R.raw.x` (la ayuda, las fichas). */
    fun raw(id: Int): String = RAW.getOrNull(indice(id)) ?: error("recurso raw desconocido")

    /** El archivo de letra de `R.font.x` (se sirve en «fuentes/»). */
    fun archivoFuente(id: Int): String = FUENTES.getOrNull(indice(id)) ?: error("fuente desconocida")

    /** Lo que hace `aapt` con el texto de un recurso: escapes, espacios colapsados fuera de comillas, comillas dobles fuera. */
    internal fun desescapar(crudo: String): String {
        val sb = StringBuilder()
        var comillas = false
        var i = 0
        // los espacios que vienen de escapes no se colapsan ni se recortan: se marcan aparte
        val fijos = HashSet<Int>()
        while (i < crudo.length) {
            val c = crudo[i]
            when {
                c == '\\' && i + 1 < crudo.length -> {
                    val d = crudo[i + 1]
                    i += 2
                    when (d) {
                        'n' -> { fijos += sb.length; sb.append('\n') }
                        't' -> { fijos += sb.length; sb.append('\t') }
                        'u' -> { sb.append(crudo.substring(i, i + 4).toInt(16).toChar()); i += 4 }
                        else -> { if (d == ' ') fijos += sb.length; sb.append(d) }
                    }
                }
                c == '"' -> { comillas = !comillas; i++ }
                c.isWhitespace() && !comillas -> {
                    if (sb.isEmpty() || sb.last() != ' ' || (sb.length - 1) in fijos) sb.append(' ')
                    i++
                }
                else -> {
                    if (comillas && c.isWhitespace()) fijos += sb.length
                    sb.append(c)
                    i++
                }
            }
        }
        var ini = 0
        var fin = sb.length
        while (ini < fin && sb[ini] == ' ' && ini !in fijos) ini++
        while (fin > ini && sb[fin - 1] == ' ' && (fin - 1) !in fijos) fin--
        return sb.substring(ini, fin)
    }
}
