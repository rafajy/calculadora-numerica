package es.rafael.calcnumerica.core.interp

import es.rafael.calcnumerica.core.plataforma.toDouble
import java.lang.Math
import java.lang.System
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.expr.Analizado
import es.rafael.calcnumerica.core.expr.CompiladorReal
import es.rafael.calcnumerica.core.expr.Interprete
import es.rafael.calcnumerica.core.testutil.CasosDeEscala
import es.rafael.calcnumerica.core.testutil.assertCercano
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.Test
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

class InterpolacionTest {

    private fun <V : Any> exito(r: Resultado<*>): V {
        assertTrue(r is Resultado.Exito<*>, "se esperaba éxito y fue $r")
        @Suppress("UNCHECKED_CAST")
        return r.valor as V
    }

    private fun bits(x: Double) = java.lang.Double.doubleToRawLongBits(x)

    private val x3 = doubleArrayOf(0.0, 1.0, 2.0)
    private val y3 = doubleArrayOf(1.0, 3.0, 7.0)

    // ---------- referencias del plan ----------

    @Test
    fun `los tres polinomios de (0,1), (1,3), (2,7) valen 4,75 en 1,5`() {
        val newton = exito<ResultadoInterpolacion>(Newton.interpolar(x3, y3, doubleArrayOf(1.5)))
        assertEquals(4.75, newton.valores[0], 0.0)
        assertEquals(listOf(1.0, 2.0, 1.0), (newton.interpolante as PolinomioNewton).coeficientes().toList())
        val lagrange = exito<ResultadoInterpolacion>(LagrangeBaricentrico.interpolar(x3, y3, doubleArrayOf(1.5)))
        assertCercano(4.75, lagrange.valores[0], tolRel = 1e-15)
        // Hermite sin más que los valores no aplica (pide derivadas); el spline natural da otro valor (no es el polinomio)
        val spline = exito<ResultadoInterpolacion>(SplineNatural.interpolar(x3, y3, doubleArrayOf(1.5)))
        // M₁ = 6·(4 − 2)/(2·2) = 3: S(1,5) = 3·0,5³/6 + (3 − 3/6)·0,5 + (7 − 0)·0,5 = 0,0625 + 1,25 + 3,5
        assertCercano(4.8125, spline.valores[0], tolRel = 1e-15)
    }

    @Test
    fun `la forma en potencias de x de (0,1), (1,3), (2,7) es 1 + x + x²`() {
        val p = exito<ResultadoInterpolacion>(Newton.interpolar(x3, y3)).interpolante as PolinomioNewton
        val c = p.enPotencias()!!
        assertEquals(3, c.size)
        for (k in 0..2) assertCercano(1.0, c[k], tolRel = 1e-15)
    }

    @Test
    fun `Hermite de x³ con sus derivadas en 0 y 1 reproduce x³ exactamente`() {
        val r = exito<ResultadoInterpolacion>(Hermite.interpolar(doubleArrayOf(0.0, 1.0), doubleArrayOf(0.0, 1.0), doubleArrayOf(0.0, 3.0)))
        val p = r.interpolante as PolinomioNewton
        assertEquals(listOf(0.0, 0.0, 1.0, 1.0), p.coeficientes().toList())
        for (k in -20..40) {
            val x = k * 0.0625
            assertEquals(x * x * x, p.evaluar(x), 0.0, "x = $x")
        }
    }

    @Test
    fun `Hermite reproduce valores y derivadas de sin en cinco nodos`() {
        val xs = doubleArrayOf(0.0, 0.4, 0.9, 1.3, 2.0)
        val r = exito<ResultadoInterpolacion>(Hermite.interpolar(xs, DoubleArray(5) { sin(xs[it]) }, DoubleArray(5) { cos(xs[it]) }, doubleArrayOf(0.65)))
        val p = r.interpolante as PolinomioNewton
        assertEquals(10, p.coeficientes().size) // grado 2n − 1 = 9
        for (x in xs) {
            assertCercano(sin(x), p.evaluar(x), tolRel = 1e-14, tolAbs = 1e-15)
            assertCercano(cos(x), p.derivada(x), tolRel = 1e-10, tolAbs = 1e-12)
        }
        assertCercano(sin(0.65), r.valores[0], tolRel = 1e-7) // error de interpolación ~ h¹⁰/10!
    }

