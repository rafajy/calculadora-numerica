package es.rafael.calcnumerica.core.mesh

import es.rafael.calcnumerica.core.plataforma.sincronizado
import kotlin.math.sqrt

/** Una regla en el triángulo: coordenadas baricéntricas (l1, l2, l3) de cada punto y pesos que suman 1 (se multiplican por el área). */
class ReglaTriangulo internal constructor(val l1: DoubleArray, val l2: DoubleArray, val l3: DoubleArray, val pesos: DoubleArray, val grado: Int)

/** Una regla de Gauss-Legendre en [0, 1]: nodos y pesos (suman 1). */
class ReglaSegmento internal constructor(val nodos: DoubleArray, val pesos: DoubleArray)

/**
 * **Cuadraturas en triángulos de Dunavant** (D. A. Dunavant, «High degree efficient symmetrical Gaussian quadrature rules for the triangle»,
 * IJNME 21, 1985), de grado 1 a 8 (exactas en los polinomios de ese grado), con los valores de sus tablas; y **Gauss-Legendre** de 1 a 5 puntos en
 * un segmento. Las usan los elementos finitos (23H): ∫_T f ≈ |T|·Σ wₖ f(xₖ).
 */
object Cuadratura {
    private class Orbita(val tipo: Int, val a: Double, val b: Double, val c: Double, val w: Double)

    // tipo 1: el centroide; tipo 3: (a, b, b) y sus 3 permutaciones; tipo 6: (a, b, c) y sus 6 permutaciones
    private val TABLAS: Map<Int, List<Orbita>> = mapOf(
        1 to listOf(Orbita(1, 1.0 / 3, 1.0 / 3, 1.0 / 3, 1.0)),
        2 to listOf(Orbita(3, 2.0 / 3, 1.0 / 6, 1.0 / 6, 1.0 / 3)),
        3 to listOf(Orbita(1, 1.0 / 3, 1.0 / 3, 1.0 / 3, -0.5625), Orbita(3, 0.6, 0.2, 0.2, 25.0 / 48)),
        4 to listOf(
            Orbita(3, 0.108103018168070, 0.445948490915965, 0.445948490915965, 0.223381589678011),
            Orbita(3, 0.816847572980459, 0.091576213509771, 0.091576213509771, 0.109951743655322),
        ),
        5 to listOf(
            Orbita(1, 1.0 / 3, 1.0 / 3, 1.0 / 3, 0.225),
            Orbita(3, 0.059715871789770, 0.470142064105115, 0.470142064105115, 0.132394152788506),
            Orbita(3, 0.797426985353087, 0.101286507323456, 0.101286507323456, 0.125939180544827),
        ),
        6 to listOf(
            Orbita(3, 0.501426509658179, 0.249286745170910, 0.249286745170910, 0.116786275726379),
            Orbita(3, 0.873821971016996, 0.063089014491502, 0.063089014491502, 0.050844906370207),
            Orbita(6, 0.053145049844817, 0.310352451033784, 0.636502499121399, 0.082851075618374),
        ),
        7 to listOf(
            Orbita(1, 1.0 / 3, 1.0 / 3, 1.0 / 3, -0.149570044467682),
            Orbita(3, 0.479308067841920, 0.260345966079040, 0.260345966079040, 0.175615257433208),
            Orbita(3, 0.869739794195568, 0.065130102902216, 0.065130102902216, 0.053347235608838),
            Orbita(6, 0.048690315425316, 0.312865496004874, 0.638444188569810, 0.077113760890257),
        ),
        8 to listOf(
            Orbita(1, 1.0 / 3, 1.0 / 3, 1.0 / 3, 0.144315607677787),
            Orbita(3, 0.081414823414554, 0.459292588292723, 0.459292588292723, 0.095091634267285),
            Orbita(3, 0.658861384496480, 0.170569307751760, 0.170569307751760, 0.103217370534718),
            Orbita(3, 0.898905543365938, 0.050547228317031, 0.050547228317031, 0.032458497623198),
            Orbita(6, 0.008394777409958, 0.263112829634638, 0.728492392955404, 0.027230314174435),
        ),
    )

