package es.rafael.calcnumerica.core.graph

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.common.Aviso
import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.Comprobacion
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Salida
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.linalg.JacobiSimetrica
import java.util.ArrayDeque
import java.util.PriorityQueue
import kotlin.math.abs
import kotlin.math.max

/** Fase 25E: una arista de [desde] a [hasta] (nodos desde 0) con su [peso] (longitud, coste o capacidad). */
data class Arista(val desde: Int, val hasta: Int, val peso: Double = 1.0)

/** Fase 25E: un grafo de [n] nodos; si no es [dirigido], cada arista vale en los dos sentidos. */
class Grafo(val n: Int, val aristas: List<Arista>, val dirigido: Boolean) {
    /** Para cada nodo, los índices de las aristas que salen de él (en un grafo no dirigido, las que lo tocan). */
    val salientes: List<List<Int>> by lazy {
        val l = List(n) { ArrayList<Int>() }
        for ((k, a) in aristas.withIndex()) {
            l[a.desde].add(k)
            if (!dirigido && a.hasta != a.desde) l[a.hasta].add(k)
        }
        l
    }

    /** El otro extremo de la arista [k] vista desde [v]. */
    fun otro(k: Int, v: Int): Int = aristas[k].let { if (it.desde == v) it.hasta else it.desde }

    /** Un problema con los datos (nodos fuera de rango, pesos no finitos) o null. */
    internal fun problema(): ErrorNumerico.ParametroInvalido? {
        if (n < 1) return ErrorNumerico.ParametroInvalido("grafo", "hace falta al menos un nodo")
        for (a in aristas) {
            if (a.desde !in 0 until n || a.hasta !in 0 until n) return ErrorNumerico.ParametroInvalido("aristas", "la arista ${a.desde + 1} → ${a.hasta + 1} usa un nodo que no existe (hay $n)")
            if (!a.peso.isFinite()) return ErrorNumerico.ParametroInvalido("aristas", "el peso de ${a.desde + 1} → ${a.hasta + 1} no es finito")
        }
        return null
    }
}

/** Caminos mínimos desde [origen]: [distancias] (∞ si no hay camino) y el nodo [previos] de cada uno en su camino (−1: ninguno). */
class CaminosMinimos internal constructor(val origen: Int, val distancias: DoubleArray, val previos: IntArray, val aristaPrevia: IntArray) : ConSalidas {
    /** El camino de [origen] a [destino] (lista de nodos), o null si no hay. */
    fun camino(destino: Int): List<Int>? {
        if (!distancias[destino].isFinite()) return null
        val c = ArrayList<Int>()
        var v = destino
        while (v != -1) { c.add(v); if (v == origen) break; v = previos[v] }
        return c.reversed()
    }

    override fun salidas(): List<Salida> = listOf(
        Salida("distancias", Valor.Tabla(listOf("nodo", "distancia"), distancias.indices.filter { distancias[it].isFinite() }.map { doubleArrayOf(it + 1.0, distancias[it]) })),
    )
}

/** Un árbol (o bosque) generador mínimo: sus [aristas] (índices) y su [peso] total. */
class ArbolMinimo internal constructor(val aristas: List<Int>, val peso: Double) : ConSalidas {
    override fun salidas(): List<Salida> = listOf(Salida("peso", Valor.Escalar(peso)))
}

/** El flujo máximo: su [valor], el [flujo] por cada arista, el [ladoFuente] del corte mínimo y las aristas del [corte]. */
class FlujoMaximo internal constructor(val valor: Double, val flujo: DoubleArray, val ladoFuente: Set<Int>, val corte: List<Int>) : ConSalidas {
    override fun salidas(): List<Salida> = listOf(Salida("flujo máximo", Valor.Escalar(valor)), Salida("flujo por arista", Valor.Vector(flujo)))
}

