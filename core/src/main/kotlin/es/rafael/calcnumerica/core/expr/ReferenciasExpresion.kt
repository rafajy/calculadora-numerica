package es.rafael.calcnumerica.core.expr

/** Qué nombres usa una expresión escrita (sobre el árbol, nunca buscando el texto: `rr` o `sqrt` no usan `r`). */
object ReferenciasExpresion {
    /**
     * Si [fuente] (una sola expresión) usa el nombre [nombre] como variable o función; un índice ligado (`sum(r*x, r, 1, 3)`) no cuenta.
     * `null` si no se puede leer (el error lo dará quien la compile).
     */
    fun usa(fuente: String, nombre: String): Boolean? {
        val nodo = when (val p = Parser.parsear(fuente)) {
            is Parseo.Error -> return null
            is Parseo.Ok -> (p.sentencias.singleOrNull() as? SentenciaExpresion)?.nodo ?: return null
        }
        return nombre in nodo.referencias()
    }
}