    private val cache = HashMap<Int, ReglaTriangulo>()

    /** La regla de Dunavant de [grado] (1 a 8; uno mayor da la de 8). */
    fun triangulo(grado: Int): ReglaTriangulo = sincronizado(cache) {
        val g = grado.coerceIn(1, 8)
        cache.getOrPut(g) {
            val l1 = ArrayList<Double>(); val l2 = ArrayList<Double>(); val l3 = ArrayList<Double>(); val w = ArrayList<Double>()
            fun punto(a: Double, b: Double, c: Double, peso: Double) { l1.add(a); l2.add(b); l3.add(c); w.add(peso) }
            for (o in TABLAS.getValue(g)) when (o.tipo) {
                1 -> punto(o.a, o.b, o.c, o.w)
                3 -> { punto(o.a, o.b, o.b, o.w); punto(o.b, o.a, o.b, o.w); punto(o.b, o.b, o.a, o.w) }
                else -> {
                    punto(o.a, o.b, o.c, o.w); punto(o.a, o.c, o.b, o.w); punto(o.b, o.a, o.c, o.w)
                    punto(o.b, o.c, o.a, o.w); punto(o.c, o.a, o.b, o.w); punto(o.c, o.b, o.a, o.w)
                }
            }
            ReglaTriangulo(l1.toDoubleArray(), l2.toDoubleArray(), l3.toDoubleArray(), w.toDoubleArray(), g)
        }
    }

    /** ∫ f sobre el triángulo de vértices [v] = (x₁, y₁, x₂, y₂, x₃, y₃) con la regla de [grado]. */
    fun integrar(v: DoubleArray, grado: Int, f: (Double, Double) -> Double): Double {
        val r = triangulo(grado)
        val area = 0.5 * kotlin.math.abs((v[2] - v[0]) * (v[5] - v[1]) - (v[4] - v[0]) * (v[3] - v[1]))
        var s = 0.0
        for (q in r.pesos.indices) {
            val x = r.l1[q] * v[0] + r.l2[q] * v[2] + r.l3[q] * v[4]
            val y = r.l1[q] * v[1] + r.l2[q] * v[3] + r.l3[q] * v[5]
            s += r.pesos[q] * f(x, y)
        }
        return area * s
    }

    /** Gauss-Legendre de [n] puntos (1 a 5) en [0, 1]. */
    fun segmento(n: Int): ReglaSegmento {
        val (x, w) = when (n.coerceIn(1, 5)) {
            1 -> doubleArrayOf(0.0) to doubleArrayOf(2.0)
            2 -> doubleArrayOf(-1 / sqrt(3.0), 1 / sqrt(3.0)) to doubleArrayOf(1.0, 1.0)
            3 -> doubleArrayOf(-sqrt(0.6), 0.0, sqrt(0.6)) to doubleArrayOf(5.0 / 9, 8.0 / 9, 5.0 / 9)
            4 -> {
                val a = sqrt(3.0 / 7 - 2.0 / 7 * sqrt(1.2)); val b = sqrt(3.0 / 7 + 2.0 / 7 * sqrt(1.2))
                val wa = (18 + sqrt(30.0)) / 36; val wb = (18 - sqrt(30.0)) / 36
                doubleArrayOf(-b, -a, a, b) to doubleArrayOf(wb, wa, wa, wb)
            }
            else -> {
                val a = sqrt(5 - 2 * sqrt(10.0 / 7)) / 3; val b = sqrt(5 + 2 * sqrt(10.0 / 7)) / 3
                val wa = (322 + 13 * sqrt(70.0)) / 900; val wb = (322 - 13 * sqrt(70.0)) / 900
                doubleArrayOf(-b, -a, 0.0, a, b) to doubleArrayOf(wb, wa, 128.0 / 225, wa, wb)
            }
        }
        return ReglaSegmento(DoubleArray(x.size) { 0.5 * (x[it] + 1) }, DoubleArray(w.size) { 0.5 * w[it] })
    }
}
