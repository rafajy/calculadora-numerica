package es.rafael.calcnumerica.core.graph

import es.rafael.calcnumerica.core.plataforma.toDouble
import java.lang.Math
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.testutil.CasosDeEscala
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * Fase 25E (PM12): grafos y cadenas de Markov. Validación del fichero: flujo máximo = corte mínimo; cadena de dos estados (q/(p + q), p/(p + q));
 * ruina del jugador justa i/N; PageRank suma 1; ciclo negativo detectado; distancias de un grafo conocido. Más: el árbol mínimo por Kruskal y
 * Prim, componentes fuertes y orden topológico, el laplaciano, Markov a n pasos y la clasificación de estados.
 */
class GrafosTest {
    private fun <V : ConSalidas> exito(r: Resultado<V>) = assertIs<Resultado.Exito<V>>(r, r.toString())

    /** El grafo de Dijkstra de Cormen et al. (fig. 24.6): s, t, x, y, z = 0…4. */
    private val clrs = Grafo(5, listOf(
        Arista(0, 1, 10.0), Arista(0, 3, 5.0), Arista(1, 2, 1.0), Arista(1, 3, 2.0), Arista(2, 4, 4.0),
        Arista(3, 1, 3.0), Arista(3, 2, 9.0), Arista(3, 4, 2.0), Arista(4, 0, 7.0), Arista(4, 2, 6.0),
    ), dirigido = true)

    @Test
    fun `distancias de un grafo conocido por Dijkstra y Bellman-Ford`() {
        val d = exito(Grafos.dijkstra(clrs, 0))
        assertEquals(MetodoId.GRAFO_DIJKSTRA, d.metodo)
        assertContentEquals(doubleArrayOf(0.0, 8.0, 9.0, 5.0, 7.0), d.valor.distancias)
        assertEquals(listOf(0, 3, 1, 2), d.valor.camino(2))
        val b = exito(Grafos.bellmanFord(clrs, 0))
        assertContentEquals(d.valor.distancias, b.valor.distancias)
        // inalcanzable: distancia infinita no es un NaN sino «sin camino»
        val g = Grafo(3, listOf(Arista(0, 1, 1.0)), dirigido = true)
        val r = exito(Grafos.dijkstra(g, 0)).valor
        assertEquals(Double.POSITIVE_INFINITY, r.distancias[2])
        assertEquals(null, r.camino(2))
        // un peso negativo no vale para Dijkstra
        assertIs<ErrorNumerico.ParametroInvalido>(assertIs<Resultado.Fallo>(Grafos.dijkstra(Grafo(2, listOf(Arista(0, 1, -1.0)), true), 0)).error)
    }

    @Test
    fun `ciclo negativo detectado`() {
        val g = Grafo(4, listOf(Arista(0, 1, 1.0), Arista(1, 2, -1.0), Arista(2, 3, -1.0), Arista(3, 1, 1.0)), dirigido = true)
        val f = assertIs<Resultado.Fallo>(Grafos.bellmanFord(g, 0))
        val e = assertIs<ErrorNumerico.ProblemaIncompatible>(f.error)
        assertTrue("ciclo negativo" in e.mensaje, e.mensaje)
        // con un peso negativo pero sin ciclo negativo, Bellman-Ford sí da distancias
        val h = Grafo(3, listOf(Arista(0, 1, 4.0), Arista(0, 2, 5.0), Arista(2, 1, -3.0)), dirigido = true)
        assertContentEquals(doubleArrayOf(0.0, 2.0, 5.0), exito(Grafos.bellmanFord(h, 0)).valor.distancias)
    }

