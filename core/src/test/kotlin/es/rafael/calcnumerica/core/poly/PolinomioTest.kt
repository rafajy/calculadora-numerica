package es.rafael.calcnumerica.core.poly

import es.rafael.calcnumerica.core.plataforma.toDouble
import java.lang.Math
import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Rng
import es.rafael.calcnumerica.core.common.Valor
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** Polinomios (fase 17B): aritmética, Horner con cota de error y todas las raíces por la matriz compañera equilibrada. */
class PolinomioTest {
    private fun p(vararg desc: Double) = Polinomio.deDescendentes(desc)

    private fun raices(pol: Polinomio): RaicesDePolinomio = (assertIs<Resultado.Exito<RaicesDePolinomio>>(RaicesPolinomio.calcular(pol))).valor

    /** Las raíces (con repetición) como pares (re, im) ordenados. */
    private fun pares(r: RaicesDePolinomio): List<Pair<Double, Double>> = (0 until r.re.size).map { r.re[it] to r.im[it] }

    @Test
    fun `los coeficientes se dan de mayor a menor grado y se quitan los ceros de delante`() {
        val q = p(0.0, 0.0, 1.0, -3.0, 2.0)
        assertEquals(2, q.grado)
        assertContentEquals(doubleArrayOf(1.0, -3.0, 2.0), q.descendentes())
        assertEquals(0, p(0.0).grado)
        assertTrue(p(0.0, 0.0).esCero)
    }

    @Test
    fun `suma producto division derivada e integral`() {
        val a = p(1.0, -3.0, 2.0) // x² − 3x + 2
        val b = p(1.0, -1.0) // x − 1
        assertContentEquals(doubleArrayOf(1.0, -2.0, 1.0), (a + b).descendentes())
        assertContentEquals(doubleArrayOf(1.0, -4.0, 5.0, -2.0), (a * b).descendentes())
        val (cociente, resto) = a.dividir(b)
        assertContentEquals(doubleArrayOf(1.0, -2.0), cociente.descendentes())
        assertTrue(resto.esCero)
        val (q2, r2) = p(1.0, 0.0, 1.0).dividir(p(1.0, -1.0)) // x² + 1 = (x − 1)(x + 1) + 2
        assertContentEquals(doubleArrayOf(1.0, 1.0), q2.descendentes())
        assertContentEquals(doubleArrayOf(2.0), r2.descendentes())
        assertContentEquals(doubleArrayOf(2.0, -3.0), a.derivada().descendentes())
        assertContentEquals(doubleArrayOf(1.0 / 3.0, -1.5, 2.0, 0.0), a.integral().descendentes())
        assertFailsWith<IllegalArgumentException> { a.dividir(p(0.0)) }
        // un divisor de mayor grado: cociente 0 y el resto es el propio dividendo
        val (q3, r3) = b.dividir(a)
        assertTrue(q3.esCero)
        assertContentEquals(b.descendentes(), r3.descendentes())
    }

    @Test
    fun `horner con su cota de error de redondeo`() {
        val a = p(2.0, -6.0, 2.0, -1.0)
        assertEquals(5.0, a.evaluar(3.0), 0.0) // 54 − 54 + 6 − 1
        // (x − 1)⁷ desarrollado cerca de 1: el valor es diminuto y la cota de Higham lo envuelve
        val b = Polinomio.deDescendentes(doubleArrayOf(1.0, -7.0, 21.0, -35.0, 35.0, -21.0, 7.0, -1.0))
        for (x in listOf(0.99, 1.0, 1.01, 1.0 + 1e-6)) {
            val (v, cota) = b.evaluarConCota(x)
            val exacto = Math.pow(x - 1.0, 7.0)
            assertTrue(abs(v - exacto) <= cota + 1e-300, "en $x: |$v − $exacto| > $cota")
        }
        val (zr, zi) = p(1.0, 0.0, 1.0).evaluarComplejo(0.0, 1.0) // i² + 1 = 0
        assertEquals(0.0, zr, 0.0)
        assertEquals(0.0, zi, 0.0)
    }

    @Test
    fun `las raices de referencia`() {
        // x³ − 6x² + 11x − 6 = (x − 1)(x − 2)(x − 3)
        val r = raices(p(1.0, -6.0, 11.0, -6.0))
        assertTrue(r.todasReales)
        for ((k, esperado) in listOf(1.0, 2.0, 3.0).withIndex()) assertEquals(esperado, r.re[k], 1e-13)
        // x² + 1 → ±i exactas
        val i = raices(p(1.0, 0.0, 1.0))
        assertEquals(listOf(0.0 to -1.0, 0.0 to 1.0), pares(i))
        // x² − 2 → ±√2
        val s = raices(p(1.0, 0.0, -2.0))
        assertEquals(-sqrt(2.0), s.re[0], 1e-15)
        assertEquals(sqrt(2.0), s.re[1], 1e-15)
        // un factor xᵏ da raíces 0 exactas: x³(x − 5)
        val z = raices(p(1.0, -5.0, 0.0, 0.0, 0.0))
        assertEquals(listOf(0.0, 5.0), z.distintasRe.toList())
        assertEquals(listOf(3, 1), z.multiplicidades.toList())
        // grado 1
        assertEquals(-0.5, raices(p(4.0, 2.0)).re[0], 0.0)
    }