/** Las componentes fuertes (conexas, si no es dirigido) y un orden topológico si el grafo dirigido no tiene ciclos. */
class Componentes internal constructor(val fuertes: List<List<Int>>, val ordenTopologico: List<Int>?) : ConSalidas {
    override fun salidas(): List<Salida> = listOfNotNull(
        Salida("número de componentes", Valor.Escalar(fuertes.size.toDouble())),
        ordenTopologico?.let { o -> Salida("orden topológico", Valor.Vector(DoubleArray(o.size) { o[it] + 1.0 })) },
    )
}

/** Los [rangos] de PageRank (suman 1). */
class PageRank internal constructor(val rangos: DoubleArray, val iteraciones: Int) : ConSalidas {
    override fun salidas(): List<Salida> = listOf(Salida("PageRank", Valor.Vector(rangos)))
}

/** El espectro del laplaciano: [valores] de menor a mayor, cuántas [componentes] (valores nulos) y la [conectividad] algebraica λ₂. */
class EspectroLaplaciano internal constructor(val valores: DoubleArray, val componentes: Int, val conectividad: Double) : ConSalidas {
    override fun salidas(): List<Salida> = listOf(Salida("valores propios", Valor.Vector(valores)), Salida("conectividad algebraica", Valor.Escalar(conectividad)))
}

/**
 * **Algoritmos de grafos** (fase 25E, PM12; Cormen, Leiserson, Rivest y Stein, *Introduction to Algorithms*, 3.ª ed., caps. 22–26): Dijkstra con
 * montículo, Bellman–Ford (un ciclo negativo alcanzable es un error tipado), árbol mínimo por Kruskal (comprobado con Prim), flujo máximo de
 * Edmonds–Karp con el corte mínimo, componentes fuertes de Tarjan y orden topológico de Kahn, PageRank por iteración de potencias (Brin y Page,
 * 1998) y el espectro del laplaciano (Fiedler, 1973) por Jacobi.
 */
object Grafos {
    const val MAX_NODOS = 2000

    private fun validar(g: Grafo, vararg nodos: Int): ErrorNumerico.ParametroInvalido? {
        g.problema()?.let { return it }
        if (g.n > MAX_NODOS) return ErrorNumerico.ParametroInvalido("grafo", "como mucho $MAX_NODOS nodos")
        for (v in nodos) if (v !in 0 until g.n) return ErrorNumerico.ParametroInvalido("nodo", "el nodo ${v + 1} no existe (hay ${g.n})")
        return null
    }

    /** Caminos mínimos desde [s] con pesos ≥ 0 (Dijkstra, con montículo: O((n + m) log n)). */
    fun dijkstra(g: Grafo, s: Int): Resultado<CaminosMinimos> {
        validar(g, s)?.let { return Resultado.fallo(it) }
        g.aristas.firstOrNull { it.peso < 0 }?.let { return Resultado.fallo(ErrorNumerico.ParametroInvalido("pesos", "Dijkstra necesita pesos ≥ 0 (${it.desde + 1} → ${it.hasta + 1} pesa ${it.peso}): usa Bellman–Ford")) }
        val d = DoubleArray(g.n) { Double.POSITIVE_INFINITY }
        val prev = IntArray(g.n) { -1 }
        val prevA = IntArray(g.n) { -1 }
        d[s] = 0.0
        val cola = PriorityQueue<Pair<Double, Int>>(compareBy { it.first })
        cola.add(0.0 to s)
        val hecho = BooleanArray(g.n)
        var pasos = 0
        while (cola.isNotEmpty()) {
            val (du, u) = cola.poll()!!
            if (hecho[u] || du > d[u]) continue
            hecho[u] = true
            pasos++
            for (k in g.salientes[u]) {
                val v = g.otro(k, u)
                val nd = du + g.aristas[k].peso
                if (nd < d[v]) { d[v] = nd; prev[v] = u; prevA[v] = k; cola.add(nd to v) }
            }
        }
        return Resultado.exito(CaminosMinimos(s, d, prev, prevA), CriterioParada.MetodoDirecto, MetodoId.GRAFO_DIJKSTRA, iteraciones = pasos)
    }

