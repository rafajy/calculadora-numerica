package es.rafael.calcnumerica.core.expr

/**
 * Fase 30A (usabilidad, decisión 1): la vista previa en vivo de la calculadora. Solo para una expresión real constante que se pueda compilar con
 * [CompiladorReal] (sin efectos: no crea resultados `eN`, ni toca `ans`, ni asigna); nunca da un error (SPEC §3: los errores salen al calcular).
 * No hay vista previa de un número suelto (repetiría lo escrito) ni de nada que use azar (cambiaría en cada tecla y no coincidiría con el
 * resultado).
 */
object VistaPreviaExpresion {
    /**
     * Prepara la vista previa de [texto] con [contexto] (se compila aquí, en el hilo de quien llama); el valor se obtiene al invocar lo devuelto
     * (`null` si no es finito). `null` si no hay vista previa.
     */
    fun preparar(texto: String, contexto: Contexto): (() -> Double?)? {
        if (texto.isBlank()) return null
        val p = Parser.parsear(texto) as? Parseo.Ok ?: return null
        val s = p.sentencias.singleOrNull() as? SentenciaExpresion ?: return null
        val nodo = s.nodo
        if (nodo is Numero || (nodo is Unario && nodo.operando is Numero)) return null
        if (FuncionesAleatorias.usaAzar(nodo, contexto)) return null
        val f = (CompiladorReal.compilar(texto, emptyList(), contexto) as? Analizado.Ok)?.valor ?: return null
        return { runCatching { f.evaluar(DoubleArray(0)) }.getOrNull()?.takeIf { it.isFinite() } }
    }
}
