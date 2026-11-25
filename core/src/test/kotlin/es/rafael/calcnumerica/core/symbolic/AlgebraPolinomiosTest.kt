package es.rafael.calcnumerica.core.symbolic

import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.linalg.Racional
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * Fase 27A (PM13): álgebra exacta de polinomios y fracciones racionales. Validación del fichero: x⁴ − 1 = (x − 1)(x + 1)(x² + 1);
 * 1/(x² − 1) = ½/(x − 1) − ½/(x + 1); mcd(x² − 1, x² − 2x + 1) = x − 1; x² − 2 es irreducible sobre ℚ; recomponer devuelve el original exacto.
 * Más: productos de cuadráticos y cúbicos, factores repetidos en las fracciones simples, raíces exactas con radicales y complejas.
 */
class AlgebraPolinomiosTest {
    private fun <V : ConSalidas> exito(r: Resultado<V>) = assertIs<Resultado.Exito<V>>(r, r.toString())
    private fun p(vararg c: Long) = Polinomio(c.map { Racional.de(it) })
    private fun r(a: Long, b: Long = 1) = Racional(java.math.BigInteger.valueOf(a), java.math.BigInteger.valueOf(b))
    private fun recomponer(f: FactorizacionPoli): Polinomio = f.factores.fold(Polinomio(listOf(f.contenido))) { acc, (g, m) -> var a = acc; repeat(m) { a *= g }; a }

    @Test
    fun `x a la cuarta menos 1 y otros productos`() {
        val f = AlgebraPolinomios.factorizar(p(-1, 0, 0, 0, 1))
        assertEquals(listOf(p(-1, 1) to 1, p(1, 1) to 1, p(1, 0, 1) to 1), f.factores)
        assertEquals(p(-1, 0, 0, 0, 1), recomponer(f))
        // (x² + 1)(x² + 2): sin raíces racionales, dos cuadráticos
        val g = AlgebraPolinomios.factorizar(p(2, 0, 3, 0, 1))
        assertEquals(setOf(p(1, 0, 1), p(2, 0, 1)), g.factores.map { it.first }.toSet())
        // (x³ − 2)(x² + x + 1)·(x − 1)²·3
        val h0 = p(-2, 0, 0, 1) * p(1, 1, 1) * p(-1, 1) * p(-1, 1)
        val h = AlgebraPolinomios.factorizar(h0.por(r(3)))
        assertEquals(r(3), h.contenido)
        assertTrue(h.factores.contains(p(-1, 1) to 2) && h.factores.contains(p(1, 1, 1) to 1) && h.factores.contains(p(-2, 0, 0, 1) to 1), "${h.factores}")
        assertEquals(h0.por(r(3)), recomponer(h))
        // coeficientes fraccionarios: x² − 1/4 = (x − 1/2)(x + 1/2)
        assertEquals(listOf(Polinomio(listOf(r(-1, 2), Racional.UNO)) to 1, Polinomio(listOf(r(1, 2), Racional.UNO)) to 1), AlgebraPolinomios.factorizar(Polinomio(listOf(r(-1, 4), Racional.CERO, Racional.UNO))).factores)
    }

    @Test
    fun `x cuadrado menos 2 es irreducible`() {
        val f = AlgebraPolinomios.factorizar(p(-2, 0, 1))
        assertEquals(listOf(p(-2, 0, 1) to 1), f.factores)
        assertTrue(AlgebraPolinomios.irreducible(p(-2, 0, 1)))
        assertTrue(!AlgebraPolinomios.irreducible(p(-1, 0, 0, 0, 1)))
        // x⁴ + 1 también lo es sobre ℚ (sus factores cuadráticos llevan √2)
        assertTrue(AlgebraPolinomios.irreducible(p(1, 0, 0, 0, 1)))
    }

    @Test
    fun `mcd, mcm y Bezout`() {
        assertEquals(p(-1, 1), AlgebraPolinomios.mcd(p(-1, 0, 1), p(1, -2, 1)))
        assertEquals(p(-1, 1) * p(-1, 1) * p(1, 1), AlgebraPolinomios.mcm(p(-1, 0, 1), p(1, -2, 1)))
        val (g, s, t) = AlgebraPolinomios.euclidesExtendido(p(-1, 0, 1), p(2, 1))
        assertEquals(Polinomio.UNO, g)
        assertEquals(Polinomio.UNO, s * p(-1, 0, 1) + t * p(2, 1))
    }

