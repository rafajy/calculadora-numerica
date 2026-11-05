package es.rafael.calcnumerica.core.expr

import es.rafael.calcnumerica.core.common.Exacto

/**
 * Árbol sintáctico de una expresión (SPEC §3: "analizador por AST propio, prohibido eval").
 * Cada nodo guarda la posición (desde 0) del carácter que lo identifica, para los mensajes de error:
 * el operador en los binarios, postfijos y unarios; el principio en el resto.
 */
sealed interface Nodo {
    val pos: Int
}

class Numero(override val pos: Int, val valor: Double, val texto: String) : Nodo {
    /** El literal como racional exacto (`0.1` es 1/10), o `null` si no cabe en `Long`. */
    internal val exacto: Exacto? by lazy(LazyThreadSafetyMode.PUBLICATION) { ExactoOps.deTexto(texto) }
}
class Identificador(override val pos: Int, val nombre: String) : Nodo
class Unario(override val pos: Int, val op: OpUnario, val operando: Nodo) : Nodo

/** [implicita] indica un producto escrito sin operador (`2x`, `(a)(b)`); se evalúa igual que `*`. */
class Binario(override val pos: Int, val op: OpBinario, val izq: Nodo, val der: Nodo, val implicita: Boolean = false) : Nodo
class Postfijo(override val pos: Int, val op: OpPostfijo, val operando: Nodo) : Nodo

/** `nombre(args)`. Si `nombre` resulta ser una variable, la evaluación lo trata como un producto (`x(2)`). */
class Llamada(override val pos: Int, val nombre: String, val args: List<Nodo>) : Nodo

/**
 * Literal `[…]`. Sin `;` es una lista (`filas` tiene una sola fila): vector de números o matriz de vectores.
 * Con `;` ([conFilas]) cada fila separada por `;` es una fila de la matriz.
 */
class LiteralLista(override val pos: Int, val filas: List<List<Nodo>>, val conFilas: Boolean) : Nodo

/** `base[i]` o `base[i, j]`; los índices empiezan en 1. [pos] es la del corchete. */
class Indexado(override val pos: Int, val base: Nodo, val indices: List<Nodo>) : Nodo

enum class OpUnario(val simbolo: String) { NEG("neg"), POS("pos") }
enum class OpBinario(val simbolo: String) { SUMA("+"), RESTA("-"), MULT("*"), DIV("/"), POT("^") }
enum class OpPostfijo(val simbolo: String) { FACTORIAL("!"), PORCENTAJE("%") }

/** Una orden completa de la calculadora. */
sealed interface Sentencia {
    val pos: Int
}

class SentenciaExpresion(override val pos: Int, val nodo: Nodo) : Sentencia

/** `nombre = expresión`. [fuente] es el texto de la expresión tal como se escribió. */
class SentenciaAsignacion(
    override val pos: Int,
    val nombre: String,
    val posNombre: Int,
    val nodo: Nodo,
    val fuente: String,
) : Sentencia

/** `f(x, y) = expresión`. */
class SentenciaFuncion(
    override val pos: Int,
    val nombre: String,
    val posNombre: Int,
    val parametros: List<String>,
    val posParametros: List<Int>,
    val cuerpo: Nodo,
    val fuente: String,
) : Sentencia

/** Hijos directos de un nodo, en el orden en que se escriben. */
internal fun Nodo.hijos(): List<Nodo> = when (this) {
    is Numero, is Identificador -> emptyList()
    is Unario -> listOf(operando)
    is Binario -> listOf(izq, der)
    is Postfijo -> listOf(operando)
    is Llamada -> args
    is LiteralLista -> filas.flatten()
    is Indexado -> listOf(base) + indices
}

/**
 * Recorre el árbol sin recursión (una suma de miles de términos tiene un árbol muy profundo por la
 * izquierda) y en orden de escritura. [accion] recibe cada nodo.
 */
internal fun Nodo.recorrer(accion: (Nodo) -> Unit) {
    val pila = ArrayList<Nodo>()
    pila.add(this)
    while (pila.isNotEmpty()) {
        val n = pila.removeAt(pila.size - 1)
        accion(n)
        val h = n.hijos()
        for (k in h.indices.reversed()) pila.add(h[k])
    }
}

/**
 * Nombres que usa una expresión: identificadores y nombres de llamada que no son parámetros locales
 * ([locales]). Sirve para detectar dependencias circulares.
 */
internal fun Nodo.referencias(locales: Set<String> = emptySet()): LinkedHashSet<String> {
    val res = LinkedHashSet<String>()
    recorrer { n ->
        when (n) {
            is Identificador -> if (n.nombre !in locales) res.add(n.nombre)
            is Llamada -> if (n.nombre !in locales) res.add(n.nombre)
            else -> Unit
        }
    }
    return res
}

// ---------- representación como texto (para pruebas y depuración) ----------

fun Nodo.sexpr(): String = when (this) {
    is Numero -> texto
    is Identificador -> nombre
    is Unario -> "(${op.simbolo} ${operando.sexpr()})"
    is Binario -> "(${op.simbolo} ${izq.sexpr()} ${der.sexpr()})"
    is Postfijo -> "(${op.simbolo} ${operando.sexpr()})"
    is Llamada -> "$nombre(${args.joinToString(", ") { it.sexpr() }})"
    is LiteralLista -> filas.joinToString("; ", "[", "]") { fila -> fila.joinToString(", ") { it.sexpr() } }
    is Indexado -> "${base.sexpr()}[${indices.joinToString(", ") { it.sexpr() }}]"
}

fun Sentencia.sexpr(): String = when (this) {
    is SentenciaExpresion -> nodo.sexpr()
    is SentenciaAsignacion -> "$nombre = ${nodo.sexpr()}"
    is SentenciaFuncion -> "$nombre(${parametros.joinToString(", ")}) = ${cuerpo.sexpr()}"
}