    @Test
    fun `arbol minimo por Kruskal y Prim`() {
        // el ejemplo de Cormen et al. (fig. 23.1): peso total 37
        val a = listOf(
            Arista(0, 1, 4.0), Arista(0, 7, 8.0), Arista(1, 2, 8.0), Arista(1, 7, 11.0), Arista(2, 3, 7.0), Arista(2, 8, 2.0), Arista(2, 5, 4.0),
            Arista(3, 4, 9.0), Arista(3, 5, 14.0), Arista(4, 5, 10.0), Arista(5, 6, 2.0), Arista(6, 7, 1.0), Arista(6, 8, 6.0), Arista(7, 8, 7.0),
        )
        val r = exito(Grafos.arbolMinimo(Grafo(9, a, dirigido = false)))
        assertEquals(MetodoId.GRAFO_ARBOL_MINIMO, r.metodo)
        assertEquals(37.0, r.valor.peso, 0.0)
        assertEquals(8, r.valor.aristas.size)
        assertTrue(r.comprobacion!!.superada) // Prim da el mismo peso
        // un grafo no conexo: bosque, con aviso
        val b = exito(Grafos.arbolMinimo(Grafo(4, listOf(Arista(0, 1, 1.0), Arista(2, 3, 2.0)), dirigido = false)))
        assertEquals(2, b.valor.aristas.size)
        assertTrue(b.avisos.any { "bosque" in it.mensaje })
    }

    @Test
    fun `flujo maximo igual a corte minimo`() {
        // Cormen et al. (fig. 26.6): flujo máximo 23 de s = 0 a t = 5
        val g = Grafo(6, listOf(
            Arista(0, 1, 16.0), Arista(0, 2, 13.0), Arista(1, 3, 12.0), Arista(2, 1, 4.0), Arista(2, 4, 14.0),
            Arista(3, 2, 9.0), Arista(3, 5, 20.0), Arista(4, 3, 7.0), Arista(4, 5, 4.0),
        ), dirigido = true)
        val r = exito(Grafos.flujoMaximo(g, 0, 5))
        assertEquals(MetodoId.GRAFO_FLUJO_MAXIMO, r.metodo)
        assertEquals(23.0, r.valor.valor, 1e-12)
        val corte = r.valor.corte.sumOf { g.aristas[it].peso }
        assertEquals(23.0, corte, 1e-12)
        assertTrue(0 in r.valor.ladoFuente && 5 !in r.valor.ladoFuente)
        // conservación en cada nodo interior
        for (v in 1..4) {
            val entra = g.aristas.indices.filter { g.aristas[it].hasta == v }.sumOf { r.valor.flujo[it] }
            val sale = g.aristas.indices.filter { g.aristas[it].desde == v }.sumOf { r.valor.flujo[it] }
            assertEquals(entra, sale, 1e-12)
        }
        // escala de las capacidades
        CasosDeEscala.paraCadaEscala { s ->
            val gs = Grafo(6, g.aristas.map { it.copy(peso = it.peso * s) }, true)
            assertEquals(23.0 * s, exito(Grafos.flujoMaximo(gs, 0, 5)).valor.valor, 1e-12 * s)
        }
    }

    @Test
    fun `componentes fuertes y orden topologico`() {
        val g = Grafo(6, listOf(Arista(0, 1), Arista(1, 2), Arista(2, 0), Arista(2, 3), Arista(3, 4), Arista(4, 3), Arista(4, 5)), dirigido = true)
        val c = exito(Grafos.componentes(g)).valor
        assertEquals(setOf(setOf(0, 1, 2), setOf(3, 4), setOf(5)), c.fuertes.map { it.toSet() }.toSet())
        assertEquals(null, c.ordenTopologico) // hay ciclos
        val dag = Grafo(5, listOf(Arista(0, 2), Arista(1, 2), Arista(2, 3), Arista(3, 4), Arista(1, 4)), dirigido = true)
        val o = exito(Grafos.componentes(dag)).valor.ordenTopologico!!
        for (a in dag.aristas) assertTrue(o.indexOf(a.desde) < o.indexOf(a.hasta))
    }