    /** Caminos mínimos desde [s] con pesos cualesquiera (Bellman–Ford, O(n·m)); un ciclo negativo alcanzable es un error tipado. */
    fun bellmanFord(g: Grafo, s: Int): Resultado<CaminosMinimos> {
        validar(g, s)?.let { return Resultado.fallo(it) }
        val d = DoubleArray(g.n) { Double.POSITIVE_INFINITY }
        val prev = IntArray(g.n) { -1 }
        val prevA = IntArray(g.n) { -1 }
        d[s] = 0.0
        fun relajar(): Int {
            var ultimo = -1
            for ((k, a) in g.aristas.withIndex()) {
                val sentidos = if (g.dirigido) listOf(a.desde to a.hasta) else listOf(a.desde to a.hasta, a.hasta to a.desde)
                for ((u, v) in sentidos) if (d[u].isFinite() && d[u] + a.peso < d[v]) { d[v] = d[u] + a.peso; prev[v] = u; prevA[v] = k; ultimo = v }
            }
            return ultimo
        }
        var rondas = 0
        for (i in 1 until g.n) { rondas++; if (relajar() == -1) break }
        val x = relajar()
        if (x != -1) {
            // un nodo del ciclo: retroceder n veces y recorrer el ciclo
            var v = x
            repeat(g.n) { v = prev[v] }
            val ciclo = ArrayList<Int>()
            var w = v
            do { ciclo.add(w); w = prev[w] } while (w != v && ciclo.size <= g.n)
            ciclo.reverse()
            return Resultado.fallo(ErrorNumerico.ProblemaIncompatible("hay un ciclo negativo alcanzable desde el nodo ${s + 1} (${(ciclo + ciclo.first()).joinToString(" → ") { "${it + 1}" }}): los caminos mínimos no existen"))
        }
        return Resultado.exito(CaminosMinimos(s, d, prev, prevA), CriterioParada.MetodoDirecto, MetodoId.GRAFO_BELLMAN_FORD, iteraciones = rondas)
    }

    private class Conjuntos(n: Int) {
        val padre = IntArray(n) { it }
        fun raiz(x: Int): Int { var r = x; while (padre[r] != r) r = padre[r]; var y = x; while (padre[y] != r) { val t = padre[y]; padre[y] = r; y = t }; return r }
        fun unir(a: Int, b: Int): Boolean { val ra = raiz(a); val rb = raiz(b); if (ra == rb) return false; padre[ra] = rb; return true }
    }

    /** Árbol (o bosque) generador mínimo por Kruskal, contrastado con Prim (mismo peso total). */
    fun arbolMinimo(g: Grafo): Resultado<ArbolMinimo> {
        validar(g)?.let { return Resultado.fallo(it) }
        val avisos = ArrayList<Aviso>()
        if (g.dirigido) avisos.add(Aviso(CodigoAviso.GENERAL, "el árbol mínimo es de grafos no dirigidos: se ignora el sentido de las aristas"))
        val orden = g.aristas.indices.sortedBy { g.aristas[it].peso }
        val c = Conjuntos(g.n)
        val elegidas = ArrayList<Int>()
        for (k in orden) if (g.aristas[k].desde != g.aristas[k].hasta && c.unir(g.aristas[k].desde, g.aristas[k].hasta)) elegidas.add(k)
        val peso = elegidas.sumOf { g.aristas[it].peso }
        if (elegidas.size < g.n - 1) avisos.add(Aviso(CodigoAviso.GENERAL, "el grafo no es conexo: es un bosque de ${g.n - elegidas.size} árboles"))
        // Prim, componente a componente
        val noDir = Grafo(g.n, g.aristas, dirigido = false)
        val visto = BooleanArray(g.n)
        var pesoPrim = 0.0
        for (inicio in 0 until g.n) {
            if (visto[inicio]) continue
            val cola = PriorityQueue<Pair<Double, Int>>(compareBy { it.first })
            visto[inicio] = true
            for (k in noDir.salientes[inicio]) cola.add(g.aristas[k].peso to noDir.otro(k, inicio))
            while (cola.isNotEmpty()) {
                val (w, v) = cola.poll()!!
                if (visto[v]) continue
                visto[v] = true
                pesoPrim += w
                for (k in noDir.salientes[v]) if (!visto[noDir.otro(k, v)]) cola.add(g.aristas[k].peso to noDir.otro(k, v))
            }
        }
        val dif = abs(peso - pesoPrim)
        val ok = dif <= 1e-12 * max(1.0, g.aristas.sumOf { abs(it.peso) })
        return Resultado.exito(
            ArbolMinimo(elegidas, peso), CriterioParada.MetodoDirecto, MetodoId.GRAFO_ARBOL_MINIMO, iteraciones = elegidas.size, avisos = avisos,
            comprobacion = Comprobacion("el peso del árbol de Prim", ok, dif),
        )
    }