    @Test
    fun `un spline de datos lineales sigue siendo lineal`() {
        val xs = doubleArrayOf(-3.0, -1.2, 0.0, 0.3, 2.5, 7.0, 7.1)
        val ys = DoubleArray(xs.size) { 2.5 * xs[it] - 1.0 }
        val s = exito<ResultadoInterpolacion>(SplineNatural.interpolar(xs, ys)).interpolante as SplineCubico
        for (m in s.funcion.segundas()!!) assertEquals(0.0, m, 1e-11)
        for (k in 0..200) {
            val x = minOf(-3.0 + k * 0.0505, 7.1) // el último, por redondeo, se saldría del dominio
            assertCercano(2.5 * x - 1.0, s.evaluar(x), tolRel = 1e-14, tolAbs = 1e-14)
        }
        for (t in s.tramos()) {
            assertEquals(0.0, t.c, 1e-10)
            assertEquals(0.0, t.d, 1e-10)
            assertCercano(2.5, t.b, tolRel = 1e-13)
        }
    }

    // ---------- propiedades ----------

    @Test
    fun `los cuatro interpolan los datos en los nodos`() {
        val xs = doubleArrayOf(0.3, -1.0, 2.2, 1.1, 5.0) // desordenados: los polinomios no los necesitan ordenados
        val ys = doubleArrayOf(2.0, -1.0, 0.5, 4.0, 3.0)
        for (r in listOf(Newton.interpolar(xs, ys), LagrangeBaricentrico.interpolar(xs, ys))) {
            val v = exito<ResultadoInterpolacion>(r)
            for (i in xs.indices) assertCercano(ys[i], v.interpolante.evaluar(xs[i]), tolRel = 1e-14, tolAbs = 1e-15)
            assertTrue((r as Resultado.Exito<*>).comprobacion!!.superada)
        }
        val orden = xs.indices.sortedBy { xs[it] }
        val sx = DoubleArray(5) { xs[orden[it]] }
        val sy = DoubleArray(5) { ys[orden[it]] }
        val s = exito<ResultadoInterpolacion>(SplineNatural.interpolar(sx, sy)).interpolante
        for (i in sx.indices) assertEquals(sy[i], s.evaluar(sx[i]), 0.0)
    }

    @Test
    fun `Newton y Lagrange dan el mismo polinomio`() {
        val azar = java.util.Random(91)
        repeat(30) {
            val n = 2 + azar.nextInt(10)
            val xs = DoubleArray(n) { it + 0.8 * azar.nextDouble() }
            val ys = DoubleArray(n) { azar.nextGaussian() }
            val a = exito<ResultadoInterpolacion>(Newton.interpolar(xs, ys)).interpolante
            val b = exito<ResultadoInterpolacion>(LagrangeBaricentrico.interpolar(xs, ys)).interpolante
            val rejilla = DoubleArray(51) { xs.first() + (xs.last() - xs.first()) * it / 50.0 }
            val escala = max(ys.maxOf { abs(it) }, rejilla.maxOf { abs(a.evaluar(it)) })
            for (x in rejilla) assertCercano(a.evaluar(x), b.evaluar(x), tolRel = 0.0, tolAbs = 1e-10 * escala, mensaje = "n=$n x=$x")
        }
    }

