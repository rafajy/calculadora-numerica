package es.rafael.calcnumerica.core.bio

import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.testutil.CasosDeEscala
import es.rafael.calcnumerica.core.testutil.ReferenciasFase26
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * Fase 26B (PB02): matrices de Leslie. Validación del fichero: L = [[1, 2], [0,5, 0]] da λ = (1 + √5)/2; las elasticidades suman 1; la
 * proyección converge a la estructura estable a la velocidad |λ₂/λ₁|. Más: dos matrices (4 edades y 3 estados con permanencia) contra mpmath,
 * la escala de las fecundidades, la imprimitiva, la reducible, la que se extingue y los errores de entrada.
 */
class LeslieTest {
    private fun exito(r: Resultado<ModeloLeslie>) = assertIs<Resultado.Exito<ModeloLeslie>>(r, r.toString())
    private fun error(r: Resultado<*>): ErrorNumerico = assertIs<Resultado.Fallo>(r, r.toString()).error

    private fun matriz(f: DoubleArray, s: DoubleArray) = (Leslie.matriz(f, s) as Resultado.Exito).valor

    @Test
    fun `la de dos clases del fichero da la razon aurea`() {
        val l = matriz(doubleArrayOf(1.0, 2.0), doubleArrayOf(0.5))
        val r = exito(Leslie.analizar(l, doubleArrayOf(10.0, 0.0), 60))
        val m = r.valor
        assertEquals((1 + sqrt(5.0)) / 2, m.lambda, 1e-15)
        assertEquals((sqrt(5.0) - 1) / 2, m.modulo2, 1e-15)
        assertEquals(ln((1 + sqrt(5.0)) / 2), m.tasaIntrinseca, 1e-15)
        // estructura estable: w₂/w₁ = s/λ; valor reproductivo: v₂ = f₂/λ (con v₁ = 1)
        assertEquals(0.5 / m.lambda, m.estable[1] / m.estable[0], 1e-14)
        assertEquals(1.0, m.estable.sum(), 1e-15)
        assertEquals(1.0, m.reproductivo[0], 0.0)
        assertEquals(2 / m.lambda, m.reproductivo[1], 1e-14)
        assertEquals(1.0, m.elasticidades.aArray().sum(), 1e-14)
        assertTrue(r.comprobacion!!.superada)
        assertEquals(MetodoId.BIO_LESLIE, r.metodo)
    }

    @Test
    fun `la distancia a la estructura estable decrece como el cociente de los modulos`() {
        val l = matriz(doubleArrayOf(1.0, 2.0), doubleArrayOf(0.5))
        val m = exito(Leslie.analizar(l, doubleArrayOf(10.0, 0.0), 40)).valor
        val q = m.modulo2 / m.lambda
        // dₖ₊₁/dₖ → |λ₂|/λ₁ (en 2×2 la componente de λ₂ es la única que queda: el cociente es exacto salvo redondeo)
        // (la normalización por el total no es lineal: el cociente tiende a q con un error que decrece como qᵏ)
        for (k in 12 until 22) assertEquals(q, m.distancias[k + 1] / m.distancias[k], 1e-5, "generación $k")
        // y la población crece como λⁿ
        assertEquals(m.lambda, m.totales[40] / m.totales[39], 1e-12)
        assertTrue(m.distancias[40] < 1e-7)
    }

    @Test
    fun `cuatro edades y tres estados frente a mpmath`() {
        for ((datos, n, lam, mod2, w, v, e) in listOf(
            Septeto(ReferenciasFase26.LESLIE_EDADES4, ReferenciasFase26.LESLIE_EDADES4_N, ReferenciasFase26.LESLIE_EDADES4_LAMBDA, ReferenciasFase26.LESLIE_EDADES4_MODULO2, ReferenciasFase26.LESLIE_EDADES4_W, ReferenciasFase26.LESLIE_EDADES4_V, ReferenciasFase26.LESLIE_EDADES4_E),
            Septeto(ReferenciasFase26.LESLIE_ESTADOS3, ReferenciasFase26.LESLIE_ESTADOS3_N, ReferenciasFase26.LESLIE_ESTADOS3_LAMBDA, ReferenciasFase26.LESLIE_ESTADOS3_MODULO2, ReferenciasFase26.LESLIE_ESTADOS3_W, ReferenciasFase26.LESLIE_ESTADOS3_V, ReferenciasFase26.LESLIE_ESTADOS3_E),
        )) {
            val r = exito(Leslie.analizar(Valor.Matriz(n, n, datos), DoubleArray(n) { 1.0 }, 100))
            val m = r.valor
            assertEquals(lam, m.lambda, 1e-14 * lam)
            assertEquals(mod2, m.modulo2, 1e-12)
            for (i in 0 until n) {
                assertEquals(w[i], m.estable[i], 1e-14, "w$i")
                assertEquals(v[i], m.reproductivo[i], 1e-13 * abs(v[i]), "v$i")
            }
            val el = m.elasticidades.aArray()
            for (k in el.indices) assertEquals(e[k], el[k], 1e-14, "e$k")
            assertTrue(r.comprobacion!!.superada, r.comprobacion.toString())
        }
        // la que decrece tiene λ < 1
        assertTrue(ReferenciasFase26.LESLIE_ESTADOS3_LAMBDA < 1)
    }

    private data class Septeto(val a: DoubleArray, val n: Int, val lam: Double, val m2: Double, val w: DoubleArray, val v: DoubleArray, val e: DoubleArray)