    /** Flujo máximo de [s] a [t] por Edmonds–Karp (caminos aumentantes más cortos, O(n·m²)) y el corte mínimo. */
    fun flujoMaximo(g: Grafo, s: Int, t: Int): Resultado<FlujoMaximo> {
        validar(g, s, t)?.let { return Resultado.fallo(it) }
        if (s == t) return Resultado.fallo(ErrorNumerico.ParametroInvalido("nodos", "la fuente y el sumidero deben ser distintos"))
        g.aristas.firstOrNull { it.peso < 0 }?.let { return Resultado.fallo(ErrorNumerico.ParametroInvalido("capacidades", "las capacidades deben ser ≥ 0 (${it.desde + 1} → ${it.hasta + 1})")) }
        // red residual: por cada arista k, el arco 2k (sentido de la arista) y 2k+1 (inverso; en uno no dirigido, también con capacidad)
        val m = g.aristas.size
        val de = IntArray(2 * m); val a = IntArray(2 * m); val cap = DoubleArray(2 * m)
        val ady = List(g.n) { ArrayList<Int>() }
        for ((k, e) in g.aristas.withIndex()) {
            de[2 * k] = e.desde; a[2 * k] = e.hasta; cap[2 * k] = e.peso
            de[2 * k + 1] = e.hasta; a[2 * k + 1] = e.desde; cap[2 * k + 1] = if (g.dirigido) 0.0 else e.peso
            ady[e.desde].add(2 * k); ady[e.hasta].add(2 * k + 1)
        }
        val umbral = 1e-14 * max(1e-300, g.aristas.maxOfOrNull { it.peso } ?: 1.0)
        var total = 0.0
        var caminos = 0
        while (true) {
            val previo = IntArray(g.n) { -1 }
            val visto = BooleanArray(g.n)
            visto[s] = true
            val cola = ArrayDeque<Int>().apply { add(s) }
            while (cola.isNotEmpty() && !visto[t]) {
                val u = cola.poll()!!
                for (arco in ady[u]) if (!visto[a[arco]] && cap[arco] > umbral) { visto[a[arco]] = true; previo[a[arco]] = arco; cola.add(a[arco]) }
            }
            if (!visto[t]) break
            var cuello = Double.POSITIVE_INFINITY
            var v = t
            while (v != s) { val arco = previo[v]; cuello = minOf(cuello, cap[arco]); v = de[arco] }
            v = t
            while (v != s) { val arco = previo[v]; cap[arco] -= cuello; cap[arco xor 1] += cuello; v = de[arco] }
            total += cuello
            caminos++
            if (caminos > 10 * g.n * m + 100) return Resultado.fallo(ErrorNumerico.NoConverge(caminos, caminos, "demasiados caminos aumentantes"))
        }
        // el corte: lo alcanzable desde s en la red residual
        val lado = HashSet<Int>()
        val cola = ArrayDeque<Int>().apply { add(s) }
        lado.add(s)
        while (cola.isNotEmpty()) { val u = cola.poll()!!; for (arco in ady[u]) if (cap[arco] > umbral && lado.add(a[arco])) cola.add(a[arco]) }
        val flujo = DoubleArray(m) { k -> val e = g.aristas[k]; if (g.dirigido) e.peso - cap[2 * k] else (e.peso - cap[2 * k]) }
        val corte = g.aristas.indices.filter { k -> val e = g.aristas[k]; (e.desde in lado && e.hasta !in lado) || (!g.dirigido && e.hasta in lado && e.desde !in lado) }
        val capCorte = corte.sumOf { g.aristas[it].peso }
        val dif = abs(capCorte - total)
        return Resultado.exito(
            FlujoMaximo(total, flujo, lado, corte), CriterioParada.MetodoDirecto, MetodoId.GRAFO_FLUJO_MAXIMO, iteraciones = caminos,
            comprobacion = Comprobacion("flujo máximo = capacidad del corte mínimo", dif <= 1e-12 * max(1e-300, capCorte), dif),
        )
    }