    @Test
    fun `el spline es C2 en los nodos interiores y natural en los extremos`() {
        val xs = doubleArrayOf(0.0, 0.5, 1.7, 2.0, 3.5, 4.0)
        val ys = DoubleArray(xs.size) { sin(xs[it]) }
        val s = exito<ResultadoInterpolacion>(SplineNatural.interpolar(xs, ys)).interpolante as SplineCubico
        val t = s.tramos()
        assertEquals(xs.size - 1, t.size)
        assertEquals(0.0, t.first().c, 0.0) // S″(x₀) = 2c₀ = 0
        val ult = t.last()
        val h = ult.x1 - ult.x0
        assertEquals(0.0, 2 * ult.c + 6 * ult.d * h, 1e-13) // S″(xₙ) = 0
        for (i in 0 until t.size - 1) {
            val a = t[i]
            val b = t[i + 1]
            val hh = a.x1 - a.x0
            assertCercano(b.a, a.a + a.b * hh + a.c * hh * hh + a.d * hh * hh * hh, tolRel = 1e-13, tolAbs = 1e-14)
            assertCercano(b.b, a.b + 2 * a.c * hh + 3 * a.d * hh * hh, tolRel = 1e-12, tolAbs = 1e-13)
            assertCercano(b.c, a.c + 3 * a.d * hh, tolRel = 1e-12, tolAbs = 1e-13)
        }
    }

    @Test
    fun `el polinomio de cada tramo da lo mismo que el spline`() {
        val xs = doubleArrayOf(1.0, 2.0, 4.0, 4.5, 8.0)
        val ys = doubleArrayOf(3.0, -1.0, 2.0, 2.5, 0.0)
        val s = exito<ResultadoInterpolacion>(SplineNatural.interpolar(xs, ys)).interpolante as SplineCubico
        for (t in s.tramos()) for (k in 0..10) {
            val x = t.x0 + (t.x1 - t.x0) * k / 10.0
            val u = x - t.x0
            assertCercano(s.evaluar(x), t.a + u * (t.b + u * (t.c + u * t.d)), tolRel = 1e-13, tolAbs = 1e-13)
        }
    }

    @Test
    fun `el spline converge con orden 4 en una funcion suave`() {
        fun error(n: Int): Double {
            val xs = DoubleArray(n + 1) { 1.0 + 2.0 * it / n }
            val s = exito<ResultadoInterpolacion>(SplineNatural.interpolar(xs, DoubleArray(n + 1) { sin(xs[it]) })).interpolante
            // lejos de los extremos (la condición natural S″ = 0 no es la de sin y allí el error es O(h²))
            var e = 0.0
            for (k in 0..1000) {
                val x = 1.5 + k * 0.001
                e = max(e, abs(s.evaluar(x) - sin(x)))
            }
            return e
        }
        val orden = kotlin.math.ln(error(80) / error(160)) / kotlin.math.ln(2.0)
        assertTrue(orden > 3.5, "orden observado $orden")
    }

    // ---------- escala ----------

    @Test
    fun `los resultados escalan con x y con y (1e-8 y 1e8)`() {
        CasosDeEscala.paraCadaEscala { e ->
            val xs = DoubleArray(3) { x3[it] * e }
            val ys = DoubleArray(3) { y3[it] * e }
            val p = exito<ResultadoInterpolacion>(Newton.interpolar(xs, ys, doubleArrayOf(1.5 * e)))
            assertCercano(4.75 * e, p.valores[0], tolRel = 1e-14)
            val l = exito<ResultadoInterpolacion>(LagrangeBaricentrico.interpolar(xs, ys, doubleArrayOf(1.5 * e)))
            assertCercano(4.75 * e, l.valores[0], tolRel = 1e-14)
            val s = exito<ResultadoInterpolacion>(SplineNatural.interpolar(xs, ys, doubleArrayOf(1.5 * e)))
            assertCercano(4.8125 * e, s.valores[0], tolRel = 1e-14)
            val h = exito<ResultadoInterpolacion>(Hermite.interpolar(doubleArrayOf(0.0, e), doubleArrayOf(0.0, e * e * e), doubleArrayOf(0.0, 3 * e * e), doubleArrayOf(0.5 * e)))
            assertCercano(0.125 * e * e * e, h.valores[0], tolRel = 1e-14)
        }
    }

    @Test
    fun `abscisas 1990 a 2030 no pierden precision`() {
        val xs = DoubleArray(5) { 1990.0 + 10 * it }
        val ys = DoubleArray(5) { val t = xs[it] - 2000; 3 + 0.5 * t - 0.01 * t * t }
        for (r in listOf(Newton.interpolar(xs, ys, doubleArrayOf(2015.0)), LagrangeBaricentrico.interpolar(xs, ys, doubleArrayOf(2015.0)))) {
            assertCercano(3 + 7.5 - 2.25, exito<ResultadoInterpolacion>(r).valores[0], tolRel = 1e-12)
        }
    }

