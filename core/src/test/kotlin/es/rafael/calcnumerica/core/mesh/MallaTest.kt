package es.rafael.calcnumerica.core.mesh

import es.rafael.calcnumerica.core.plataforma.toDouble
import java.lang.Math
import java.lang.System
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Resultado
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * Fase 23G (T4): mallas no estructuradas a partir de un polígono (Delaunay por Bowyer–Watson, lados recuperados, refinamiento de Ruppert) y
 * cuadratura en triángulos. Validación del fichero: círculo vacío en todos los triángulos, suma de áreas = área del polígono, V − E + F = 2
 * contando la cara exterior, ángulo mínimo ≥ 20° tras refinar y cuadratura exacta hasta su grado.
 */
class MallaTest {
    private fun exito(r: Resultado<Malla>) = assertIs<Resultado.Exito<Malla>>(r, r.toString()).valor
    private fun pol(vararg p: Double) = Poligono(DoubleArray(p.size / 2) { p[2 * it] }, DoubleArray(p.size / 2) { p[2 * it + 1] })
    private val cuadrado = pol(0.0, 0.0, 1.0, 0.0, 1.0, 1.0, 0.0, 1.0)
    private val ele = pol(0.0, 0.0, 2.0, 0.0, 2.0, 1.0, 1.0, 1.0, 1.0, 2.0, 0.0, 2.0)
    private val agujero = pol(0.4, 0.4, 0.4, 0.6, 0.6, 0.6, 0.6, 0.4)

    /** Ningún nodo de la malla está estrictamente dentro del círculo circunscrito de ningún triángulo. */
    private fun circuloVacio(m: Malla) {
        for (t in 0 until m.numTriangulos) {
            val (a, b, c) = m.vertices(t)
            val ax = m.x[a]; val ay = m.y[a]; val bx = m.x[b]; val by = m.y[b]; val cx = m.x[c]; val cy = m.y[c]
            val d = 2 * (ax * (by - cy) + bx * (cy - ay) + cx * (ay - by))
            val ux = ((ax * ax + ay * ay) * (by - cy) + (bx * bx + by * by) * (cy - ay) + (cx * cx + cy * cy) * (ay - by)) / d
            val uy = ((ax * ax + ay * ay) * (cx - bx) + (bx * bx + by * by) * (ax - cx) + (cx * cx + cy * cy) * (bx - ax)) / d
            val r2 = (ax - ux) * (ax - ux) + (ay - uy) * (ay - uy)
            for (v in 0 until m.numNodos) {
                if (v == a || v == b || v == c) continue
                val d2 = (m.x[v] - ux) * (m.x[v] - ux) + (m.y[v] - uy) * (m.y[v] - uy)
                assertTrue(d2 >= r2 * (1 - 1e-9), "el nodo $v está dentro del círculo del triángulo $t ($d2 < $r2)")
            }
        }
    }

    private fun euler(m: Malla, agujeros: Int) = assertEquals(2, m.numNodos - m.numAristas + (m.numTriangulos + 1 + agujeros), "V − E + F")

    @Test
    fun `cuadrado - circulo vacio, areas, Euler, angulo minimo y area maxima`() {
        val m = exito(Mallador.generar(cuadrado, emptyList(), OpcionesMalla(areaMaxima = 0.01, anguloMinimo = 20.0)))
        circuloVacio(m)
        assertEquals(1.0, m.areaTotal(), 1e-12)
        euler(m, 0)
        assertTrue(m.anguloMinimo() >= 20.0, "ángulo mínimo ${m.anguloMinimo()}")
        assertTrue((0 until m.numTriangulos).all { m.area(it) <= 0.01 * (1 + 1e-9) })
        assertTrue((0 until m.numTriangulos).all { m.area(it) > 0 }, "todos con orientación positiva")
        assertTrue(m.numTriangulos >= 100)
        // la calidad: el histograma suma el número de triángulos y no hay ninguno por debajo de 20°
        assertEquals(m.numTriangulos, m.histogramaCalidad().sum())
        assertEquals(0, m.histogramaCalidad()[0] + m.histogramaCalidad()[1])
    }

