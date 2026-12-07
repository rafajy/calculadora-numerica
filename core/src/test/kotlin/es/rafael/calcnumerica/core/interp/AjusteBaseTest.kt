package es.rafael.calcnumerica.core.interp

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.expr.Analizado
import es.rafael.calcnumerica.core.expr.CompiladorReal
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.core.expr.Interprete
import es.rafael.calcnumerica.core.roots.FuncionEscalar
import es.rafael.calcnumerica.core.testutil.CasosDeEscala
import es.rafael.calcnumerica.core.testutil.ReferenciasRegresion
import es.rafael.calcnumerica.core.testutil.assertCercano
import java.math.BigDecimal
import kotlin.math.exp
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Fase 19M: ajuste lineal en los coeficientes con funciones base elegidas, y = a₁·φ₁(x) + … + aₘ·φₘ(x). */
class AjusteBaseTest {
    private fun bases(vararg textos: String): List<FuncionBase> = textos.map { t ->
        val f = (CompiladorReal.compilar(t, listOf("x"), Contexto()) as Analizado.Ok).valor
        FuncionBase(t, FuncionEscalar { v -> f.evaluar(doubleArrayOf(v)) })
    }

    private fun exito(r: Resultado<ResultadoAjuste>): Resultado.Exito<ResultadoAjuste> {
        assertIs<Resultado.Exito<ResultadoAjuste>>(r, "se esperaba éxito y fue $r")
        return r
    }

    private fun error(r: Resultado<ResultadoAjuste>): ErrorNumerico = assertIs<Resultado.Fallo>(r, "se esperaba un fallo y fue $r").error

    private fun bits(x: Double) = java.lang.Double.doubleToRawLongBits(x)

    @Test
    fun `datos sin ruido de 2 sin x + 0,5 e^x - 1 dan (2, 0,5, -1)`() {
        val x = DoubleArray(41) { it * 0.1 }
        val y = DoubleArray(41) { 2 * sin(x[it]) + 0.5 * exp(x[it]) - 1 }
        val r = exito(AjusteBase.ajustar(bases("sin(x)", "exp(x)", "1"), x, y, evaluarEn = doubleArrayOf(1.5)))
        val a = r.valor
        assertEquals(MetodoId.AJUSTE_BASES, r.metodo)
        assertCercano(2.0, a.coeficientes[0], tolRel = 1e-12, mensaje = "a1")
        assertCercano(0.5, a.coeficientes[1], tolRel = 1e-12, mensaje = "a2")
        assertCercano(-1.0, a.coeficientes[2], tolRel = 1e-12, mensaje = "a3")
        assertEquals(listOf("a1", "a2", "a3"), a.nombres)
        assertEquals(38, a.gradosLibertad)
        assertCercano(2 * sin(1.5) + 0.5 * exp(1.5) - 1, a.valores[0], tolRel = 1e-13)
        assertTrue(assertNotNull(r.comprobacion).superada, "${r.comprobacion}")
        assertEquals("y(x) = 2·sin(x) + 0.5·exp(x) − 1", a.modelo.formulaLegible().single())
        assertTrue(r.avisos.none { it.codigo == CodigoAviso.PRECISION_LIMITADA }, "${r.avisos}")
    }

    @Test
    fun `con las bases 1, x, x^2 da lo mismo que la regresion polinomica`() {
        val x = ReferenciasRegresion.PARABOLA_POND_X
        val y = ReferenciasRegresion.PARABOLA_POND_Y
        val w = ReferenciasRegresion.PARABOLA_POND_W
        val puntos = doubleArrayOf(0.5, 2.25)
        val pol = (RegresionPolinomica.ajustar(x, y, 2, w, puntos) as Resultado.Exito).valor
        val b = exito(AjusteBase.ajustar(bases("1", "x", "x^2"), x, y, w, evaluarEn = puntos)).valor
        for (k in 0..2) {
            assertCercano(pol.coeficientes[k], b.coeficientes[k], tolRel = 1e-11, mensaje = "a$k")
            assertCercano(ReferenciasRegresion.PARABOLA_POND_SE[k], assertNotNull(b.erroresEstandar)[k], tolRel = 1e-9, mensaje = "se$k")
        }
        assertCercano(ReferenciasRegresion.PARABOLA_POND_SIGMA, assertNotNull(b.sigma), tolRel = 1e-10)
        assertCercano(ReferenciasRegresion.PARABOLA_POND_R2, assertNotNull(b.r2), tolRel = 1e-12)
        for (k in puntos.indices) assertCercano(pol.valores[k], b.valores[k], tolRel = 1e-12)
        for (nivel in ResultadoAjuste.NIVELES) {
            val (p1, p2) = assertNotNull(pol.intervalo(1, nivel))
            val (b1, b2) = assertNotNull(b.intervalo(1, nivel))
            assertCercano(p1, b1, tolRel = 1e-9)
            assertCercano(p2, b2, tolRel = 1e-9)
        }
        // y la recta de mpmath con 1, x
        val recta = exito(AjusteBase.ajustar(bases("1", "x"), ReferenciasRegresion.RECTA_X, ReferenciasRegresion.RECTA_Y)).valor
        for (k in 0..1) {
            assertCercano(ReferenciasRegresion.RECTA_COEF[k], recta.coeficientes[k], tolRel = 1e-12)
            assertCercano(ReferenciasRegresion.RECTA_SE[k], assertNotNull(recta.erroresEstandar)[k], tolRel = 1e-10)
        }
    }

