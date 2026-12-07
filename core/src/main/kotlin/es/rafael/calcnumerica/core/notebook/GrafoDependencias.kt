package es.rafael.calcnumerica.core.notebook

import java.util.PriorityQueue

/**
 * El grafo de dependencias de un cuaderno: el nodo i DEFINE como mucho un nombre ([define]) y USA unos nombres
 * ([referencias]). Hay una arista i → j si i usa el nombre que define j (y solo j: un nombre definido en varios nodos
 * está en [duplicados] y no da aristas). Todo es lineal en nodos + referencias salvo lo indicado.
 *
 * - [enCiclo]: los nodos de cada componente fuertemente conexa con más de un nodo, o con un lazo, junto con un ciclo
 *   que la recorre (Tarjan, 1972, en versión iterativa: no consume pila con cadenas largas).
 * - [ordenTopologico]: Kahn (1962), con desempate por posición para que el orden sea estable.
 * - [afectados]: los nodos que hay que recalcular si cambian unos nombres (cierre transitivo hacia los que los usan).
 */
class GrafoDependencias(private val n: Int, private val define: (Int) -> String?, private val referencias: (Int) -> Set<String>) {

    /** El único nodo que define cada nombre (los repetidos no están). */
    val definidor: Map<String, Int>

    /** Nombres definidos en más de un nodo. */
    val duplicados: Set<String>

    /** Para cada nodo, de qué nodos depende (sin repetir). */
    private val dependeDe: Array<IntArray>

    init {
        val cuantos = HashMap<String, Int>()
        val donde = HashMap<String, Int>()
        for (i in 0 until n) define(i)?.let { cuantos[it] = (cuantos[it] ?: 0) + 1; donde[it] = i }
        duplicados = cuantos.filterValues { it > 1 }.keys
        definidor = donde.filterKeys { it !in duplicados }
        dependeDe = Array(n) { i -> referencias(i).mapNotNull { definidor[it] }.distinct().toIntArray() }
    }

    /** Los nodos de algún ciclo, cada uno con un ciclo (lista de nombres que empieza y acaba en el mismo). */
    fun enCiclo(): Map<Int, List<String>> {
        val indice = IntArray(n) { -1 }
        val bajo = IntArray(n)
        val enPila = BooleanArray(n)
        val pila = ArrayList<Int>()
        var contador = 0
        val resultado = HashMap<Int, List<String>>()
        for (raiz in 0 until n) {
            if (indice[raiz] >= 0) continue
            // recorrido en profundidad iterativo: (nodo, siguiente arista por mirar)
            val llamadas = ArrayList<IntArray>()
            fun visitar(v: Int) {
                indice[v] = contador; bajo[v] = contador; contador++
                pila.add(v); enPila[v] = true
                llamadas.add(intArrayOf(v, 0))
            }
            visitar(raiz)
            while (llamadas.isNotEmpty()) {
                val marco = llamadas[llamadas.size - 1]
                val v = marco[0]
                val aristas = dependeDe[v]
                if (marco[1] < aristas.size) {
                    val w = aristas[marco[1]++]
                    if (indice[w] < 0) visitar(w)
                    else if (enPila[w]) bajo[v] = minOf(bajo[v], indice[w])
                    continue
                }
                llamadas.removeAt(llamadas.size - 1)
                if (llamadas.isNotEmpty()) {
                    val padre = llamadas[llamadas.size - 1][0]
                    bajo[padre] = minOf(bajo[padre], bajo[v])
                }
                if (bajo[v] == indice[v]) {
                    val componente = ArrayList<Int>()
                    do {
                        val w = pila.removeAt(pila.size - 1)
                        enPila[w] = false
                        componente.add(w)
                    } while (w != v)
                    val lazo = componente.size == 1 && v in dependeDe[v]
                    if (componente.size > 1 || lazo) {
                        val miembros = componente.toHashSet()
                        for (w in componente) resultado[w] = cicloDesde(w, miembros)
                    }
                }
            }
        }
        return resultado
    }

    /** Un ciclo que pasa por [inicio] dentro de su componente [miembros] (búsqueda en anchura de vuelta a él). */
    private fun cicloDesde(inicio: Int, miembros: Set<Int>): List<String> {
        val previo = HashMap<Int, Int>()
        val cola = ArrayDeque<Int>()
        cola.add(inicio)
        var fin = -1
        busqueda@ while (cola.isNotEmpty()) {
            val v = cola.removeFirst()
            for (w in dependeDe[v]) {
                if (w !in miembros) continue
                if (w == inicio) { fin = v; break@busqueda }
                if (w !in previo) { previo[w] = v; cola.add(w) }
            }
        }
        val camino = ArrayList<Int>()
        var v = fin
        while (v != inicio) { camino.add(v); v = previo.getValue(v) }
        camino.add(inicio)
        camino.reverse()
        camino.add(inicio)
        return camino.map { define(it) ?: "?" }
    }

    /** Orden en que se puede evaluar: cada nodo después de aquellos de los que depende. Los [excluidos] (y lo que dependa de ellos) van sin orden propio: sus aristas hacia ellos se ignoran. */
    fun ordenTopologico(excluidos: Set<Int> = enCiclo().keys): List<Int> {
        val pendientesDe = IntArray(n)
        val usuarios = Array(n) { ArrayList<Int>() }
        for (i in 0 until n) {
            if (i in excluidos) continue
            for (j in dependeDe[i]) if (j !in excluidos) { pendientesDe[i]++; usuarios[j].add(i) }
        }
        val listos = PriorityQueue<Int>()
        for (i in 0 until n) if (i !in excluidos && pendientesDe[i] == 0) listos.add(i)
        val orden = ArrayList<Int>(n)
        while (listos.isNotEmpty()) {
            val v = listos.poll()!!
            orden.add(v)
            for (u in usuarios[v]) if (--pendientesDe[u] == 0) listos.add(u)
        }
        return orden
    }

    /** Los nodos que definen o usan (directa o indirectamente) alguno de [nombres]. */
    fun afectados(nombres: Set<String>): Set<Int> {
        val usan = HashMap<String, MutableList<Int>>()
        val definen = HashMap<String, MutableList<Int>>()
        for (i in 0 until n) {
            for (r in referencias(i)) usan.getOrPut(r) { ArrayList() }.add(i)
            define(i)?.let { definen.getOrPut(it) { ArrayList() }.add(i) }
        }
        val resultado = HashSet<Int>()
        val vistos = HashSet<String>()
        val cola = ArrayDeque<String>()
        for (x in nombres) if (vistos.add(x)) cola.add(x)
        while (cola.isNotEmpty()) {
            val nombre = cola.removeFirst()
            for (i in usan[nombre].orEmpty() + definen[nombre].orEmpty()) {
                if (resultado.add(i)) define(i)?.let { if (vistos.add(it)) cola.add(it) }
            }
        }
        return resultado
    }
}