    @Test
    fun `una raiz multiple se agrupa con su multiplicidad y su centro es preciso`() {
        // (x − 1)³: la compañera da tres raíces a ≈ ε^(1/3) de 1; agrupadas, el centro vuelve a ser 1 casi exacto
        val r = raices(p(1.0, -3.0, 3.0, -1.0))
        assertEquals(listOf(3), r.multiplicidades.toList())
        assertEquals(1.0, r.distintasRe[0], 1e-12)
        assertEquals(0.0, r.distintasIm[0], 0.0)
        assertTrue(r.avisos.any { it.codigo == CodigoAviso.RAIZ_MULTIPLE_SOSPECHADA })
        // (x − 2)²(x + 1): una doble y una simple
        val d = raices(p(1.0, -3.0, 0.0, 4.0))
        assertEquals(listOf(-1.0, 2.0), d.distintasRe.toList().map { Math.round(it * 1e10) / 1e10 })
        assertEquals(listOf(1, 2), d.multiplicidades.toList())
        // dos raíces distintas pero cercanas (1 y 1,001) NO se juntan
        val c = raices(p(1.0, -2.001, 1.001))
        assertEquals(listOf(1, 1), c.multiplicidades.toList())
        assertEquals(1.0, c.distintasRe[0], 1e-12)
        assertEquals(1.001, c.distintasRe[1], 1e-12)
    }

    @Test
    fun `las raices complejas salen en pares conjugados`() {
        // (x² + 2x + 5)(x − 3) = x³ − x² − x − 15 → −1 ± 2i y 3
        val r = raices(p(1.0, -1.0, -1.0, -15.0))
        val ps = pares(r)
        assertEquals(3, ps.size)
        assertEquals(-1.0, ps[0].first, 1e-13); assertEquals(-2.0, ps[0].second, 1e-13)
        assertEquals(-1.0, ps[1].first, 1e-13); assertEquals(2.0, ps[1].second, 1e-13)
        assertEquals(3.0, ps[2].first, 1e-13); assertEquals(0.0, ps[2].second, 0.0)
        assertTrue(!r.todasReales)
    }

    @Test
    fun `wilkinson 20 se calcula y avisa del mal condicionamiento`() {
        var w = p(1.0)
        for (k in 1..20) w *= p(1.0, -k.toDouble())
        val r = RaicesPolinomio.calcular(w)
        val e = assertIs<Resultado.Exito<RaicesDePolinomio>>(r)
        assertEquals(20, e.valor.re.size)
        // los coeficientes redondeados ya cambian las raíces: no se piden más que 2 cifras… y se avisa
        for (k in 0 until 20) assertTrue(hypot(e.valor.re[k] - (k + 1), e.valor.im[k]) < 0.1, "raíz ${k + 1}: ${e.valor.re[k]} ${e.valor.im[k]}")
        assertTrue(e.avisos.any { it.codigo == CodigoAviso.PRECISION_LIMITADA }, e.avisos.toString())
        assertTrue(e.comprobacion!!.superada, "el error hacia atrás sigue siendo pequeño: ${e.comprobacion}")
    }

    @Test
    fun `cincuenta polinomios aleatorios tienen residuo de maquina en cada raiz`() {
        val rng = Rng(17)
        repeat(50) { caso ->
            val n = 2 + caso % 12
            val coef = DoubleArray(n + 1) { rng.siguienteDouble() * 2 - 1 }
            coef[0] = 1.0 + rng.siguienteDouble()
            val pol = Polinomio.deDescendentes(coef)
            val e = assertIs<Resultado.Exito<RaicesDePolinomio>>(RaicesPolinomio.calcular(pol), "caso $caso")
            assertEquals(n, e.valor.re.size)
            assertTrue(e.residuo!!.norma <= 1e3 * n * 2.2e-16, "caso $caso: residuo ${e.residuo}")
            assertTrue(e.comprobacion!!.superada, "caso $caso")
        }
    }

    @Test
    fun `escala de los coeficientes y de las raices`() {
        val base = raices(p(1.0, -6.0, 11.0, -6.0)).re
        for (s in listOf(1e-8, 1e8)) {
            val r = raices(p(s, -6 * s, 11 * s, -6 * s)).re
            for (k in 0..2) assertEquals(base[k], r[k], 1e-12)
        }
        // raíces 1e8·{1, 2, 3} y 1e-8·{1, 2, 3}
        for (s in listOf(1e8, 1e-8)) {
            val r = raices(p(1.0, -6 * s, 11 * s * s, -6 * s * s * s)).re
            for (k in 0..2) assertEquals((k + 1) * s, r[k], 1e-12 * s)
        }
    }