    /** Componentes fuertes (Tarjan, iterativo) y orden topológico (Kahn) si el grafo es dirigido y acíclico. */
    fun componentes(g: Grafo): Resultado<Componentes> {
        validar(g)?.let { return Resultado.fallo(it) }
        val comps = tarjan(g)
        var orden: List<Int>? = null
        if (g.dirigido) {
            val grado = IntArray(g.n)
            for (e in g.aristas) grado[e.hasta]++
            val cola = ArrayDeque<Int>()
            for (v in 0 until g.n) if (grado[v] == 0) cola.add(v)
            val o = ArrayList<Int>()
            while (cola.isNotEmpty()) {
                val u = cola.poll()!!; o.add(u)
                for (k in g.salientes[u]) { val v = g.aristas[k].hasta; if (--grado[v] == 0) cola.add(v) }
            }
            if (o.size == g.n) orden = o
        }
        return Resultado.exito(Componentes(comps, orden), CriterioParada.MetodoDirecto, MetodoId.GRAFO_COMPONENTES, iteraciones = g.n)
    }

    /** Tarjan sin recursión: las componentes fuertes (en un grafo no dirigido, las conexas). */
    internal fun tarjan(g: Grafo): List<List<Int>> {
        val indice = IntArray(g.n) { -1 }
        val bajo = IntArray(g.n)
        val enPila = BooleanArray(g.n)
        val pila = ArrayDeque<Int>()
        val comps = ArrayList<List<Int>>()
        var contador = 0
        for (raiz in 0 until g.n) {
            if (indice[raiz] != -1) continue
            val llamadas = ArrayDeque<IntArray>() // (nodo, siguiente arista a mirar)
            llamadas.push(intArrayOf(raiz, 0))
            indice[raiz] = contador; bajo[raiz] = contador; contador++
            pila.push(raiz); enPila[raiz] = true
            while (llamadas.isNotEmpty()) {
                val marco = llamadas.peek()!!
                val u = marco[0]
                val sal = g.salientes[u]
                if (marco[1] < sal.size) {
                    val v = g.otro(sal[marco[1]], u)
                    marco[1]++
                    if (indice[v] == -1) {
                        indice[v] = contador; bajo[v] = contador; contador++
                        pila.push(v); enPila[v] = true
                        llamadas.push(intArrayOf(v, 0))
                    } else if (enPila[v]) bajo[u] = minOf(bajo[u], indice[v])
                } else {
                    llamadas.pop()
                    llamadas.peek()?.let { p -> bajo[p[0]] = minOf(bajo[p[0]], bajo[u]) }
                    if (bajo[u] == indice[u]) {
                        val c = ArrayList<Int>()
                        do { val w = pila.pop(); enPila[w] = false; c.add(w) } while (w != u)
                        comps.add(c.sorted())
                    }
                }
            }
        }
        return comps
    }