    @Test
    fun `Wampler1 del NIST con la base de potencias`() {
        val x = DoubleArray(21) { it.toDouble() }
        val y = DoubleArray(21) { i -> (0..5).fold(BigDecimal.ZERO) { s, k -> s + BigDecimal(i).pow(k) }.toDouble() }
        val r = exito(AjusteBase.ajustar(bases("1", "x", "x^2", "x^3", "x^4", "x^5"), x, y))
        for (k in 0..5) assertCercano(1.0, r.valor.coeficientes[k], tolRel = 1e-8, mensaje = "c$k")
        assertTrue(assertNotNull(r.valor.sigma) <= 1e-9 * y.max(), "σ = ${r.valor.sigma}")
        assertCercano(1.0, assertNotNull(r.valor.r2), tolRel = 1e-15)
    }

    @Test
    fun `bases dependientes en los datos dan un error que nombra la sobrante`() {
        val x = DoubleArray(15) { it * 0.3 }
        val y = DoubleArray(15) { 1 + x[it] }
        val e = error(AjusteBase.ajustar(bases("sin(x)^2", "cos(x)^2", "1"), x, y))
        assertIs<ErrorNumerico.MatrizSingular>(e)
        assertTrue("«1»" in e.mensaje && "sin(x)^2" in e.mensaje && "cos(x)^2" in e.mensaje, e.mensaje)
        // una base múltiplo de otra: se nombra solo la que sobra y de cuál depende
        val doble = error(AjusteBase.ajustar(bases("x", "exp(x)", "2*x"), x, y)).mensaje
        assertTrue("«2*x»" in doble && "(x)" in doble && "exp(x)" !in doble, doble)
        // una base nula en todos los datos
        val nula = error(AjusteBase.ajustar(bases("1", "x - x"), x, y)).mensaje
        assertTrue("«x - x»" in nula && "0" in nula, nula)
    }

    @Test
    fun `limite honrado - una base que en los datos es solo redondeo no se detecta pero su error estandar lo delata`() {
        // sin(pi*x) en x enteros vale ≈ 1e-16·x: no es 0 exacto, así que no es «nula»; su coeficiente sale enorme y su error estándar también
        val x = DoubleArray(12) { it.toDouble() }
        val y = DoubleArray(12) { 1 + 0.01 * sin(3.0 * it) }
        val r = exito(AjusteBase.ajustar(bases("1", "sin(pi*x)"), x, y)).valor
        val se = assertNotNull(r.erroresEstandar)
        assertTrue(kotlin.math.abs(r.coeficientes[1]) > 1e10, "a2 = ${r.coeficientes[1]}")
        assertTrue(se[1] > 0.1 * kotlin.math.abs(r.coeficientes[1]), "a2 = ${r.coeficientes[1]} ± ${se[1]}")
    }

    @Test
    fun `matriz de diseno mal condicionada da un aviso con su numero de condicion`() {
        val x = DoubleArray(21) { it * 0.05 }
        val y = DoubleArray(21) { 1 + 2 * x[it] }
        val r = exito(AjusteBase.ajustar(bases("1", "x", "x + 1e-9*x^2"), x, y))
        val aviso = r.avisos.single { it.codigo == CodigoAviso.PRECISION_LIMITADA }
        assertTrue("condición" in aviso.mensaje, aviso.mensaje)
    }