    // ---------- errores tipados y avisos ----------

    @Test
    fun `datos no validos dan errores tipados con la fila`() {
        fun fallo(r: Resultado<*>): ErrorNumerico = (r as Resultado.Fallo).error
        assertTrue(fallo(Newton.interpolar(doubleArrayOf(0.0, 1.0, 0.0), doubleArrayOf(1.0, 2.0, 3.0))).mensaje.contains("repetida"))
        assertTrue(fallo(LagrangeBaricentrico.interpolar(doubleArrayOf(), doubleArrayOf())) is ErrorNumerico.ParametroInvalido)
        assertTrue(fallo(Newton.interpolar(doubleArrayOf(0.0, 1.0), doubleArrayOf(1.0))) is ErrorNumerico.ParametroInvalido)
        assertTrue(fallo(Newton.interpolar(doubleArrayOf(0.0, Double.NaN), doubleArrayOf(1.0, 2.0))) is ErrorNumerico.ParametroInvalido)
        val desordenado = fallo(SplineNatural.interpolar(doubleArrayOf(0.0, 2.0, 1.0), doubleArrayOf(1.0, 2.0, 3.0)))
        assertTrue(desordenado.mensaje.contains("creciente") && desordenado.mensaje.contains("3"), desordenado.mensaje)
        assertTrue(fallo(SplineNatural.interpolar(doubleArrayOf(0.0), doubleArrayOf(1.0))) is ErrorNumerico.ParametroInvalido)
        assertTrue(fallo(Hermite.interpolar(doubleArrayOf(0.0, 1.0), doubleArrayOf(0.0, 1.0), doubleArrayOf(0.0))) is ErrorNumerico.ParametroInvalido)
        // fuera del dominio del spline: error, no extrapolación
        val fuera = fallo(SplineNatural.interpolar(x3, y3, doubleArrayOf(2.5)))
        assertTrue(fuera.mensaje.contains("dominio"), fuera.mensaje)
    }

    @Test
    fun `un solo punto es el polinomio constante`() {
        val r = exito<ResultadoInterpolacion>(Newton.interpolar(doubleArrayOf(2.0), doubleArrayOf(5.0), doubleArrayOf(-1.0, 7.0)))
        assertEquals(listOf(5.0, 5.0), r.valores.toList())
    }

    @Test
    fun `extrapolar un polinomio y muchos nodos equiespaciados dan aviso`() {
        val r = Newton.interpolar(x3, y3, doubleArrayOf(3.0)) as Resultado.Exito<*>
        assertTrue(r.avisos.any { it.mensaje.contains("extrapol") })
        val n = 25
        val xs = DoubleArray(n) { -1.0 + 2.0 * it / (n - 1) }
        val runge = LagrangeBaricentrico.interpolar(xs, DoubleArray(n) { 1 / (1 + 25 * xs[it] * xs[it]) }) as Resultado.Exito<*>
        assertTrue(runge.avisos.any { it.mensaje.contains("Runge") })
    }

    // ---------- fórmulas legibles y copia a precisión completa ----------

    @Test
    fun `la formula legible va termino a termino`() {
        val p = exito<ResultadoInterpolacion>(Newton.interpolar(x3, y3)).interpolante
        assertEquals(listOf("p(x) = 1 + 2·x + 1·x·(x − 1)"), p.formulaLegible())
        val q = exito<ResultadoInterpolacion>(Newton.interpolar(doubleArrayOf(-2.0, 0.5), doubleArrayOf(-1.0, 4.0))).interpolante
        assertEquals(listOf("p(x) = −1 + 2·(x + 2)"), q.formulaLegible())
        val l = exito<ResultadoInterpolacion>(LagrangeBaricentrico.interpolar(x3, y3)).interpolante
        assertEquals(listOf("p(x) = 0.5·(x − 1)·(x − 2) − 3·x·(x − 2) + 3.5·x·(x − 1)"), l.formulaLegible())
        val s = exito<ResultadoInterpolacion>(SplineNatural.interpolar(x3, y3)).interpolante
        val lineas = s.formulaLegible()
        assertEquals(2, lineas.size)
        assertEquals("S₁(x) = 1 + 1.5·x + 0.5·x³,  0 ≤ x ≤ 1", lineas[0])
        assertEquals("S₂(x) = 3 + 3·(x − 1) + 1.5·(x − 1)² − 0.5·(x − 1)³,  1 ≤ x ≤ 2", lineas[1])
        // con otro formato de números (la app usa la coma decimal)
        assertEquals(listOf("p(x) = 0,5·(x − 1)·(x − 2) − 3·x·(x − 2) + 3,5·x·(x − 1)"), l.formulaLegible({ FormulaLegible.corto(it).replace('.', ',') }))
    }

