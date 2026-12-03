package es.rafael.calcnumerica.nativa.dominio

/**
 * Fase 30B (usabilidad, U11): lo que ofrecen las pantallas vacías en lugar de una frase sola: un ejemplo que se crea con un toque y, en Buscar,
 * búsquedas que se pueden tocar.
 */
object EstadosVacios {
    /** La variable que crea «Crear a = 3 de ejemplo» en Variables vacía. */
    const val VARIABLE_EJEMPLO = "a = 3"

    /** La función que crea «Crear f(x) = x² − 2 de ejemplo» en Funciones vacía. */
    const val FUNCION_EJEMPLO = "f(x) = x^2 - 2"

    /** Búsquedas sugeridas en Buscar (con el campo vacío o sin resultados): un módulo, un método, una función y una tarea. */
    val SUGERENCIAS_BUSQUEDA = listOf("raíces", "integral", "simpson", "matriz", "media", "derivada")
}