    @Test
    fun `escala de los datos 1e-8 y 1e8`() {
        CasosDeEscala.paraCadaEscala { e ->
            val t = DoubleArray(25) { it * 0.2 }
            val x = DoubleArray(25) { t[it] * e }
            val y = DoubleArray(25) { e * (1 + 2 * t[it] + 0.5 * exp(t[it])) + 0.01 * e * sin(7.0 * it) }
            val sinRuido = DoubleArray(25) { e * (1 + 2 * t[it] + 0.5 * exp(t[it])) }
            val r = exito(AjusteBase.ajustar(bases("1", "x", "exp(x/$e)"), x, sinRuido)).valor
            assertCercano(e, r.coeficientes[0], tolRel = 1e-11, mensaje = "a1 con escala $e")
            assertCercano(2.0, r.coeficientes[1], tolRel = 1e-11, mensaje = "a2 con escala $e")
            assertCercano(0.5 * e, r.coeficientes[2], tolRel = 1e-11, mensaje = "a3 con escala $e")
            // con ruido: el R² y los errores relativos no dependen de la escala
            val ruido = exito(AjusteBase.ajustar(bases("1", "x", "exp(x/$e)"), x, y)).valor
            val base = exito(AjusteBase.ajustar(bases("1", "x", "exp(x)"), t, DoubleArray(25) { y[it] / e })).valor
            assertCercano(assertNotNull(base.r2), assertNotNull(ruido.r2), tolRel = 1e-11)
            assertCercano(assertNotNull(base.erroresEstandar)[2] * e, assertNotNull(ruido.erroresEstandar)[2], tolRel = 1e-9)
        }
    }

    @Test
    fun `robusta con 1 y x da lo mismo que la regresion robusta de grado 1`() {
        val x = DoubleArray(20) { it.toDouble() }
        val y = DoubleArray(20) { i -> 2 + 3 * x[i] + 0.05 * sin(5.0 * i) }.also { it[3] += 30.0; it[11] -= 25.0; it[17] += 40.0 }
        for (perdida in Perdida.entries) {
            val pol = (RegresionRobusta.ajustar(x, y, 1, perdida) as Resultado.Exito).valor
            val r = exito(AjusteBase.ajustar(bases("1", "x"), x, y, perdida = perdida))
            for (k in 0..1) assertCercano(pol.coeficientes[k], r.valor.coeficientes[k], tolRel = 1e-8, mensaje = "$perdida a$k")
            assertNotNull(r.valor.pesosFinales)
            assertTrue(r.avisos.any { "atípicos" in it.mensaje }, "${r.avisos}")
            assertTrue(r.iteraciones > 1)
        }
    }

    @Test
    fun `entradas invalidas y bases no definidas se explican`() {
        val x = doubleArrayOf(-1.0, 0.0, 1.0, 2.0)
        val y = doubleArrayOf(1.0, 2.0, 3.0, 4.0)
        assertIs<ErrorNumerico.ParametroInvalido>(error(AjusteBase.ajustar(emptyList(), x, y)))
        assertTrue("puntos" in error(AjusteBase.ajustar(bases("1", "x", "x^2", "x^3", "x^4"), x, y)).mensaje)
        val raiz = error(AjusteBase.ajustar(bases("1", "sqrt(x)"), x, y))
        assertIs<ErrorNumerico.FuncionNoDefinida>(raiz)
        assertTrue("sqrt(x)" in raiz.mensaje, raiz.mensaje)
        val enPunto = error(AjusteBase.ajustar(bases("1", "sqrt(x + 1)"), x, y, evaluarEn = doubleArrayOf(-3.0)))
        assertIs<ErrorNumerico.FuncionNoDefinida>(enPunto)
        assertTrue("sqrt(x + 1)" in enPunto.mensaje, enPunto.mensaje)
        assertIs<ErrorNumerico.ParametroInvalido>(error(AjusteBase.ajustar(bases("1"), x, y, doubleArrayOf(1.0, 1.0, -1.0, 1.0))))
        // extrapolar se avisa
        val r = exito(AjusteBase.ajustar(bases("1", "x"), x, y, evaluarEn = doubleArrayOf(5.0)))
        assertTrue(r.avisos.any { "extrapolación" in it.mensaje })
    }

    @Test
    fun `la copia completa reproduce el ajuste bit a bit y la formula se lee`() {
        val x = DoubleArray(30) { it * 0.2 }
        val y = DoubleArray(30) { 1.3 * sin(x[it]) - 0.7 * (x[it] + 1) + 0.1 * sin(13.0 * it) }
        val r = exito(AjusteBase.ajustar(bases("sin(x)", "x+1", "-x^2", "1"), x, y)).valor
        val m = assertIs<CombinacionBases>(r.modelo)
        assertEquals(listOf("sin(x)", "x+1", "-x^2", "1"), m.textos)
        val formula = m.formulaLegible().single()
        assertTrue("·(x+1)" in formula && "·(-x^2)" in formula && "·sin(x)" in formula, formula)
        val texto = assertNotNull(m.expresion())
        val i = Interprete()
        assertNull(i.definir("q(x) = $texto"))
        val f = (CompiladorReal.compilar("q(t)", listOf("t"), i.contexto) as Analizado.Ok).valor
        for (k in 0..60) {
            val v = -1.0 + k * 0.13
            assertEquals(bits(m.evaluar(v)), bits(f.evaluar(v)), "x = $v")
        }
        assertEquals(texto, m.copiaCompleta())
        assertTrue(r.salidas().any { it.nombre.startsWith("parámetros (a1, a2, a3, a4)") })
    }
}