    @Test
    fun `constante y polinomio nulo son errores tipados`() {
        assertIs<ErrorNumerico.ProblemaIncompatible>((RaicesPolinomio.calcular(p(3.0)) as Resultado.Fallo).error)
        assertIs<ErrorNumerico.SinUnicidad>((RaicesPolinomio.calcular(p(0.0, 0.0)) as Resultado.Fallo).error)
    }

    @Test
    fun `las salidas son guardables`() {
        val r = raices(p(1.0, -3.0, 2.0))
        val salidas = r.salidas()
        assertIs<Valor.Vector>(salidas[0].valor)
        assertIs<Valor.VectorComplejo>(raices(p(1.0, 0.0, 1.0)).salidas()[0].valor)
        assertEquals("multiplicidades", salidas.last().nombre)
    }
}

/** Las operaciones del módulo Polinomios con su comprobación (fase 17B). */
class AritmeticaPolinomiosTest {
    private fun p(vararg d: Double) = Polinomio.deDescendentes(d)

    @Test
    fun `division con comprobacion y evaluacion con cota`() {
        val r = assertIs<Resultado.Exito<es.rafael.calcnumerica.core.common.ConSalidas>>(AritmeticaPolinomios.calcular(OperacionPolinomio.DIVISION, p(1.0, 0.0, 1.0), p(1.0, -1.0)))
        assertEquals(listOf("cociente", "resto"), r.valor.salidas().map { it.nombre })
        assertTrue(r.comprobacion!!.superada)
        val e = assertIs<Resultado.Exito<es.rafael.calcnumerica.core.common.ConSalidas>>(AritmeticaPolinomios.calcular(OperacionPolinomio.EVALUAR, p(1.0, -3.0, 2.0), x = doubleArrayOf(0.0, 1.0, 2.0)))
        val v = assertIs<Valor.Vector>(e.valor.salidas()[0].valor)
        assertEquals(listOf(2.0, 0.0, 0.0), (0 until v.tamano).map { v[it] })
        assertTrue(e.errorEstimado!!.absoluto!! > 0)
        assertTrue(assertIs<Resultado.Exito<es.rafael.calcnumerica.core.common.ConSalidas>>(AritmeticaPolinomios.calcular(OperacionPolinomio.PRIMITIVA, p(3.0, 2.0, 1.0))).comprobacion!!.superada)
        assertIs<Resultado.Fallo>(AritmeticaPolinomios.calcular(OperacionPolinomio.DIVISION, p(1.0), p(0.0)))
        assertIs<Resultado.Fallo>(AritmeticaPolinomios.calcular(OperacionPolinomio.SUMA, p(1.0)))
        assertEquals(es.rafael.calcnumerica.core.common.MetodoId.POLI_RAICES, (AritmeticaPolinomios.calcular(OperacionPolinomio.RAICES, p(1.0, -1.0)) as Resultado.Exito).metodo)
    }
}

/** Gráficas del módulo Polinomios (fase 17B). */
class GraficosPoliTest {
    @Test
    fun `la grafica contiene las raices reales y la ventana se ajusta entre ellas`() {
        val p = Polinomio.deDescendentes(doubleArrayOf(1.0, -6.0, 11.0, -6.0))
        val e = es.rafael.calcnumerica.core.plot.GraficosPoli.funcion(p, doubleArrayOf(1.0, 2.0, 3.0), DoubleArray(3))!!
        val puntos = e.primitivas.filterIsInstance<es.rafael.calcnumerica.core.plot.Puntos>().single()
        assertContentEquals(doubleArrayOf(1.0, 2.0, 3.0), puntos.xs)
        assertTrue(e.ejeX.min!! < 1.0 && e.ejeX.max!! > 3.0)
        assertTrue(e.ejeY.max!! < 10.0, "la ventana no se va a los extremos: ${e.ejeY}")
        // sin raíces reales (x² + 1) también se dibuja, y el plano complejo marca ±i
        assertTrue(es.rafael.calcnumerica.core.plot.GraficosPoli.funcion(Polinomio.deDescendentes(doubleArrayOf(1.0, 0.0, 1.0)), doubleArrayOf(0.0, 0.0), doubleArrayOf(-1.0, 1.0)) != null)
        val c = es.rafael.calcnumerica.core.plot.GraficosPoli.planoComplejo(doubleArrayOf(0.0, 0.0), doubleArrayOf(-1.0, 1.0))!!
        assertContentEquals(doubleArrayOf(-1.0, 1.0), c.primitivas.filterIsInstance<es.rafael.calcnumerica.core.plot.Puntos>().single().ys)
    }
}