    @Test
    fun `PageRank suma 1 y el laplaciano cuenta las componentes`() {
        val g = Grafo(4, listOf(Arista(0, 1), Arista(1, 2), Arista(2, 0), Arista(3, 2)), dirigido = true)
        val p = exito(Grafos.pageRank(g))
        assertEquals(MetodoId.GRAFO_PAGERANK, p.metodo)
        assertEquals(1.0, p.valor.rangos.sum(), 1e-12)
        assertTrue(p.valor.rangos[2] > p.valor.rangos[3]) // al 2 apuntan dos, al 3 nadie
        // un nodo sin salidas (colgante) reparte su rango por igual
        val d = exito(Grafos.pageRank(Grafo(3, listOf(Arista(0, 1), Arista(1, 2)), dirigido = true))).valor
        assertEquals(1.0, d.rangos.sum(), 1e-12)
        // laplaciano de dos triángulos separados: el 0 doble y λ = 3 cuatro veces
        val t = Grafo(6, listOf(Arista(0, 1), Arista(1, 2), Arista(2, 0), Arista(3, 4), Arista(4, 5), Arista(5, 3)), dirigido = false)
        val l = exito(Grafos.laplaciano(t)).valor
        assertEquals(2, l.componentes)
        val v = l.valores.sorted()
        assertEquals(0.0, v[0], 1e-12); assertEquals(0.0, v[1], 1e-12)
        for (k in 2..5) assertEquals(3.0, v[k], 1e-12)
        assertEquals(0.0, l.conectividad, 1e-12)
    }

    @Test
    fun `cadena de dos estados y Markov a n pasos`() {
        val p = 0.3; val q = 0.1
        val P = arrayOf(doubleArrayOf(1 - p, p), doubleArrayOf(q, 1 - q))
        val e = exito(Markov.estacionaria(P))
        assertEquals(MetodoId.MARKOV_ESTACIONARIA, e.metodo)
        assertEquals(q / (p + q), e.valor.pi[0], 1e-14)
        assertEquals(p / (p + q), e.valor.pi[1], 1e-14)
        // a n pasos desde el estado 0: π₀(n) = q/(p+q) + p/(p+q)·(1 − p − q)ⁿ
        val n = 7
        val r = exito(Markov.pasos(P, doubleArrayOf(1.0, 0.0), n)).valor
        assertEquals(q / (p + q) + p / (p + q) * Math.pow(1 - p - q, n.toDouble()), r.distribucion[0], 1e-14)
        assertEquals(n + 1, r.trayectoria.size)
        // una matriz que no es estocástica
        assertIs<ErrorNumerico.ParametroInvalido>(assertIs<Resultado.Fallo>(Markov.estacionaria(arrayOf(doubleArrayOf(0.5, 0.6), doubleArrayOf(0.5, 0.5)))).error)
    }

    @Test
    fun `ruina del jugador justa y clasificacion`() {
        val N = 5
        val P = Array(N + 1) { i -> DoubleArray(N + 1) { j -> if (i == 0 || i == N) (if (j == i) 1.0 else 0.0) else if (j == i - 1 || j == i + 1) 0.5 else 0.0 } }
        val a = exito(Markov.absorcion(P))
        assertEquals(MetodoId.MARKOV_ABSORCION, a.metodo)
        assertEquals(listOf(0, N), a.valor.absorbentes)
        assertEquals(listOf(1, 2, 3, 4), a.valor.transitorios)
        for ((k, i) in a.valor.transitorios.withIndex()) {
            assertEquals(i.toDouble() / N, a.valor.probabilidades[k][1], 1e-14) // llegar a N
            assertEquals(i.toDouble() * (N - i), a.valor.pasosEsperados[k], 1e-12) // E[T] = i(N − i)
        }
        val c = exito(Markov.clasificar(P)).valor
        assertEquals(3, c.clases.size)
        assertTrue(c.clases.single { 0 in it.estados }.recurrente)
        assertFalse(c.clases.single { 2 in it.estados }.recurrente)
        // periodo 2 de una cadena cíclica de dos estados
        val ciclo = exito(Markov.clasificar(arrayOf(doubleArrayOf(0.0, 1.0), doubleArrayOf(1.0, 0.0)))).valor
        assertEquals(2, ciclo.clases.single().periodo)
        // sin estados absorbentes no hay absorción
        assertIs<Resultado.Fallo>(Markov.absorcion(arrayOf(doubleArrayOf(0.5, 0.5), doubleArrayOf(0.5, 0.5))))
    }
}