    /** Define `p(x) = …` con la copia a precisión completa y compara lo que da el intérprete con el interpolante. */
    private fun comparaCopia(interp: Interpolante, puntos: DoubleArray, exacta: Boolean) {
        val texto = interp.expresion()
        assertNotNull(texto, "debería tener expresión")
        val i = Interprete()
        assertNull(i.definir("p(x) = $texto"))
        val f = (CompiladorReal.compilar("p(t)", listOf("t"), i.contexto) as Analizado.Ok).valor
        val escala = puntos.maxOf { abs(interp.evaluar(it)) }
        for (x in puntos) {
            val a = interp.evaluar(x)
            val b = f.evaluar(x)
            if (exacta) assertEquals(bits(a), bits(b), "x = $x: $a frente a $b")
            else assertCercano(a, b, tolRel = 0.0, tolAbs = 1e-12 * escala, mensaje = "x = $x")
        }
    }

    @Test
    fun `la copia a precision completa reproduce los mismos valores`() {
        val azar = java.util.Random(7)
        val xs = DoubleArray(8) { it * 0.7 + 0.3 * azar.nextDouble() - 1.3 }
        val ys = DoubleArray(8) { azar.nextGaussian() * 1e3 }
        val puntos = DoubleArray(60) { -1.5 + 5.5 * azar.nextDouble() }
        // Newton y Hermite: la copia ES la evaluación anidada (mismas operaciones IEEE): bit a bit
        comparaCopia(exito<ResultadoInterpolacion>(Newton.interpolar(xs, ys)).interpolante, puntos, exacta = true)
        comparaCopia(exito<ResultadoInterpolacion>(Hermite.interpolar(xs, ys, DoubleArray(8) { azar.nextGaussian() })).interpolante, puntos, exacta = true)
        // Lagrange: la copia es la forma de Newton del mismo polinomio y la evaluación la baricéntrica: iguales salvo redondeo
        comparaCopia(exito<ResultadoInterpolacion>(LagrangeBaricentrico.interpolar(xs, ys)).interpolante, puntos, exacta = false)
    }

    @Test
    fun `el spline se guarda como funcion tabulada que da los mismos valores bit a bit`() {
        val xs = doubleArrayOf(0.0, 0.3, 1.1, 2.0, 2.2, 3.7)
        val ys = doubleArrayOf(1.0, -0.4, 2.2, 0.1, 0.0, 5.0)
        val s = exito<ResultadoInterpolacion>(SplineNatural.interpolar(xs, ys)).interpolante as SplineCubico
        val i = Interprete()
        assertNull(i.contexto.definirConstante("s", s.funcion))
        val f = (CompiladorReal.compilar("s(t)", listOf("t"), i.contexto) as Analizado.Ok).valor
        for (k in 0..370) {
            val x = k * 0.01
            assertEquals(bits(s.evaluar(x)), bits(f.evaluar(x)), "x = $x")
        }
        assertNull(s.expresion()) // a trozos: no cabe en una sola expresión
        // la copia de cada tramo, a precisión completa, da lo mismo que el spline
        for (t in s.tramos()) {
            val g = (CompiladorReal.compilar(t.expresion(), listOf("x")) as Analizado.Ok).valor
            for (k in 0..10) {
                val x = t.x0 + (t.x1 - t.x0) * k / 10.0
                assertCercano(s.evaluar(x), g.evaluar(x), tolRel = 1e-13, tolAbs = 1e-14)
            }
        }
        assertTrue(s.copiaCompleta().lines().size == s.tramos().size)
    }