    @Test
    fun `c por L da c por lambda con la misma estructura y la poblacion escala`() {
        val base = Valor.Matriz(4, 4, ReferenciasFase26.LESLIE_EDADES4)
        val m0 = exito(Leslie.analizar(base, doubleArrayOf(1.0, 2.0, 0.0, 0.0), 20)).valor
        CasosDeEscala.paraCadaEscala { c ->
            val l = Valor.Matriz(4, 4, DoubleArray(16) { ReferenciasFase26.LESLIE_EDADES4[it] * c })
            val r = exito(Leslie.analizar(l, doubleArrayOf(1.0 * c, 2.0 * c, 0.0, 0.0), 20))
            val m = r.valor
            assertEquals(ReferenciasFase26.LESLIE_EDADES4_LAMBDA * c, m.lambda, 1e-14 * m.lambda)
            for (i in 0 until 4) assertEquals(m0.estable[i], m.estable[i], 1e-14)
            val e0 = m0.elasticidades.aArray()
            val e = m.elasticidades.aArray()
            for (k in e.indices) assertEquals(e0[k], e[k], 1e-14)
            assertTrue(r.comprobacion!!.superada)
        }
    }

    @Test
    fun `fecundidades diminutas dan lambda a precision relativa por Euler-Lotka`() {
        // casi nilpotente: λ₁ ≈ 1e-4 con ‖L‖ ≈ 1; sin refinar, Schur lo da con error relativo 1e-9
        val f = doubleArrayOf(0.0, 1.5e-8, 2.0e-8, 1.0e-8)
        val s = doubleArrayOf(0.6, 0.8, 0.5)
        val m = exito(Leslie.analizar(matriz(f, s), doubleArrayOf(1.0, 0.0, 0.0, 0.0), 10)).valor
        var euler = 0.0
        var ell = 1.0
        for (i in 0 until 4) {
            euler += f[i] * ell / m.lambda.pow(i + 1)
            if (i < 3) ell *= s[i]
        }
        assertEquals(1.0, euler, 1e-12)
    }

    @Test
    fun `una imprimitiva avisa de que la estructura oscila`() {
        // solo se reproduce la última clase: λ₁ = (f·s₁·s₂)^(1/3) y λ₂, λ₃ con el mismo módulo
        val l = matriz(doubleArrayOf(0.0, 0.0, 8.0), doubleArrayOf(0.5, 0.5))
        val r = exito(Leslie.analizar(l, doubleArrayOf(1.0, 0.0, 0.0), 30))
        assertEquals(2.0.pow(1.0 / 3), r.valor.lambda, 1e-13)
        assertEquals(r.valor.lambda, r.valor.modulo2, 1e-12)
        assertTrue(r.avisos.any { "no es primitiva" in it.mensaje }, r.avisos.toString())
    }

    @Test
    fun `una clase posreproductiva da una reducible con aviso y valor reproductivo nulo`() {
        val l = matriz(doubleArrayOf(0.5, 1.2, 0.0), doubleArrayOf(0.7, 0.4))
        val r = exito(Leslie.analizar(l, doubleArrayOf(1.0, 1.0, 1.0), 10))
        assertEquals(0.0, r.valor.reproductivo[2], 1e-14)
        assertTrue(r.valor.estable[2] > 0)
        assertTrue(r.avisos.any { "reducible" in it.mensaje })
    }

    @Test
    fun `sin reproduccion se extingue y es un error tipado`() {
        val l = matriz(doubleArrayOf(0.0, 0.0), doubleArrayOf(0.9))
        assertIs<ErrorNumerico.ProblemaIncompatible>(error(Leslie.analizar(l, doubleArrayOf(1.0, 1.0), 5)))
    }

    @Test
    fun `una poblacion que desborda avisa sin dar infinitos`() {
        val l = matriz(doubleArrayOf(0.0, 1e6), doubleArrayOf(1.0))
        val r = exito(Leslie.analizar(l, doubleArrayOf(1.0, 1.0), 200))
        assertTrue(r.avisos.any { it.codigo == CodigoAviso.DESBORDAMIENTO })
        assertTrue(r.valor.totales.all { it.isFinite() })
    }

    @Test
    fun `errores de entrada`() {
        assertIs<ErrorNumerico.ParametroInvalido>(error(Leslie.matriz(doubleArrayOf(1.0, 2.0), doubleArrayOf(1.2))))
        assertIs<ErrorNumerico.ParametroInvalido>(error(Leslie.matriz(doubleArrayOf(1.0, -2.0), doubleArrayOf(0.5))))
        assertIs<ErrorNumerico.ParametroInvalido>(error(Leslie.matriz(doubleArrayOf(1.0, 2.0, 3.0), doubleArrayOf(0.5))))
        val l = matriz(doubleArrayOf(1.0, 2.0), doubleArrayOf(0.5))
        assertIs<ErrorNumerico.ParametroInvalido>(error(Leslie.analizar(Valor.Matriz(2, 2, doubleArrayOf(1.0, -1.0, 0.5, 0.0)), doubleArrayOf(1.0, 1.0), 5)))
        assertIs<ErrorNumerico.ParametroInvalido>(error(Leslie.analizar(l, doubleArrayOf(1.0), 5)))
        assertIs<ErrorNumerico.ParametroInvalido>(error(Leslie.analizar(l, doubleArrayOf(1.0, -1.0), 5)))
        assertIs<ErrorNumerico.ParametroInvalido>(error(Leslie.analizar(l, doubleArrayOf(1.0, 1.0), 0)))
        assertIs<ErrorNumerico.ParametroInvalido>(error(Leslie.analizar(Valor.Matriz(2, 3, DoubleArray(6)), doubleArrayOf(1.0, 1.0), 5)))
    }
}
