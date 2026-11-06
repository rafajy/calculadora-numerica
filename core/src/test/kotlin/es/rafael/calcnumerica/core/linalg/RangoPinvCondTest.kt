package es.rafael.calcnumerica.core.linalg

import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Rng
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.testutil.CasosDeEscala
import es.rafael.calcnumerica.core.testutil.ReferenciasMatrices
import kotlin.math.abs
import kotlin.math.max
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class RangoPinvCondTest {
    private fun rango(a: Valor.Matriz) = (assertIs<Resultado.Exito<ResultadoRango>>(Rango.de(a))).valor.rango
    private fun pinv(a: Valor.Matriz, tol: Double? = null) = (assertIs<Resultado.Exito<ResultadoPseudoinversa>>(Pseudoinversa.de(a, tol))).valor
    private fun cond(a: Valor.Matriz, t: TipoNorma) = (assertIs<Resultado.Exito<ResultadoCondicion>>(Condicion.de(a, t))).valor.valor

    // ---------- rango ----------

    @Test
    fun `el rango de matrices conocidas`() {
        assertEquals(2, rango(m(listOf(1.0, 2.0), listOf(3.0, 4.0))))
        assertEquals(1, rango(m(listOf(1.0, 2.0), listOf(2.0, 4.0))))
        assertEquals(2, rango(m(listOf(1.0, 2.0), listOf(3.0, 4.0), listOf(5.0, 6.0)))) // 3×2
        assertEquals(2, rango(m(listOf(1.0, 2.0, 3.0), listOf(4.0, 5.0, 6.0), listOf(7.0, 8.0, 9.0)))) // la clásica singular de enteros
        assertEquals(0, rango(Valor.Matriz(3, 3, DoubleArray(9))))
        assertEquals(1, rango(m(listOf(5.0))))
        assertEquals(5, rango(Generadores.hilbert(5)))
        assertEquals(3, rango(deArray(ReferenciasMatrices.ENTRADAS_SINGULARES.getValue("rango2"))))
    }

    @Test
    fun `el rango de 1e-8 por A y de 1e8 por A es el de A`() {
        val deficientes = listOf(
            deArray(ReferenciasMatrices.ENTRADAS_SINGULARES.getValue("rango2")),
            m(listOf(1.0, 2.0, 3.0), listOf(4.0, 5.0, 6.0), listOf(7.0, 8.0, 9.0)),
            Generadores.hilbert(5),
        )
        for (a in deficientes) {
            val r = rango(a)
            CasosDeEscala.paraCadaEscala { s -> assertEquals(r, rango(Valor.Matriz(a.filas, a.columnas, a.aArray().map { it * s }.toDoubleArray()))) }
        }
    }

    @Test
    fun `una matriz de rango 3 construida como producto se detecta y Hilbert 12 es numericamente deficiente`() {
        val b = Generadores.aleatoria(8, 3, 11L)
        val c = Generadores.aleatoria(3, 8, 12L)
        assertEquals(3, rango(deArray(mult(b, c))))
        assertTrue(rango(Generadores.hilbert(12)) < 12, "σ₁₂(H₁₂) ≈ 1e-17 < máx(m,n)·ε·σ₁")
        // la tolerancia se puede dar
        assertEquals(1, (assertIs<Resultado.Exito<ResultadoRango>>(Rango.de(m(listOf(10.0, 0.0), listOf(0.0, 1e-3)), 1e-2))).valor.rango)
        assertIs<ErrorNumerico.ParametroInvalido>(assertIs<Resultado.Fallo>(Rango.de(m(listOf(1.0)), -1.0)).error)
    }

    // ---------- pseudoinversa ----------

    private fun comprobarPenrose(a: Valor.Matriz, p: Valor.Matriz, etiqueta: String) {
        val am = a
        val ap = mult(am, p)
        val apa = mult(deArray(ap), am)
        val pap = mult(p, deArray(mult(am, p)))
        val escala = max(normaInfDe(Array(a.filas) { i -> DoubleArray(a.columnas) { a[i, it] } }), 1e-300)
        val tol = 1e-10 * escala * max(1.0, normaInfDe(Array(p.filas) { i -> DoubleArray(p.columnas) { p[i, it] } }) * escala)
        for (i in 0 until a.filas) for (j in 0 until a.columnas) assertEquals(a[i, j], apa[i][j], tol, "$etiqueta: A·A⁺·A = A")
        for (i in 0 until p.filas) for (j in 0 until p.columnas) assertEquals(p[i, j], pap[i][j], tol, "$etiqueta: A⁺·A·A⁺ = A⁺")
        for (i in ap.indices) for (j in ap.indices) assertEquals(ap[i][j], ap[j][i], 1e-12 * max(1.0, abs(ap[i][j])), "$etiqueta: (A·A⁺)ᵀ = A·A⁺")
        val pa = mult(p, am)
        for (i in pa.indices) for (j in pa.indices) assertEquals(pa[i][j], pa[j][i], 1e-12 * max(1.0, abs(pa[i][j])), "$etiqueta: (A⁺·A)ᵀ = A⁺·A")
    }

    @Test
    fun `las cuatro condiciones de Moore-Penrose en altas, anchas, cuadradas y deficientes`() {
        val azar = Rng(1234L)
        repeat(40) { caso ->
            val m = 2 + azar.siguienteInt(10)
            val n = 2 + azar.siguienteInt(10)
            val a = Generadores.aleatoria(m, n, azar.siguienteLong(), -3.0, 3.0)
            comprobarPenrose(a, pinv(a).pinv, "caso $caso (${m}×$n)")
        }
        val def = deArray(mult(Generadores.aleatoria(6, 2, 5L), Generadores.aleatoria(2, 5, 6L)))
        val r = pinv(def)
        assertEquals(2, r.rango)
        comprobarPenrose(def, r.pinv, "deficiente 6×5 de rango 2")
    }

    @Test
    fun `la pseudoinversa de una cuadrada invertible es la inversa y la de A de rango 1 es A entre la suma de cuadrados`() {
        val a = m(listOf(1.0, 2.0), listOf(3.0, 4.0))
        val p = pinv(a).pinv
        val inv = (LU.inversa(a) as Resultado.Exito).valor.inversa
        for (i in 0..1) for (j in 0..1) assertEquals(inv[i, j], p[i, j], 1e-13)
        // A = v·vᵀ con v = (1, 2): A⁺ = A/‖A‖_F² = A/25
        val r1 = pinv(m(listOf(1.0, 2.0), listOf(2.0, 4.0))).pinv
        assertEquals(0.04, r1[0, 0], 1e-15); assertEquals(0.08, r1[0, 1], 1e-15); assertEquals(0.16, r1[1, 1], 1e-15)
        val cero = pinv(Valor.Matriz(2, 3, DoubleArray(6)))
        assertEquals(0, cero.rango)
        assertEquals(3, cero.pinv.filas); assertEquals(2, cero.pinv.columnas)
        assertTrue(cero.pinv.aArray().all { it == 0.0 })
    }

    @Test
    fun `la pseudoinversa de una alta da la solucion de minimos cuadrados`() {
        // ajuste de la recta y = a + b·x a (0,1), (1,3), (2,4), (3,8): mínimos cuadrados con ecuaciones normales
        val a = m(listOf(1.0, 0.0), listOf(1.0, 1.0), listOf(1.0, 2.0), listOf(1.0, 3.0))
        val b = doubleArrayOf(1.0, 3.0, 4.0, 8.0)
        val p = pinv(a).pinv
        val x = DoubleArray(2) { i -> (0 until 4).sumOf { p[i, it] * b[it] } }
        // ecuaciones normales: AᵀA = [[4, 6], [6, 14]] y Aᵀb = [Σb, Σ x·b] = [16, 35]
        val ata = m(listOf(4.0, 6.0), listOf(6.0, 14.0))
        val atb = doubleArrayOf(16.0, 35.0)
        val sol = LU.resolver((LU.factorizar(ata) as Resultado.Exito).valor, atb)
        assertEquals(sol[0], x[0], 1e-13); assertEquals(sol[1], x[1], 1e-13)
        assertTrue((Pseudoinversa.de(a) as Resultado.Exito).comprobacion!!.superada)
    }

    // ---------- condición ----------

    @Test
    fun `el numero de condicion de Hilbert de orden 5 es 4,766e5 (mpmath)`() {
        assertEquals(ReferenciasMatrices.COND2_HILBERT5, cond(Generadores.hilbert(5), TipoNorma.DOS), 1e-9 * ReferenciasMatrices.COND2_HILBERT5)
        assertEquals(476607.25, cond(Generadores.hilbert(5), TipoNorma.DOS), 0.01)
    }

    @Test
    fun `las condiciones 1, 2, infinito y Frobenius de 1 2 3 4`() {
        val a = m(listOf(1.0, 2.0), listOf(3.0, 4.0))
        assertEquals(14.933034373659268, cond(a, TipoNorma.DOS), 1e-12)
        assertEquals(21.0, cond(a, TipoNorma.UNO), 1e-12)
        assertEquals(21.0, cond(a, TipoNorma.INFINITO), 1e-12)
        assertEquals(15.0, cond(a, TipoNorma.FROBENIUS), 1e-12) // √30·√7,5 = 15
    }

    @Test
    fun `la condicion 2 de una rectangular existe y las demas piden cuadrada`() {
        val a = deArray(ReferenciasMatrices.ENTRADAS_SINGULARES.getValue("a5x3"))
        val s = ReferenciasMatrices.SINGULARES.getValue("a5x3")
        assertEquals(s[0] / s[2], cond(a, TipoNorma.DOS), 1e-12 * s[0] / s[2])
        assertIs<ErrorNumerico.ProblemaIncompatible>(assertIs<Resultado.Fallo>(Condicion.de(a, TipoNorma.UNO)).error)
    }

    @Test
    fun `una singular tiene condicion infinita y es un error tipado, y la condicion no depende de la escala`() {
        for (t in TipoNorma.entries) {
            val e = assertIs<ErrorNumerico.MatrizSingular>(assertIs<Resultado.Fallo>(Condicion.de(m(listOf(1.0, 2.0), listOf(2.0, 4.0)), t)).error)
            assertTrue("∞" in e.mensaje, e.mensaje)
        }
        val a = Generadores.hilbert(4)
        val base = cond(a, TipoNorma.DOS)
        CasosDeEscala.paraCadaEscala { s -> assertEquals(base, cond(Valor.Matriz(4, 4, a.aArray().map { it * s }.toDoubleArray()), TipoNorma.DOS), 1e-9 * base) }
        // una matriz mal condicionada avisa de las cifras perdidas
        val r = assertIs<Resultado.Exito<ResultadoCondicion>>(Condicion.de(Generadores.hilbert(10), TipoNorma.DOS))
        assertTrue(r.avisos.any { it.codigo == CodigoAviso.MATRIZ_MAL_CONDICIONADA })
        assertTrue(r.valor.valor > 1e13)
    }

    @Test
    fun `la condicion de una ortogonal es 1 y el aviso de condicion para jacobianos`() {
        val r = Valor.Matriz(2, 2, doubleArrayOf(0.6, -0.8, 0.8, 0.6))
        assertEquals(1.0, cond(r, TipoNorma.DOS), 1e-14)
        val aviso = Condicion.aviso(m(listOf(2.0, 0.0), listOf(0.0, 0.5)))!!
        assertTrue("κ₂ = 4" in aviso.mensaje, aviso.mensaje)
        assertEquals(CodigoAviso.JACOBIANO_SINGULAR, Condicion.aviso(m(listOf(1.0, 1.0), listOf(1.0, 1.0)))!!.codigo)
    }
}