    @Test
    fun `la salida principal del spline es la funcion tabulada (guardar en variable)`() {
        val r = exito<ResultadoInterpolacion>(SplineNatural.interpolar(x3, y3, doubleArrayOf(0.5)))
        val salidas = r.salidas()
        assertTrue(salidas.any { (it.valor as? Valor.FuncionTabulada)?.esSpline == true })
        assertTrue(salidas.any { it.valor is Valor.Tabla }) // los tramos
        val p = exito<ResultadoInterpolacion>(Newton.interpolar(x3, y3, doubleArrayOf(0.5, 1.5)))
        assertTrue(p.salidas().first().valor is Valor.Vector) // p en los puntos pedidos
    }

    @Test
    fun `un polinomio enorme no tiene expresion y lo explica`() {
        val n = 400
        val xs = DoubleArray(n) { cos(Math.PI * (it + 0.5) / n) } // Chebyshev: el polinomio está bien, la expresión no cabe
        val r = exito<ResultadoInterpolacion>(LagrangeBaricentrico.interpolar(xs, DoubleArray(n) { abs(xs[it]) }))
        assertNull(r.interpolante.expresion())
        assertNotNull(r.interpolante.motivoSinExpresion())
        assertCercano(0.5, r.interpolante.evaluar(0.5), tolRel = 1e-2) // |x| con 400 nodos de Chebyshev: error ~ 1/n
    }

    // ---------- coste lineal del spline ----------

    @Test
    fun `el spline es O(n) en tiempo con 1e5 puntos`() {
        fun tiempo(n: Int): Long {
            val xs = DoubleArray(n) { it.toDouble() + 0.3 * sin(it.toDouble()) }
            val ys = DoubleArray(n) { sin(xs[it] * 0.01) }
            var mejor = Long.MAX_VALUE
            repeat(3) {
                val t0 = System.nanoTime()
                val r = SplineNatural.interpolar(xs, ys)
                val t = System.nanoTime() - t0
                assertTrue(r is Resultado.Exito<*>)
                mejor = minOf(mejor, t)
            }
            return mejor
        }
        tiempo(20_000) // calentamiento
        val t1 = tiempo(100_000)
        val t4 = tiempo(400_000)
        assertTrue(t1 < 500_000_000L, "10⁵ puntos tardan ${t1 / 1e6} ms")
        // O(n²) daría ×16; O(n) da ≈ ×4 (margen para la caché y el recolector)
        assertTrue(t4 < 10 * t1, "×4 puntos tardan ×${t4.toDouble() / t1}")
        assertFalse(t1 == 0L)
    }

    // ---------- gráfica ----------

    @Test
    fun `la grafica tiene la curva, los datos y los puntos evaluados, y no se aplasta con Runge`() {
        val r = exito<ResultadoInterpolacion>(Newton.interpolar(x3, y3, doubleArrayOf(1.5)))
        val e = es.rafael.calcnumerica.core.plot.GraficosInterp.interpolante(r.interpolante, x3, y3, r.puntos, r.valores)!!
        assertEquals(3, e.primitivas.size)
        assertNull(e.ejeY.min)
        val n = 21
        val xs = DoubleArray(n) { -1.0 + 2.0 * it / (n - 1) }
        val ys = DoubleArray(n) { 1 / (1 + 25 * xs[it] * xs[it]) }
        val runge = exito<ResultadoInterpolacion>(Newton.interpolar(xs, ys))
        val g = es.rafael.calcnumerica.core.plot.GraficosInterp.interpolante(runge.interpolante, xs, ys, DoubleArray(0), DoubleArray(0))!!
        assertEquals(2, g.primitivas.size)
        assertTrue(g.ejeY.max!! < 3.0, "ventana ${g.ejeY}") // el polinomio llega a ~60 cerca de los extremos; la ventana sigue a los datos
    }
}