    @Test
    fun `ele y cuadrado con agujero - areas, Euler con las caras de los agujeros y circulo vacio`() {
        val l = exito(Mallador.generar(ele, emptyList(), OpcionesMalla(areaMaxima = 0.02)))
        assertEquals(3.0, l.areaTotal(), 1e-12)
        euler(l, 0)
        circuloVacio(l)
        assertTrue(l.anguloMinimo() >= 20.0)
        val h = exito(Mallador.generar(cuadrado, listOf(agujero), OpcionesMalla(areaMaxima = 0.005)))
        assertEquals(1.0 - 0.04, h.areaTotal(), 1e-12)
        euler(h, 1)
        circuloVacio(h)
        assertTrue(h.anguloMinimo() >= 20.0)
        // ningún triángulo dentro del agujero
        for (t in 0 until h.numTriangulos) {
            val (cx, cy) = h.centroide(t)
            assertTrue(!(cx > 0.4 && cx < 0.6 && cy > 0.4 && cy < 0.6), "triángulo $t en el agujero")
        }
    }

    @Test
    fun `fronteras etiquetadas - cada lado del poligono y del agujero suma su longitud`() {
        val m = exito(Mallador.generar(cuadrado, listOf(agujero), OpcionesMalla(areaMaxima = 0.01)))
        val largo = HashMap<Frontera, Double>()
        for (f in m.fronteras) largo[f.frontera] = (largo[f.frontera] ?: 0.0) + sqrt((m.x[f.a] - m.x[f.b]).let { it * it } + (m.y[f.a] - m.y[f.b]).let { it * it })
        for (lado in 0 until 4) assertEquals(1.0, largo[Frontera(0, lado)]!!, 1e-12, "lado $lado del exterior")
        for (lado in 0 until 4) assertEquals(0.2, largo[Frontera(1, lado)]!!, 1e-12, "lado $lado del agujero")
        // cada arista de frontera es lado de exactamente un triángulo de la malla
        val cuenta = HashMap<Long, Int>()
        for (t in 0 until m.numTriangulos) { val v = m.vertices(t).toList(); for (k in 0 until 3) { val a = v[k]; val b = v[(k + 1) % 3]; val key = minOf(a, b).toLong() * 1_000_000 + maxOf(a, b); cuenta[key] = (cuenta[key] ?: 0) + 1 } }
        for (f in m.fronteras) assertEquals(1, cuenta[minOf(f.a, f.b).toLong() * 1_000_000 + maxOf(f.a, f.b)], "arista de frontera ${f.a}–${f.b}")
    }

    @Test
    fun `refinamiento uniforme - cada triangulo en cuatro, mismas areas y V mas E nodos`() {
        val m = exito(Mallador.generar(ele, emptyList(), OpcionesMalla(areaMaxima = 0.1)))
        val r = m.refinarUniforme()
        assertEquals(4 * m.numTriangulos, r.numTriangulos)
        assertEquals(m.numNodos + m.numAristas, r.numNodos)
        assertEquals(m.areaTotal(), r.areaTotal(), 1e-12)
        assertEquals(2 * m.fronteras.size, r.fronteras.size)
        euler(r, 0)
        // el refinamiento uniforme conserva los ángulos (los 4 hijos son semejantes al padre o su medial)
        assertEquals(m.anguloMinimo(), r.anguloMinimo(), 1e-9)
    }

    @Test
    fun `un poligono en sentido horario, sin area maxima y un triangulo solo`() {
        val horario = pol(0.0, 0.0, 0.0, 1.0, 1.0, 1.0, 1.0, 0.0)
        val m = exito(Mallador.generar(horario, emptyList(), OpcionesMalla()))
        assertEquals(1.0, m.areaTotal(), 1e-12)
        assertTrue(m.anguloMinimo() >= 20.0)
        val t = exito(Mallador.generar(pol(0.0, 0.0, 1.0, 0.0, 0.5, 0.8), emptyList(), OpcionesMalla(anguloMinimo = 0.0)))
        assertEquals(1, t.numTriangulos)
        assertEquals(3, t.numNodos)
    }

