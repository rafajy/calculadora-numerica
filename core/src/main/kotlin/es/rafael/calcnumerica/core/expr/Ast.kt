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

/**
 * [implicita] indica un producto escrito sin operador (`2x`, `(a)(b)`); se evalúa igual que `*`. [elemento] (fase 25A): `.*`, `./` o `.^`, elemento
 * a elemento entre vectores o matrices del mismo tamaño (con un escalar, igual que sin punto).
 */
class Binario(override val pos: Int, val op: OpBinario, val izq: Nodo, val der: Nodo, val implicita: Boolean = false, val elemento: Boolean = false) : Nodo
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

/**
 * `x{unidad}` (fase 17H): [operando] con la unidad escrita entre llaves ([unidad], el texto de dentro); sin operando (`{m}` suelto) es 1 de esa
 * unidad. [pos] es la de «{».
 */
class ConUnidad(override val pos: Int, val operando: Nodo?, val unidad: String) : Nodo

/** `x → {unidad}`, `x -> {unidad}` o `x en {unidad}`: la magnitud [operando] expresada en [unidad]. [pos] es la de la flecha. */
class Conversion(override val pos: Int, val operando: Nodo, val unidad: String, internal val flecha: String = "→") : Nodo {
    /** Cuántos caracteres hay de la flecha a la llave (para señalar un error dentro de la unidad). */
    internal fun longitudFlecha(): Int = flecha.length + 1
}

/** `izq op der` con op una comparación (fase 21A): vale 1 (verdadero) o 0 (falso). [pos] es la del operador. */
class Comparacion(override val pos: Int, val op: OpComparacion, val izq: Nodo, val der: Nodo) : Nodo

/** `izq and der`, `izq or der` (fase 21A): con cortocircuito; vale 1 o 0. [pos] es la de la palabra. */
class Logico(override val pos: Int, val op: OpLogico, val izq: Nodo, val der: Nodo) : Nodo

/** `not operando` (fase 21A). */
class Negacion(override val pos: Int, val operando: Nodo) : Nodo

/** `valor ± incertidumbre` (fase 19G): un valor con incertidumbre típica; cada uno escrito es una entrada independiente. [pos] es la del «±». */
class ConIncertidumbre(override val pos: Int, val valor: Nodo, val incertidumbre: Nodo) : Nodo

enum class OpUnario(val simbolo: String) { NEG("neg"), POS("pos") }
enum class OpBinario(val simbolo: String) { SUMA("+"), RESTA("-"), MULT("*"), DIV("/"), POT("^") }
enum class OpPostfijo(val simbolo: String) { FACTORIAL("!"), PORCENTAJE("%") }
enum class OpComparacion(val simbolo: String) { MENOR("<"), MENOR_IGUAL("<="), MAYOR(">"), MAYOR_IGUAL(">="), IGUAL("=="), DISTINTO("!=") }
enum class OpLogico(val simbolo: String) { Y("and"), O("or") }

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
    is ConUnidad -> listOfNotNull(operando)
    is Conversion -> listOf(operando)
    is ConIncertidumbre -> listOf(valor, incertidumbre)
    is Comparacion -> listOf(izq, der)
    is Logico -> listOf(izq, der)
    is Negacion -> listOf(operando)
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
 * En `sum(cuerpo, k, desde, hasta)` y `prod(…)` (fase 17D), y en `solve(expr, x, …)`, `integral(expr, x, a, b)` y `deriv(expr, x, x0[, n])`
 * (fase 19A), el nombre de la variable ligada (el 2.º argumento), que solo vale dentro del 1.º; `null` en cualquier otra llamada.
 */
internal fun Llamada.indiceLigado(): String? {
    val admite = when (nombre) {
        "sum", "prod" -> args.size == 4
        "map", "filter" -> args.size == 3 // fase 25A
        else -> FuncionesMetodos.admite(nombre, args.size)
    }
    return if (admite) (args[1] as? Identificador)?.nombre else null
}

/**
 * Como [recorrer], pero dice a [accion] qué índices ligados (de los `sum`/`prod`/`solve`/`integral`/`deriv` que rodean al nodo) están en vigor: dentro del cuerpo de un sumatorio
 * su índice NO es una referencia a una variable. El propio índice (el 2.º argumento) no se visita.
 */
internal fun Nodo.recorrerConLigadas(accion: (Nodo, Set<String>) -> Unit) {
    val pila = ArrayList<Pair<Nodo, Set<String>>>()
    pila.add(this to emptySet())
    while (pila.isNotEmpty()) {
        val (n, ligadas) = pila.removeAt(pila.size - 1)
        accion(n, ligadas)
        val k = (n as? Llamada)?.indiceLigado()
        val hijos = if (k != null) listOf(n.args[0] to ligadas + k) + n.args.drop(2).map { it to ligadas } else n.hijos().map { it to ligadas }
        for (i in hijos.indices.reversed()) pila.add(hijos[i])
    }
}

/**
 * Nombres que usa una expresión: identificadores y nombres de llamada que no son parámetros locales
 * ([locales]) ni índices de un sumatorio. Sirve para detectar dependencias circulares.
 */
internal fun Nodo.referencias(locales: Set<String> = emptySet()): LinkedHashSet<String> {
    val res = LinkedHashSet<String>()
    recorrerConLigadas { n, ligadas ->
        when (n) {
            is Identificador -> if (n.nombre !in locales && n.nombre !in ligadas) res.add(n.nombre)
            is Llamada -> if (n.nombre !in locales && n.nombre !in ligadas) res.add(n.nombre)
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
    is ConUnidad -> "(unidad ${operando?.sexpr() ?: "1"} {$unidad})"
    is Conversion -> "(→ ${operando.sexpr()} {$unidad})"
    is ConIncertidumbre -> "(± ${valor.sexpr()} ${incertidumbre.sexpr()})"
    is Comparacion -> "(${op.simbolo} ${izq.sexpr()} ${der.sexpr()})"
    is Logico -> "(${op.simbolo} ${izq.sexpr()} ${der.sexpr()})"
    is Negacion -> "(not ${operando.sexpr()})"
}

fun Sentencia.sexpr(): String = when (this) {
    is SentenciaExpresion -> nodo.sexpr()
    is SentenciaAsignacion -> "$nombre = ${nodo.sexpr()}"
    is SentenciaFuncion -> "$nombre(${parametros.joinToString(", ")}) = ${cuerpo.sexpr()}"
}
