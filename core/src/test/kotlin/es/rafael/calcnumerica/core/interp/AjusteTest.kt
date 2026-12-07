package es.rafael.calcnumerica.core.interp

import es.rafael.calcnumerica.core.plataforma.toDouble
import java.lang.Math
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.expr.Analizado
import es.rafael.calcnumerica.core.expr.CompiladorReal
import es.rafael.calcnumerica.core.expr.Interprete
import es.rafael.calcnumerica.core.testutil.CasosDeEscala
import es.rafael.calcnumerica.core.testutil.ReferenciasRegresion
import es.rafael.calcnumerica.core.testutil.assertCercano
import java.math.BigDecimal
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.sqrt
import kotlin.math.tan
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AjusteTest {

    private fun exito(r: Resultado<ResultadoAjuste>): ResultadoAjuste {
        assertTrue(r is Resultado.Exito, "se esperaba éxito y fue $r")
        return r.valor
    }

    private fun bits(x: Double) = java.lang.Double.doubleToRawLongBits(x)

    // ---------- t de Student ----------

    @Test
    fun `los cuantiles de la t del plan`() {
        assertCercano(2.228138851986, DistribucionT.cuantil(0.975, 10.0), tolRel = 1e-12)
        assertCercano(4.032142983557, DistribucionT.cuantil(0.995, 5.0), tolRel = 1e-12)
    }

    @Test
    fun `cuantiles y distribucion de la t frente a mpmath`() {
        for ((nu, p, q) in ReferenciasRegresion.CUANTILES_T) {
            assertCercano(q, DistribucionT.cuantil(p, nu), tolRel = 1e-11, tolAbs = 1e-14, mensaje = "t($p, $nu)")
        }
        for ((nu, t, c) in ReferenciasRegresion.CDF_T) {
            assertCercano(c, DistribucionT.cdf(t, nu), tolRel = 1e-12, tolAbs = 1e-16, mensaje = "F($t; $nu)")
        }
    }

    @Test
    fun `las formas cerradas de la t con 1 y 2 grados de libertad`() {
        for (p in doubleArrayOf(0.01, 0.2, 0.5, 0.7, 0.99, 0.9999)) {
            assertCercano(tan(Math.PI * (p - 0.5)), DistribucionT.cuantil(p, 1.0), tolRel = 1e-11, tolAbs = 1e-14, mensaje = "Cauchy $p")
            assertCercano((2 * p - 1) / sqrt(2 * p * (1 - p)), DistribucionT.cuantil(p, 2.0), tolRel = 1e-11, tolAbs = 1e-14, mensaje = "ν=2 $p")
        }
    }

    // ---------- regresión polinómica por QR ----------

    @Test
    fun `recta por minimos cuadrados con errores estandar sigma y R2 de mpmath`() {
        val r = exito(RegresionPolinomica.ajustar(ReferenciasRegresion.RECTA_X, ReferenciasRegresion.RECTA_Y, 1))
        for (k in 0..1) {
            assertCercano(ReferenciasRegresion.RECTA_COEF[k], r.coeficientes[k], tolRel = 1e-12)
            assertCercano(ReferenciasRegresion.RECTA_SE[k], r.erroresEstandar!![k], tolRel = 1e-10)
        }
        assertCercano(ReferenciasRegresion.RECTA_SIGMA, r.sigma!!, tolRel = 1e-10)
        assertCercano(ReferenciasRegresion.RECTA_R2, r.r2!!, tolRel = 1e-12)
        assertEquals(8, r.gradosLibertad)
        // IC: coeficiente ± t(1 − α/2, n − p)·se
        for (nivel in doubleArrayOf(0.90, 0.95, 0.99)) {
            val t = DistribucionT.cuantil(0.5 + nivel / 2, 8.0)
            val (a, b) = r.intervalo(1, nivel)!!
            assertCercano(r.coeficientes[1] - t * r.erroresEstandar!![1], a, tolRel = 1e-13)
            assertCercano(r.coeficientes[1] + t * r.erroresEstandar!![1], b, tolRel = 1e-13)
        }
    }

    @Test
    fun `parabola por minimos cuadrados ponderados frente a mpmath`() {
        val r = exito(RegresionPolinomica.ajustar(ReferenciasRegresion.PARABOLA_POND_X, ReferenciasRegresion.PARABOLA_POND_Y, 2, ReferenciasRegresion.PARABOLA_POND_W))
        for (k in 0..2) {
            assertCercano(ReferenciasRegresion.PARABOLA_POND_COEF[k], r.coeficientes[k], tolRel = 1e-11)
            assertCercano(ReferenciasRegresion.PARABOLA_POND_SE[k], r.erroresEstandar!![k], tolRel = 1e-9)
        }
        assertCercano(ReferenciasRegresion.PARABOLA_POND_SIGMA, r.sigma!!, tolRel = 1e-10)
        assertCercano(ReferenciasRegresion.PARABOLA_POND_R2, r.r2!!, tolRel = 1e-12)
    }

    @Test
    fun `un peso 2 es lo mismo que repetir el punto`() {
        val x = doubleArrayOf(0.0, 1.0, 2.0, 3.0, 4.0)
        val y = doubleArrayOf(1.0, 2.5, 2.9, 4.4, 6.1)
        val conPeso = exito(RegresionPolinomica.ajustar(x, y, 2, doubleArrayOf(1.0, 2.0, 1.0, 1.0, 1.0)))
        val repetido = exito(RegresionPolinomica.ajustar(doubleArrayOf(0.0, 1.0, 1.0, 2.0, 3.0, 4.0), doubleArrayOf(1.0, 2.5, 2.5, 2.9, 4.4, 6.1), 2))
        for (k in 0..2) assertCercano(repetido.coeficientes[k], conPeso.coeficientes[k], tolRel = 1e-12)
        // un peso nulo quita el punto
        val sinElUltimo = exito(RegresionPolinomica.ajustar(x.copyOf(4), y.copyOf(4), 2))
        val pesoCero = exito(RegresionPolinomica.ajustar(x, y, 2, doubleArrayOf(1.0, 1.0, 1.0, 1.0, 0.0)))
        for (k in 0..2) assertCercano(sinElUltimo.coeficientes[k], pesoCero.coeficientes[k], tolRel = 1e-12)
        assertEquals(sinElUltimo.gradosLibertad, pesoCero.gradosLibertad)
    }

    /** Wampler1 y Wampler2 del NIST (StRD): y = Σ cₖxᵏ exacta, x = 0…20, grado 5; los certificados son los cₖ con error estándar 0. */
    private fun wampler(c: List<String>) {
        val x = DoubleArray(21) { it.toDouble() }
        val y = DoubleArray(21) { i -> c.indices.fold(BigDecimal.ZERO) { s, k -> s + BigDecimal(c[k]) * BigDecimal(i).pow(k) }.toDouble() }
        val r = exito(RegresionPolinomica.ajustar(x, y, 5))
        for (k in 0..5) assertCercano(c[k].toDouble(), r.coeficientes[k], tolRel = 1e-9, mensaje = "c$k")
        assertTrue(r.sigma!! <= 1e-9 * y.max(), "σ = ${r.sigma}")
        assertCercano(1.0, r.r2!!, tolRel = 1e-15)
    }

    @Test
    fun `Wampler1 y Wampler2 del NIST`() {
        wampler(List(6) { "1" })
        wampler(listOf("1", "0.1", "0.01", "0.001", "0.0001", "0.00001"))
    }

    @Test
    fun `abscisas 1990 a 2030 sin perdida por el reescalado`() {
        val x = DoubleArray(41) { 1990.0 + it }
        val f = { v: Double -> val t = v - 2000; 3 + 0.5 * t - 0.01 * t * t }
        val r = exito(RegresionPolinomica.ajustar(x, DoubleArray(41) { f(x[it]) }, 2, evaluarEn = doubleArrayOf(2015.0, 2031.5)))
        assertCercano(f(2015.0), r.valores[0], tolRel = 1e-13)
        assertCercano(f(2031.5), r.valores[1], tolRel = 1e-12)
        // en potencias de x: 3 + 0,5(x − 2000) − 0,01(x − 2000)² = −40997 + 40,5x − 0,01x²
        assertCercano(-40997.0, r.coeficientes[0], tolRel = 1e-9)
        assertCercano(40.5, r.coeficientes[1], tolRel = 1e-9)
        assertCercano(-0.01, r.coeficientes[2], tolRel = 1e-9)
        for (i in x.indices) assertEquals(0.0, r.residuos[i], 1e-11)
    }

    @Test
    fun `la regresion escala con x y con y`() {
        CasosDeEscala.paraCadaEscala { e ->
            val x = DoubleArray(10) { ReferenciasRegresion.RECTA_X[it] * e }
            val y = DoubleArray(10) { ReferenciasRegresion.RECTA_Y[it] * e }
            val r = exito(RegresionPolinomica.ajustar(x, y, 1))
            assertCercano(ReferenciasRegresion.RECTA_COEF[0] * e, r.coeficientes[0], tolRel = 1e-11)
            assertCercano(ReferenciasRegresion.RECTA_COEF[1], r.coeficientes[1], tolRel = 1e-11)
            assertCercano(ReferenciasRegresion.RECTA_SE[1], r.erroresEstandar!![1], tolRel = 1e-9)
            assertCercano(ReferenciasRegresion.RECTA_R2, r.r2!!, tolRel = 1e-12)
        }
    }

    @Test
    fun `sin grados de libertad no hay errores estandar y datos insuficientes son un error`() {
        val res = RegresionPolinomica.ajustar(doubleArrayOf(0.0, 1.0, 2.0), doubleArrayOf(1.0, 3.0, 7.0), 2)
        val r = exito(res)
        assertEquals(0, r.gradosLibertad)
        assertNull(r.erroresEstandar)
        assertNull(r.intervalo(0, 0.95))
        assertTrue((res as Resultado.Exito).avisos.any { it.mensaje.contains("grados de libertad") })
        fun error(res: Resultado<ResultadoAjuste>) = (res as Resultado.Fallo).error
        assertTrue(error(RegresionPolinomica.ajustar(doubleArrayOf(0.0, 0.0, 1.0), doubleArrayOf(1.0, 2.0, 3.0), 2)).mensaje.contains("distintas"))
        assertIs<ErrorNumerico.ParametroInvalido>(error(RegresionPolinomica.ajustar(doubleArrayOf(0.0, 1.0), doubleArrayOf(1.0, 2.0), -1)))
        assertIs<ErrorNumerico.ParametroInvalido>(error(RegresionPolinomica.ajustar(doubleArrayOf(0.0, 1.0), doubleArrayOf(1.0, 2.0), 1, doubleArrayOf(1.0, -1.0))))
        assertIs<ErrorNumerico.ParametroInvalido>(error(RegresionPolinomica.ajustar(doubleArrayOf(0.0, 1.0), doubleArrayOf(1.0, Double.NaN), 1)))
    }

    @Test
    fun `la tabla de coeficientes tiene los tres intervalos y la copia completa reproduce el ajuste bit a bit`() {
        val x = DoubleArray(41) { 1990.0 + it }
        val y = DoubleArray(41) { val t = x[it] - 2000; 3 + 0.5 * t - 0.01 * t * t + 0.3 * kotlin.math.sin(7.0 * it) }
        val r = exito(RegresionPolinomica.ajustar(x, y, 2))
        val tabla = r.tablaCoeficientes()
        assertEquals(3, tabla.numFilas)
        assertTrue(tabla.columnas.containsAll(listOf("IC 90 % inf", "IC 95 % sup", "IC 99 % inf")), tabla.columnas.toString())
        val texto = assertNotNull(r.modelo.expresion())
        val i = Interprete()
        assertNull(i.definir("q(x) = $texto"))
        val f = (CompiladorReal.compilar("q(t)", listOf("t"), i.contexto) as Analizado.Ok).valor
        for (k in 0..80) {
            val v = 1985.0 + k * 0.6
            assertEquals(bits(r.modelo.evaluar(v)), bits(f.evaluar(v)), "x = $v")
        }
        assertTrue(r.modelo.formulaLegible().single().startsWith("y(x) = "))
        assertTrue(r.salidas().any { it.valor is Valor.Tabla })
    }

    // ---------- IRLS ----------

    private val xr = DoubleArray(20) { it.toDouble() }
    private val yr = DoubleArray(20) { i -> 2 + 3 * xr[i] + 0.05 * kotlin.math.sin(5.0 * i) }.also { it[3] += 30.0; it[11] -= 25.0; it[17] += 40.0 }

    @Test
    fun `IRLS con valores atipicos queda mas cerca de la recta verdadera que MCO`() {
        val mco = exito(RegresionPolinomica.ajustar(xr, yr, 1))
        val dMco = hypot(mco.coeficientes[0] - 2, mco.coeficientes[1] - 3)
        for (perdida in Perdida.entries) {
            val r = exito(RegresionRobusta.ajustar(xr, yr, 1, perdida))
            val d = hypot(r.coeficientes[0] - 2, r.coeficientes[1] - 3)
            assertTrue(d < dMco / 5 && d < 0.2, "$perdida: robusta a $d, MCO a $dMco")
            val w = assertNotNull(r.pesosFinales)
            for (k in intArrayOf(3, 11, 17)) assertTrue(w[k] < 0.2, "$perdida: peso del atípico $k = ${w[k]}")
            assertTrue(w[0] > 0.9)
            assertTrue(r.iteraciones in 1..100)
        }
    }

    @Test
    fun `sin atipicos IRLS da casi lo mismo que MCO`() {
        val y = DoubleArray(20) { i -> 2 + 3 * xr[i] + 0.05 * kotlin.math.sin(5.0 * i) }
        val mco = exito(RegresionPolinomica.ajustar(xr, y, 1))
        for (perdida in Perdida.entries) {
            val r = exito(RegresionRobusta.ajustar(xr, y, 1, perdida))
            for (k in 0..1) assertEquals(mco.coeficientes[k], r.coeficientes[k], 0.02)
        }
    }

    @Test
    fun `IRLS escala con y`() {
        CasosDeEscala.paraCadaEscala { e ->
            val r = exito(RegresionRobusta.ajustar(xr, DoubleArray(20) { yr[it] * e }, 1, Perdida.HUBER))
            val base = exito(RegresionRobusta.ajustar(xr, yr, 1, Perdida.HUBER))
            assertCercano(base.coeficientes[1] * e, r.coeficientes[1], tolRel = 1e-8)
        }
    }

    // ---------- Levenberg-Marquardt ----------

    private fun modelo(fuente: String, parametros: List<String>): ModeloParametrico {
        val f = (CompiladorReal.compilar(fuente, listOf("x") + parametros) as Analizado.Ok).valor
        return ModeloParametrico { x, p -> f.evaluar(doubleArrayOf(x) + p) }
    }

    private fun lm(fuente: String, nombres: List<String>, p0: DoubleArray, x: DoubleArray, y: DoubleArray, puntos: DoubleArray = DoubleArray(0)) =
        AjusteNoLineal.ajustar(fuente, modelo(fuente, nombres), nombres, p0, x, y, evaluarEn = puntos)

    @Test
    fun `y = 2e^(0,5x) sin ruido da (2, 0,5)`() {
        val x = DoubleArray(11) { it * 0.5 }
        val y = DoubleArray(11) { 2 * exp(0.5 * x[it]) }
        val r = exito(lm("a*exp(b*x)", listOf("a", "b"), doubleArrayOf(1.0, 0.1), x, y, doubleArrayOf(6.0)))
        assertCercano(2.0, r.coeficientes[0], tolRel = 1e-10)
        assertCercano(0.5, r.coeficientes[1], tolRel = 1e-10)
        assertCercano(2 * exp(3.0), r.valores[0], tolRel = 1e-9)
        assertTrue(r.sigma!! < 1e-10)
    }

    @Test
    fun `Misra1a del NIST desde los dos arranques certificados`() {
        for (p0 in listOf(doubleArrayOf(500.0, 1e-4), doubleArrayOf(250.0, 5e-4))) {
            val r = exito(lm("b1*(1-exp(-b2*x))", listOf("b1", "b2"), p0, ReferenciasRegresion.MISRA1A_X, ReferenciasRegresion.MISRA1A_Y))
            for (k in 0..1) {
                assertCercano(ReferenciasRegresion.MISRA1A_P[k], r.coeficientes[k], tolRel = 1e-8, mensaje = "b${k + 1}")
                assertCercano(ReferenciasRegresion.MISRA1A_SE[k], r.erroresEstandar!![k], tolRel = 1e-6, mensaje = "se b${k + 1}")
            }
            assertCercano(ReferenciasRegresion.MISRA1A_SIGMA, r.sigma!!, tolRel = 1e-8)
            assertEquals(12, r.gradosLibertad)
        }
    }

    @Test
    fun `exponencial con ruido frente a mpmath y su copia completa`() {
        val r = exito(lm("a*exp(b*x)", listOf("a", "b"), doubleArrayOf(1.0, 1.0), ReferenciasRegresion.EXPONENCIAL_X, ReferenciasRegresion.EXPONENCIAL_Y))
        for (k in 0..1) {
            assertCercano(ReferenciasRegresion.EXPONENCIAL_P[k], r.coeficientes[k], tolRel = 1e-9)
            assertCercano(ReferenciasRegresion.EXPONENCIAL_SE[k], r.erroresEstandar!![k], tolRel = 1e-6)
        }
        assertCercano(ReferenciasRegresion.EXPONENCIAL_SIGMA, r.sigma!!, tolRel = 1e-9)
        val texto = assertNotNull(r.modelo.expresion())
        val i = Interprete()
        assertNull(i.definir("g(x) = $texto"))
        val f = (CompiladorReal.compilar("g(t)", listOf("t"), i.contexto) as Analizado.Ok).valor
        for (k in 0..50) { val v = k * 0.1; assertEquals(bits(r.modelo.evaluar(v)), bits(f.evaluar(v)), "x = $v") }
        assertEquals(listOf("y(x) = 1,99572*exp(0,500892*x)"), r.modelo.formulaLegible({ FormulaLegible.corto(it).replace('.', ',') }))
    }

    @Test
    fun `LM escala con y y con los parametros`() {
        val x = DoubleArray(11) { it * 0.5 }
        CasosDeEscala.paraCadaEscala { e ->
            val y = DoubleArray(11) { ReferenciasRegresion.EXPONENCIAL_Y[it] * e }
            val r = exito(lm("a*exp(b*x)", listOf("a", "b"), doubleArrayOf(e, 1.0), x, y))
            assertCercano(ReferenciasRegresion.EXPONENCIAL_P[0] * e, r.coeficientes[0], tolRel = 1e-8)
            assertCercano(ReferenciasRegresion.EXPONENCIAL_P[1], r.coeficientes[1], tolRel = 1e-8)
        }
    }

    @Test
    fun `parametros no identificables se avisan y sin convergencia es un fallo`() {
        val x = DoubleArray(8) { it.toDouble() }
        val y = DoubleArray(8) { 6.0 * x[it] + 1 }
        val r = AjusteNoLineal.ajustar("a*b*x+c", modelo("a*b*x+c", listOf("a", "b", "c")), listOf("a", "b", "c"), doubleArrayOf(1.0, 1.0, 0.0), x, y)
        val e = assertIs<Resultado.Exito<ResultadoAjuste>>(r)
        assertNull(e.valor.erroresEstandar)
        assertTrue(e.avisos.any { it.mensaje.contains("identific") }, e.avisos.toString())
        assertEquals(6.0, e.valor.modelo.evaluar(1.0) - 1.0, 1e-8)
        val f = AjusteNoLineal.ajustar("a*exp(b*x)", modelo("a*exp(b*x)", listOf("a", "b")), listOf("a", "b"), doubleArrayOf(1.0, 0.1), x, DoubleArray(8) { exp(x[it]) }, opciones = OpcionesAjuste(maxIteraciones = 2))
        assertIs<ErrorNumerico.NoConverge>((f as Resultado.Fallo).error)
        val g = AjusteNoLineal.ajustar("sqrt(a-x)", modelo("sqrt(a-x)", listOf("a")), listOf("a"), doubleArrayOf(1.0), x, y)
        assertIs<ErrorNumerico.FuncionNoDefinida>((g as Resultado.Fallo).error)
    }
}