    /** PageRank con amortiguación [d]: π = (1 − d)/n + d·(Σ πᵤ wᵤᵥ/Wᵤ + colgantes/n), iterado hasta ‖Δπ‖₁ ≤ [tol]. */
    fun pageRank(g: Grafo, d: Double = 0.85, tol: Double = 1e-13, maxIter: Int = 10_000): Resultado<PageRank> {
        validar(g)?.let { return Resultado.fallo(it) }
        if (d !in 0.0..1.0 || d == 1.0) return Resultado.fallo(ErrorNumerico.ParametroInvalido("amortiguación", "entre 0 y 1 (sin incluir el 1)"))
        g.aristas.firstOrNull { it.peso < 0 }?.let { return Resultado.fallo(ErrorNumerico.ParametroInvalido("pesos", "PageRank necesita pesos ≥ 0")) }
        val n = g.n
        val salida = DoubleArray(n)
        for (e in g.aristas) { salida[e.desde] += e.peso; if (!g.dirigido) salida[e.hasta] += e.peso }
        var pi = DoubleArray(n) { 1.0 / n }
        for (it in 1..maxIter) {
            val nuevo = DoubleArray(n)
            var colgante = 0.0
            for (u in 0 until n) if (salida[u] == 0.0) colgante += pi[u]
            for (e in g.aristas) {
                nuevo[e.hasta] += d * pi[e.desde] * e.peso / salida[e.desde]
                if (!g.dirigido) nuevo[e.desde] += d * pi[e.hasta] * e.peso / salida[e.hasta]
            }
            val base = (1 - d) / n + d * colgante / n
            for (v in 0 until n) nuevo[v] += base
            val s = nuevo.sum()
            for (v in 0 until n) nuevo[v] /= s
            val dif = (0 until n).sumOf { abs(nuevo[it] - pi[it]) }
            pi = nuevo
            if (dif <= tol) return Resultado.exito(PageRank(pi, it), CriterioParada.ToleranciaCombinada(tol, 0.0), MetodoId.GRAFO_PAGERANK, iteraciones = it)
        }
        return Resultado.fallo(ErrorNumerico.NoConverge(maxIter, maxIter), Valor.Vector(pi))
    }

    /** El espectro del laplaciano L = D − A (pesos como conductancias); en un grafo dirigido se toma el no dirigido subyacente. */
    fun laplaciano(g: Grafo): Resultado<EspectroLaplaciano> {
        validar(g)?.let { return Resultado.fallo(it) }
        if (g.n > 400) return Resultado.fallo(ErrorNumerico.ParametroInvalido("grafo", "el espectro se calcula hasta 400 nodos"))
        val n = g.n
        val L = DoubleArray(n * n)
        for (e in g.aristas) {
            if (e.desde == e.hasta) continue
            L[e.desde * n + e.desde] += e.peso; L[e.hasta * n + e.hasta] += e.peso
            L[e.desde * n + e.hasta] -= e.peso; L[e.hasta * n + e.desde] -= e.peso
        }
        val r = JacobiSimetrica.de(Valor.Matriz(n, n, L))
        if (r is Resultado.Fallo) return r
        val v = (r as Resultado.Exito).valor.valores.aArray().sorted().toDoubleArray()
        val escala = max(1.0, v.last())
        val nulos = v.count { abs(it) <= 1e-9 * escala }
        val lambda2 = if (n >= 2) v[1].let { if (abs(it) <= 1e-9 * escala) 0.0 else it } else 0.0
        val limpios = DoubleArray(n) { if (abs(v[it]) <= 1e-12 * escala) 0.0 else v[it] }
        val avisos = if (g.dirigido) listOf(Aviso(CodigoAviso.GENERAL, "el laplaciano es de grafos no dirigidos: se ignora el sentido de las aristas")) else emptyList()
        return Resultado.exito(EspectroLaplaciano(limpios, nulos, lambda2), CriterioParada.MetodoDirecto, MetodoId.GRAFO_LAPLACIANO, avisos = avisos)
    }
}
