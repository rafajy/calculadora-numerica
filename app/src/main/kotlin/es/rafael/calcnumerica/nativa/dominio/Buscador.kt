package es.rafael.calcnumerica.nativa.dominio

import es.rafael.calcnumerica.core.common.Nivel
import es.rafael.calcnumerica.nativa.sesion.FuncionVista
import java.text.Normalizer

/** Qué es lo que se ha encontrado (el orden es el de las secciones de resultados). */
enum class TipoHallazgo { MODULO, METODO, FUNCION, MIA, AYUDA }

/** Lo que pasa al elegir un hallazgo. */
sealed interface AccionHallazgo {
    /** Abre una pantalla; con [metodo] (fase 29B), el módulo lo deja elegido. */
    data class Abrir(val ruta: String, val metodo: es.rafael.calcnumerica.core.common.MetodoId? = null) : AccionHallazgo

    /** Escribe [texto] en el editor de la calculadora. */
    data class Insertar(val texto: String) : AccionHallazgo
}

/**
 * Una entrada del índice de búsqueda: lo que se muestra ([titulo], [detalle]), dónde lleva ([accion]), desde qué [nivel] se ve y [claves] extra que
 * también se buscan (sinónimos: «rk4», «runge»…).
 */
data class Hallazgo(
    val tipo: TipoHallazgo,
    val titulo: String,
    val detalle: String,
    val accion: AccionHallazgo,
    val nivel: Nivel = Nivel.SIMPLE,
    val claves: String = "",
)

/** Lo que devuelve una búsqueda: lo que se ve con el nivel del proyecto y cuántos hallazgos más hay en niveles superiores. */
data class Busqueda(val hallazgos: List<Hallazgo>, val enNivelesSuperiores: Int)

/**
 * La búsqueda de la barra (fase 16A): sin distinguir mayúsculas ni tildes (`raiz` encuentra «Raíces»), cada palabra de la consulta debe aparecer en el
 * título, el detalle o las claves. Primero lo que EMPIEZA por la consulta, luego lo que la contiene en el título y después el resto; dentro de cada
 * grupo, por tipo (módulos, métodos, funciones, lo del usuario, Ayuda).
 */
object Buscador {
    /** Minúsculas y sin marcas diacríticas (la ñ queda como n: «ano» encuentra «año»). */
    fun normalizar(s: String): String =
        Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "").replace(Regex("\\s+"), " ").trim()

    /** Fase 20B/20C: cada palabra de [consulta] (sin mayúsculas ni tildes) aparece en alguno de los [textos]; una consulta vacía coincide siempre. */
    fun coincide(consulta: String, vararg textos: String): Boolean {
        val palabras = normalizar(consulta).split(' ').filter { it.isNotEmpty() }
        if (palabras.isEmpty()) return true
        val todo = normalizar(textos.joinToString(" "))
        return palabras.all { it in todo }
    }

    /** Fase 20C: las funciones del usuario cuyo nombre, parámetros o cuerpo contienen la [consulta]. */
    fun filtrarFunciones(funciones: List<FuncionVista>, consulta: String): List<FuncionVista> = funciones.filter { coincide(consulta, it.descripcion) }

    fun buscar(consulta: String, indice: List<Hallazgo>, nivel: Nivel, todosLosNiveles: Boolean = false): Busqueda {
        val q = normalizar(consulta)
        if (q.isEmpty()) return Busqueda(emptyList(), 0)
        val palabras = q.split(' ')
        val encontrados = indice.mapNotNull { h ->
            val titulo = normalizar(h.titulo)
            val todo = "$titulo ${normalizar(h.detalle)} ${normalizar(h.claves)}"
            if (palabras.all { it in todo }) {
                val rango = when {
                    titulo.startsWith(q) || titulo.split(' ', '(', '-').any { it.startsWith(q) } -> 0
                    q in titulo -> 1
                    else -> 2
                }
                Triple(h, rango, titulo)
            } else {
                null
            }
        }.sortedWith(compareBy({ it.second }, { it.first.tipo.ordinal }, { it.third.length }, { it.third }))
        val (visibles, superiores) = encontrados.map { it.first }.partition { todosLosNiveles || it.nivel <= nivel }
        return Busqueda(visibles, if (todosLosNiveles) 0 else superiores.size)
    }
}