    @Test
    fun `fracciones simples`() {
        val a = exito(AlgebraPolinomios.fraccionesSimples(Polinomio.UNO, p(-1, 0, 1)))
        assertEquals(MetodoId.POLI_FRACCIONES_SIMPLES, a.metodo)
        val t = a.valor.terminos
        assertEquals(2, t.size)
        assertTrue(t.any { it.factor == p(-1, 1) && it.numerador == Polinomio(listOf(r(1, 2))) && it.potencia == 1 })
        assertTrue(t.any { it.factor == p(1, 1) && it.numerador == Polinomio(listOf(r(-1, 2))) && it.potencia == 1 })
        assertTrue(a.comprobacion!!.superada)
        // (x³ + 2)/((x − 1)²(x² + 1)) = (3/2)/(x − 1)² + (x + 1/2)/(x² + 1): el término en 1/(x − 1) es 0 (a mano: x = 1 da B = 3/2,
        // y x³, x = 0 y x = −1 dan A = 0, C = 1, D = 1/2)
        val num = p(2, 0, 0, 1)
        val den = p(-1, 1) * p(-1, 1) * p(1, 0, 1)
        val b = exito(AlgebraPolinomios.fraccionesSimples(num, den)).valor
        assertEquals(Polinomio.CERO, b.parteEntera)
        assertEquals(listOf(TerminoSimple(Polinomio(listOf(r(3, 2))), p(-1, 1), 2), TerminoSimple(Polinomio(listOf(r(1, 2), Racional.UNO)), p(1, 0, 1), 1)), b.terminos)
        assertEquals(num to den, b.recomponer())
        // con parte entera: (x³)/(x² − 1) = x + x/(x² − 1) = x + ½/(x − 1) + ½/(x + 1)
        val c = exito(AlgebraPolinomios.fraccionesSimples(p(0, 0, 0, 1), p(-1, 0, 1))).valor
        assertEquals(p(0, 1), c.parteEntera)
        assertEquals(p(0, 0, 0, 1) to p(-1, 0, 1), c.recomponer())
        assertIs<ErrorNumerico.ParametroInvalido>(assertIs<Resultado.Fallo>(AlgebraPolinomios.fraccionesSimples(Polinomio.UNO, Polinomio.CERO)).error)
    }

    @Test
    fun `raices exactas con radicales y complejas`() {
        val r1 = exito(AlgebraPolinomios.raicesExactas(p(-2, 0, 1))).valor.raices
        assertEquals(setOf("√2", "−√2"), r1.map { it.texto }.toSet())
        assertTrue(r1.any { kotlin.math.abs(it.re - sqrt(2.0)) < 1e-15 })
        val r2 = exito(AlgebraPolinomios.raicesExactas(p(1, 1, 1))).valor.raices // x² + x + 1
        assertEquals(setOf("−1/2 + (√3/2)i", "−1/2 − (√3/2)i"), r2.map { it.texto }.toSet())
        val r3 = exito(AlgebraPolinomios.raicesExactas(p(-6, 11, -6, 1))).valor // (x−1)(x−2)(x−3)
        assertEquals(listOf("1", "2", "3"), r3.raices.map { it.texto })
        assertTrue(r3.comprobacion < 1e-12) // frente a las raíces numéricas de la 17B
        // un cúbico irreducible: sus raíces quedan solo numéricas, y se dice
        val r4 = exito(AlgebraPolinomios.raicesExactas(p(-2, 0, 0, 1)))
        assertEquals(3, r4.valor.raices.size)
        assertTrue(r4.valor.raices.all { !it.exacta })
        assertTrue(r4.avisos.isNotEmpty())
    }

    @Test
    fun `leer una fraccion racional del lenguaje`() {
        val (n, d) = AlgebraPolinomios.leerFraccion("(x^3 + 2)/((x - 1)^2*(x^2 + 1))", "x")!!
        assertEquals(p(2, 0, 0, 1) to (p(-1, 1) * p(-1, 1) * p(1, 0, 1)).monico(), n.por(Racional.UNO / d.principal) to d.monico())
        assertEquals(null, AlgebraPolinomios.leerFraccion("sin(x)/x", "x"))
        val (a, b) = AlgebraPolinomios.leerFraccion("1/2*x + 1/3", "x")!!
        assertEquals(Polinomio.UNO, b)
        assertEquals(Polinomio(listOf(r(1, 3), r(1, 2))), a)
    }
}
