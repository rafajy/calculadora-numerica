package es.rafael.calcnumerica.core.expr

/**
 * Fusión de definiciones importadas con las que ya hay (SPEC §3: «fusión sin sobrescribir nombres»). Una definición
 * importada cuyo nombre ya existe NO sustituye a la existente: se renombra (`a` → `a_2`) y, para que sigan
 * significando lo mismo, también se renombran las referencias que otras definiciones importadas hacen a ella
 * (`b = a+1` importada pasa a `b = a_2+1`), salvo los parámetros de una función, que son locales.
 */
object Fusion {
    class Resultado(val definiciones: List<DefinicionGuardada>, val renombradas: Map<String, String>)

    fun fusionar(existentes: Set<String>, nuevas: List<DefinicionGuardada>): Resultado {
        val usados = HashSet(existentes)
        nuevas.forEach { usados.add(it.nombre) }
        val mapa = LinkedHashMap<String, String>()
        for (d in nuevas) {
            if (d.nombre !in existentes) continue
            var k = 2
            var candidato: String
            do {
                candidato = "${d.nombre}_$k"
                k++
            } while (candidato in usados || candidato in mapa.values)
            mapa[d.nombre] = candidato
        }
        val definiciones = nuevas.map { d ->
            val nombre = mapa[d.nombre] ?: d.nombre
            when (d) {
                is DefinicionGuardada.VariableFija -> d.copy(nombre = nombre)
                is DefinicionGuardada.VariableViva -> d.copy(nombre = nombre, fuente = renombrar(d.fuente, mapa, emptySet()) ?: d.fuente)
                is DefinicionGuardada.Funcion -> d.copy(nombre = nombre, cuerpo = renombrar(d.cuerpo, mapa, d.parametros.toSet()) ?: d.cuerpo)
            }
        }
        return Resultado(definiciones, mapa)
    }

    /**
     * Reescribe [fuente] (una expresión) cambiando los nombres de [mapa] por sus nuevos, en cada aparición como
     * variable o como función, salvo los de [locales]. Trabaja sobre el árbol (no sobre el texto), así que `ab`, `a2`
     * o el nombre dentro de otro nombre no se tocan. `null` si [fuente] no es una expresión válida.
     */
    fun renombrar(fuente: String, mapa: Map<String, String>, locales: Set<String>): String? {
        if (mapa.isEmpty()) return fuente
        val nodo = ((Parser.parsear(fuente) as? Parseo.Ok)?.sentencias?.singleOrNull() as? SentenciaExpresion)?.nodo ?: return null
        val cambios = ArrayList<Triple<Int, String, String>>() // posición, nombre viejo, nombre nuevo
        nodo.recorrerConLigadas { n, ligadas ->
            val nombre = when (n) {
                is Identificador -> n.nombre
                is Llamada -> n.nombre
                else -> return@recorrerConLigadas
            }
            val nuevo = mapa[nombre]
            if (nuevo != null && nombre !in locales && nombre !in ligadas) cambios.add(Triple(n.pos, nombre, nuevo))
        }
        val sb = StringBuilder(fuente)
        for ((pos, viejo, nuevo) in cambios.sortedByDescending { it.first }) {
            if (!fuente.regionMatches(pos, viejo, 0, viejo.length)) return null // el árbol no cuadra con el texto: no se arriesga
            sb.setRange(pos, pos + viejo.length, nuevo)
        }
        return sb.toString()
    }

    /**
     * Como [renombrar], pero para una celda del cuaderno: una expresión, `nombre = expresión` o `f(x) = expresión`. Se
     * renombran las REFERENCIAS (no el nombre que la celda define, que es del cuaderno) y se respetan los parámetros de
     * una función. Devuelve [texto] sin cambios si no se puede leer.
     */
    fun renombrarCelda(texto: String, mapa: Map<String, String>): String {
        if (mapa.isEmpty()) return texto
        val s = (Parser.parsear(texto) as? Parseo.Ok)?.sentencias?.singleOrNull() ?: return texto
        val (nodo, locales) = when (s) {
            is SentenciaExpresion -> s.nodo to emptySet()
            is SentenciaAsignacion -> s.nodo to emptySet()
            is SentenciaFuncion -> s.cuerpo to s.parametros.toSet()
        }
        val cambios = ArrayList<Pair<Int, String>>()
        nodo.recorrerConLigadas { n, ligadas ->
            val nombre = when (n) {
                is Identificador -> n.nombre
                is Llamada -> n.nombre
                else -> return@recorrerConLigadas
            }
            if (nombre !in locales && nombre !in ligadas) mapa[nombre]?.let { cambios.add(n.pos to nombre) }
        }
        val sb = StringBuilder(texto)
        for ((pos, viejo) in cambios.sortedByDescending { it.first }) {
            if (!texto.regionMatches(pos, viejo, 0, viejo.length)) return texto
            sb.setRange(pos, pos + viejo.length, mapa.getValue(viejo))
        }
        return sb.toString()
    }
}