    @Test
    fun `errores tipados - autointerseccion, agujero fuera, pocos vertices y demasiados triangulos`() {
        fun error(r: Resultado<Malla>) = (r as Resultado.Fallo).error
        assertIs<ErrorNumerico.ParametroInvalido>(error(Mallador.generar(pol(0.0, 0.0, 1.0, 1.0, 1.0, 0.0, 0.0, 1.0), emptyList(), OpcionesMalla())), "lazo")
        assertIs<ErrorNumerico.ParametroInvalido>(error(Mallador.generar(cuadrado, listOf(pol(2.0, 2.0, 3.0, 2.0, 3.0, 3.0)), OpcionesMalla())), "agujero fuera")
        assertIs<ErrorNumerico.ParametroInvalido>(error(Mallador.generar(pol(0.0, 0.0, 1.0, 0.0), emptyList(), OpcionesMalla())))
        assertIs<ErrorNumerico.ParametroInvalido>(error(Mallador.generar(cuadrado, emptyList(), OpcionesMalla(areaMaxima = -1.0))))
        assertIs<ErrorNumerico.MemoriaInsuficiente>(error(Mallador.generar(cuadrado, emptyList(), OpcionesMalla(areaMaxima = 1e-9))))
    }

    @Test
    fun `cuadratura de Dunavant exacta hasta su grado en el triangulo de referencia y en uno cualquiera`() {
        fun fact(n: Int) = (1..n).fold(1.0) { a, b -> a * b }
        for (grado in 1..8) {
            val regla = Cuadratura.triangulo(grado)
            assertEquals(1.0, regla.pesos.sum(), 1e-14, "grado $grado: los pesos suman 1")
            var peor = 0.0
            for (a in 0..grado) for (b in 0..grado - a) {
                // ∫ xᵃ yᵇ en el triángulo (0,0), (1,0), (0,1) = a! b!/(a + b + 2)!
                val exacta = fact(a) * fact(b) / fact(a + b + 2)
                var s = 0.0
                for (q in regla.pesos.indices) s += regla.pesos[q] * Math.pow(regla.l2[q], a.toDouble()) * Math.pow(regla.l3[q], b.toDouble())
                peor = max(peor, abs(0.5 * s - exacta) / exacta)
            }
            assertTrue(peor < 1e-13, "grado $grado: error relativo $peor")
            // y el grado siguiente ya no es exacto en algún monomio
            var falla = false
            for (a in 0..grado + 1) {
                val b = grado + 1 - a
                val exacta = fact(a) * fact(b) / fact(a + b + 2)
                var s = 0.0
                for (q in regla.pesos.indices) s += regla.pesos[q] * Math.pow(regla.l2[q], a.toDouble()) * Math.pow(regla.l3[q], b.toDouble())
                if (abs(0.5 * s - exacta) > 1e-12 * exacta) falla = true
            }
            assertTrue(falla, "grado $grado: no debería integrar exacto el grado ${grado + 1}")
        }
        // en un triángulo cualquiera: ∫ x² y sobre (1,1), (4,2), (2,5) con la regla de grado 3 frente a la de grado 8
        val t = doubleArrayOf(1.0, 1.0, 4.0, 2.0, 2.0, 5.0)
        assertEquals(Cuadratura.integrar(t, 8) { x, y -> x * x * y }, Cuadratura.integrar(t, 3) { x, y -> x * x * y }, 1e-11)
        assertEquals(5.5, Cuadratura.integrar(t, 1) { _, _ -> 1.0 }, 1e-14) // el área
        // Gauss-Legendre en un segmento: exacta hasta 2n − 1
        for (n in 1..5) {
            val g = Cuadratura.segmento(n)
            for (k in 0 until 2 * n) {
                var s = 0.0
                for (q in g.nodos.indices) s += g.pesos[q] * Math.pow(g.nodos[q], k.toDouble())
                assertEquals(1.0 / (k + 1), s, 1e-14, "n = $n, x^$k en [0, 1]")
            }
        }
    }

    @Test
    fun `un circulo de 64 lados con decenas de miles de triangulos en poco tiempo`() {
        val n = 64
        val c = Poligono(DoubleArray(n) { Math.cos(2 * Math.PI * it / n) }, DoubleArray(n) { Math.sin(2 * Math.PI * it / n) })
        val t0 = System.nanoTime()
        val m = exito(Mallador.generar(c, emptyList(), OpcionesMalla(areaMaxima = 1e-4)))
        val ms = (System.nanoTime() - t0) / 1e6
        assertTrue(m.numTriangulos > 25_000, "${m.numTriangulos} triángulos")
        assertEquals(abs(c.areaConSigno()), m.areaTotal(), 1e-10)
        euler(m, 0)
        assertTrue(m.anguloMinimo() >= 20.0)
        assertTrue(ms < 20_000, "$ms ms")
    }
}
