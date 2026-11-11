package es.rafael.calcnumerica.nativa.dominio

import es.rafael.calcnumerica.core.common.Traza
import es.rafael.calcnumerica.nativa.ui.componentes.cifras

/** Un paso: su [numero] (desde 1), los [valores] de cada columna de la tabla y, si la ficha tiene plantilla, su [explicacion]. */
class Paso(val numero: Int, val valores: List<Pair<String, String>>, val explicacion: String?)

/**
 * El paso a paso de un método (SPEC §15) sobre su tabla de iteraciones ([Traza]): cada fila es un paso con sus valores (10 cifras, como en la
 * tabla) y, si la ficha trae una [plantilla], la frase del paso con `{columna}` sustituido por el valor de esa fila (p. ej. «x = {xₖ}, f(x) =
 * {f(xₖ)}»). `{columna}` de una columna que no existe se deja tal cual; [columnasDesconocidas] lo detecta (lo comprueban las pruebas).
 */
class PasoAPaso(val traza: Traza, val plantilla: String?) {
    val total: Int get() = traza.filas.size

    fun paso(indice: Int): Paso {
        val fila = traza.filas[indice]
        val valores = traza.columnas.mapIndexed { j, c -> c to (fila.getOrNull(j)?.cifras() ?: "—") }
        val texto = plantilla?.let { p -> REGEX.replace(p) { m -> valores.firstOrNull { it.first == m.groupValues[1] }?.second ?: m.value } }
        return Paso(indice + 1, valores, texto)
    }

    companion object {
        private val REGEX = Regex("\\{([^{}]+)\\}")

        /** Las `{columna}` de [plantilla] que no son columnas de la tabla. */
        fun columnasDesconocidas(plantilla: String, columnas: List<String>): List<String> =
            REGEX.findAll(plantilla).map { it.groupValues[1] }.filter { it !in columnas }.toList()
    }
}
