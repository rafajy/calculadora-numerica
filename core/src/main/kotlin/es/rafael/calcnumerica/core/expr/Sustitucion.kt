package es.rafael.calcnumerica.core.expr

/**
 * Sustituye en una expresión los nombres de [valores] por su texto en cada aparición como variable (`a`) o como
 * «llamada» que en realidad es un producto (`a(x+1)` = a·(x+1)). Trabaja sobre el árbol, como [Fusion.renombrar]: `ab`, `a2` o el
 * nombre dentro de otro nombre no se tocan. El texto va entre paréntesis si es negativo o si está pegado a otra cifra, letra o paréntesis
 * (`2a` → `2(1.5)`, no `21.5`). `null` si [fuente] no es una expresión válida.
 */
object Sustitucion {
    fun sustituir(fuente: String, valores: Map<String, String>): String? {
        val nodo = ((Parser.parsear(fuente) as? Parseo.Ok)?.sentencias?.singleOrNull() as? SentenciaExpresion)?.nodo ?: return null
        val cambios = ArrayList<Pair<Int, String>>() // posición y nombre
        nodo.recorrerConLigadas { n, ligadas ->
            val nombre = when (n) {
                is Identificador -> n.nombre
                is Llamada -> n.nombre
                else -> return@recorrerConLigadas
            }
            if (nombre in valores && nombre !in ligadas) cambios.add(n.pos to nombre)
        }
        val sb = StringBuilder(fuente)
        for ((pos, nombre) in cambios.sortedByDescending { it.first }) {
            if (!fuente.regionMatches(pos, nombre, 0, nombre.length)) return null // el árbol no cuadra con el texto: no se arriesga
            val v = valores.getValue(nombre)
            val antes = fuente.getOrNull(pos - 1)
            val despues = fuente.getOrNull(pos + nombre.length)
            val pegado = (antes != null && (antes.isLetterOrDigit() || antes == '.' || antes == ')' || antes == '_')) ||
                (despues != null && (despues.isLetterOrDigit() || despues == '(' || despues == '.' || despues == '_'))
            val negativo = v.startsWith("-") || v.startsWith("−")
            sb.setRange(pos, pos + nombre.length, if ((pegado || negativo) && !v.startsWith("(")) "($v)" else v)
        }
        return sb.toString()
    }
}
