package es.rafael.calcnumerica.core.linalg

import java.lang.Math
import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Rng
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.testutil.CasosDeEscala
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** «Álgebra +» (SPEC §9): espacios fundamentales, proyección, mínimos cuadrados de norma mínima, perturbación, comparación y estadísticas. */
class AlgebraMasTest {
    private fun <V : es.rafael.calcnumerica.core.common.ConSalidas> exito(r: Resultado<V>): V = assertIs<Resultado.Exito<V>>(r, r.toString()).valor

    private fun productoCero(a: Valor.Matriz, x: Valor.Matriz): Double {
        val p = mult(a, x)
        return p.maxOfOrNull { f -> f.maxOfOrNull { abs(it) } ?: 0.0 } ?: 0.0
    }

    // ---------- espacios fundamentales ----------

    @Test
    fun `las dimensiones de los cuatro espacios de una 6 por 4 de rango completo y de una deficiente`() {
        val a = Generadores.aleatoria(6, 4, 1L)
        val e = exito(EspaciosFundamentales.de(a))
        assertEquals(4, e.rango)
        assertEquals(6, e.columna!!.filas); assertEquals(4, e.columna.columnas)
        assertEquals(2, e.nuloIzquierdo!!.columnas)
        assertEquals(4, e.fila!!.columnas)
        assertNull(e.nulo, "A de rango columna completo tiene Nul(A) = {0}")
        // deficiente de rango 2 (5×5 como producto de 5×2 por 2×5)
        val d = deArray(mult(Generadores.aleatoria(5, 2, 2L), Generadores.aleatoria(2, 5, 3L)))
        val ed = exito(EspaciosFundamentales.de(d))
        assertEquals(2, ed.rango)
        assertEquals(2, ed.columna!!.columnas); assertEquals(3, ed.nuloIzquierdo!!.columnas); assertEquals(2, ed.fila!!.columnas); assertEquals(3, ed.nulo!!.columnas)
    }

    @Test
    fun `A por Nul de A es cero, A traspuesta por Nul de A traspuesta es cero y los espacios son ortogonales entre si`() {
        val azar = Rng(5150L)
        repeat(40) { caso ->
            val m = 2 + azar.siguienteInt(9)
            val n = 2 + azar.siguienteInt(9)
            val r = 1 + azar.siguienteInt(minOf(m, n))
            val a = deArray(mult(Generadores.aleatoria(m, r, azar.siguienteLong()), Generadores.aleatoria(r, n, azar.siguienteLong())))
            val e = exito(EspaciosFundamentales.de(a))
            assertEquals(r, e.rango, "caso $caso (${m}×$n, rango $r)")
            val tol = 1e-13 * max(m, n)
            e.nulo?.let { assertTrue(productoCero(a, it) <= tol, "caso $caso: ‖A·Nul(A)‖") }
            e.nuloIzquierdo?.let { assertTrue(productoCero(transpuesta(a), it) <= tol, "caso $caso: ‖Aᵀ·Nul(Aᵀ)‖") }
            // Col(A) ⟂ Nul(Aᵀ) y Fil(A) ⟂ Nul(A)
            if (e.columna != null && e.nuloIzquierdo != null) assertTrue(productoCero(transpuesta(e.columna), e.nuloIzquierdo) <= 1e-13)
            if (e.fila != null && e.nulo != null) assertTrue(productoCero(transpuesta(e.fila), e.nulo) <= 1e-13)
            assertEquals(m, (e.columna?.columnas ?: 0) + (e.nuloIzquierdo?.columnas ?: 0))
            assertEquals(n, (e.fila?.columnas ?: 0) + (e.nulo?.columnas ?: 0), "rango-nulidad")
        }
    }

    @Test
    fun `los espacios de 1 2 2 4 y de la matriz nula`() {
        val e = exito(EspaciosFundamentales.de(m(listOf(1.0, 2.0), listOf(2.0, 4.0))))
        assertEquals(1, e.rango)
        val c = e.columna!!; val nul = e.nulo!!
        val s5 = sqrt(5.0)
        assertEquals(1.0 / s5, abs(c[0, 0]), 1e-14); assertEquals(2.0 / s5, abs(c[1, 0]), 1e-14)
        assertEquals(2.0 / s5, abs(nul[0, 0]), 1e-14); assertEquals(1.0 / s5, abs(nul[1, 0]), 1e-14)
        // Nul(A) ∝ (2, −1): signos opuestos
        assertTrue(nul[0, 0] * nul[1, 0] < 0.0)
        val z = exito(EspaciosFundamentales.de(Valor.Matriz(3, 2, DoubleArray(6))))
        assertEquals(0, z.rango)
        assertNull(z.columna); assertNull(z.fila)
        assertEquals(3, z.nuloIzquierdo!!.columnas); assertEquals(2, z.nulo!!.columnas)
        // la escala no cambia las dimensiones
        CasosDeEscala.paraCadaEscala { s ->
            assertEquals(1, exito(EspaciosFundamentales.de(m(listOf(s, 2 * s), listOf(2 * s, 4 * s)))).rango)
        }
    }

    // ---------- proyección ----------

    @Test
    fun `la proyeccion sobre el plano xy y sobre una recta`() {
        val plano = exito(Proyeccion.de(m(listOf(1.0, 0.0), listOf(0.0, 1.0), listOf(0.0, 0.0)), doubleArrayOf(1.0, 2.0, 3.0)))
        assertEquals(listOf(1.0, 2.0, 0.0), (0 until 3).map { plano.proyeccion[it] }.map { Math.round(it * 1e12) / 1e12 })
        assertEquals(3.0, plano.residuo[2], 1e-13)
        assertEquals(2, plano.rango)
        val recta = exito(Proyeccion.de(m(listOf(1.0), listOf(1.0)), doubleArrayOf(1.0, 0.0)))
        assertEquals(0.5, recta.proyeccion[0], 1e-14); assertEquals(0.5, recta.proyeccion[1], 1e-14)
        assertEquals(0.5, recta.p[0, 1], 1e-14)
    }

    @Test
    fun `P es simetrica e idempotente, b menos Pb es ortogonal a Col de A y Pb es el punto mas cercano`() {
        val azar = Rng(88L)
        repeat(30) { caso ->
            val m = 3 + azar.siguienteInt(6)
            val n = 1 + azar.siguienteInt(m - 1)
            val a = Generadores.aleatoria(m, n, azar.siguienteLong())
            val b = DoubleArray(m) { azar.siguienteDouble(-3.0, 3.0) }
            val r = exito(Proyeccion.de(a, b))
            val pp = mult(r.p, r.p)
            for (i in 0 until m) for (j in 0 until m) {
                assertEquals(r.p[i, j], pp[i][j], 1e-13, "caso $caso: P² = P")
                assertEquals(r.p[i, j], r.p[j, i], 1e-14, "caso $caso: Pᵀ = P")
            }
            for (j in 0 until n) assertEquals(0.0, (0 until m).sumOf { a[it, j] * r.residuo[it] }, 1e-12, "caso $caso: Aᵀ(b−Pb) = 0")
            // cualquier otro punto A·y de Col(A) está más lejos de b
            val y = DoubleArray(n) { azar.siguienteDouble(-2.0, 2.0) }
            val otro = DoubleArray(m) { i -> b[i] - (0 until n).sumOf { j -> a[i, j] * y[j] } }
            assertTrue(Normas.norma2(r.residuo.aArray()) <= Normas.norma2(otro) + 1e-12)
        }
        assertIs<ErrorNumerico.ProblemaIncompatible>(assertIs<Resultado.Fallo>(Proyeccion.de(m(listOf(1.0), listOf(2.0)), doubleArrayOf(1.0))).error)
    }

    // ---------- mínimos cuadrados de norma mínima ----------

    @Test
    fun `la recta de minimos cuadrados 0,7 mas 2,2 x y la solucion de norma minima de un sistema subdeterminado`() {
        val a = m(listOf(1.0, 0.0), listOf(1.0, 1.0), listOf(1.0, 2.0), listOf(1.0, 3.0))
        val r = exito(MinimaNorma.de(a, doubleArrayOf(1.0, 3.0, 4.0, 8.0)))
        assertEquals(0.7, r.x[0], 1e-13); assertEquals(2.2, r.x[1], 1e-13)
        assertEquals(2, r.rango)
        // [1 2 3]·x = 6: x = 6·(1,2,3)/14
        val s = exito(MinimaNorma.de(m(listOf(1.0, 2.0, 3.0)), doubleArrayOf(6.0)))
        assertEquals(6.0 / 14.0, s.x[0], 1e-14); assertEquals(12.0 / 14.0, s.x[1], 1e-14); assertEquals(18.0 / 14.0, s.x[2], 1e-14)
        assertEquals(0.0, s.residuo, 1e-13)
        // cualquier otra solución de x₁ + 2x₂ + 3x₃ = 6 tiene mayor norma: (6, 0, 0)
        assertTrue(s.normaX < Normas.norma2(doubleArrayOf(6.0, 0.0, 0.0)))
    }

    @Test
    fun `un sistema deficiente compatible o incompatible da la de norma minima y lo dice`() {
        val a = m(listOf(1.0, 1.0), listOf(1.0, 1.0))
        val compatible = assertIs<Resultado.Exito<SolucionMinimosCuadrados>>(MinimaNorma.de(a, doubleArrayOf(2.0, 2.0)))
        assertEquals(1.0, compatible.valor.x[0], 1e-14); assertEquals(1.0, compatible.valor.x[1], 1e-14)
        assertTrue(compatible.avisos.any { "compatible" in it.mensaje && "menor norma" in it.mensaje })
        val incompatible = assertIs<Resultado.Exito<SolucionMinimosCuadrados>>(MinimaNorma.de(a, doubleArrayOf(1.0, 3.0)))
        assertEquals(sqrt(2.0), incompatible.valor.residuo, 1e-13)
        assertTrue(incompatible.avisos.any { "incompatible" in it.mensaje })
        assertTrue(incompatible.comprobacion!!.superada)
        assertIs<ErrorNumerico.ParametroInvalido>(assertIs<Resultado.Fallo>(MinimaNorma.de(a, doubleArrayOf(Double.NaN, 1.0))).error)
    }

    @Test
    fun `la solucion de norma minima verifica las ecuaciones normales en matrices aleatorias de todas las formas`() {
        val azar = Rng(66L)
        repeat(40) { caso ->
            val m = 2 + azar.siguienteInt(8)
            val n = 2 + azar.siguienteInt(8)
            val a = Generadores.aleatoria(m, n, azar.siguienteLong())
            val b = DoubleArray(m) { azar.siguienteDouble(-2.0, 2.0) }
            val r = assertIs<Resultado.Exito<SolucionMinimosCuadrados>>(MinimaNorma.de(a, b), "caso $caso")
            assertTrue(r.comprobacion!!.superada, "caso $caso (${m}×$n)")
        }
    }

    // ---------- perturbación ----------

    @Test
    fun `la variacion real nunca supera la cota y esta tiene el orden de la condicion por epsilon`() {
        val a = m(listOf(1.0, 2.0), listOf(3.0, 4.0))
        val r = exito(Perturbacion.de(a, doubleArrayOf(1.0, 1.0), 1e-8, 7L))
        assertEquals(14.933034373659268, r.condicion, 1e-12)
        val cota = r.cota!!
        assertEquals(2.0 * 14.933034373659268 * 1e-8 / (1.0 - 14.933034373659268 * 1e-8), cota, 1e-13)
        assertTrue(r.cambioReal!! > 0.0 && r.cambioReal <= cota, "real ${r.cambioReal} frente a la cota $cota")
        // otra semilla da otra perturbación, la misma semilla la misma
        val r2 = exito(Perturbacion.de(a, doubleArrayOf(1.0, 1.0), 1e-8, 7L))
        assertEquals(r.cambioReal, r2.cambioReal)
        val r3 = exito(Perturbacion.de(a, doubleArrayOf(1.0, 1.0), 1e-8, 8L))
        assertTrue(r3.cambioReal != r.cambioReal)
        assertTrue(r3.cambioReal!! <= cota)
    }

    @Test
    fun `en 200 perturbaciones de matrices aleatorias la cota se cumple siempre`() {
        val azar = Rng(1717L)
        repeat(200) { caso ->
            val n = 2 + azar.siguienteInt(8)
            val a = Generadores.aleatoria(n, n, azar.siguienteLong())
            val b = DoubleArray(n) { azar.siguienteDouble(0.5, 2.0) }
            val res = Perturbacion.de(a, b, 1e-9, azar.siguienteLong())
            if (res is Resultado.Exito) {
                val v = res.valor
                if (v.cota != null && v.cambioReal != null) assertTrue(v.cambioReal <= v.cota * (1 + 1e-8), "caso $caso (n=$n, κ=${v.condicion}): ${v.cambioReal} > ${v.cota}")
            }
        }
    }

    @Test
    fun `una matriz mal condicionada deja sin cota y avisa, y los errores estan tipados`() {
        val r = assertIs<Resultado.Exito<AnalisisPerturbacion>>(Perturbacion.de(Generadores.hilbert(8), DoubleArray(8) { 1.0 }, 1e-8, 1L))
        assertNull(r.valor.cota, "κ·ε = ${r.valor.condicion * 1e-8} ≥ 1")
        assertTrue(r.avisos.any { "no se aplica" in it.mensaje })
        assertIs<ErrorNumerico.MatrizSingular>(assertIs<Resultado.Fallo>(Perturbacion.de(m(listOf(1.0, 2.0), listOf(2.0, 4.0)), doubleArrayOf(1.0, 1.0), 1e-8, 1L)).error)
        assertIs<ErrorNumerico.ParametroInvalido>(assertIs<Resultado.Fallo>(Perturbacion.de(m(listOf(1.0, 0.0), listOf(0.0, 1.0)), doubleArrayOf(0.0, 0.0), 1e-8, 1L)).error)
        assertIs<ErrorNumerico.ParametroInvalido>(assertIs<Resultado.Fallo>(Perturbacion.de(m(listOf(1.0, 0.0), listOf(0.0, 1.0)), doubleArrayOf(1.0, 1.0), 0.0, 1L)).error)
        assertIs<ErrorNumerico.ProblemaIncompatible>(assertIs<Resultado.Fallo>(Perturbacion.de(m(listOf(1.0, 0.0), listOf(0.0, 1.0)), doubleArrayOf(1.0), 1e-8, 1L)).error)
    }

    // ---------- comparar descomposiciones ----------

    @Test
    fun `las cinco descomposiciones de una SPD tienen residuo pequeno y una rectangular no admite LU ni Cholesky`() {
        val spd = exito(CompararDescomposiciones.de(Generadores.spd(6, 3L)))
        assertEquals(5, spd.comparacion.filas.size)
        assertTrue(spd.comparacion.filas.all { it.exito }, spd.comparacion.filas.map { it.mensaje }.toString())
        assertTrue(spd.comparacion.filas.all { (it.residuo ?: 1.0) < 1e-12 })
        assertNotNull(spd.comparacion.referencia)
        assertEquals(1, spd.salidas().size)
        val rect = assertIs<Resultado.Exito<ComparacionDescomposiciones>>(CompararDescomposiciones.de(Generadores.aleatoria(5, 3, 9L)))
        val ok = rect.valor.comparacion.filas.filter { it.exito }.map { it.metodo }
        assertEquals(listOf(MetodoId.MATRICES_QR, MetodoId.MATRICES_QR_PIVOTEO, MetodoId.MATRICES_SVD), ok)
        assertTrue(rect.avisos.any { "No se aplican" in it.mensaje && "LU" in it.mensaje && "CHOLESKY" in it.mensaje }, rect.avisos.toString())
        // una cuadrada no SPD: todo menos Cholesky
        val g = assertIs<Resultado.Exito<ComparacionDescomposiciones>>(CompararDescomposiciones.de(Generadores.aleatoria(4, 4, 2L)))
        assertEquals(4, g.valor.comparacion.filas.count { it.exito })
        assertTrue(!g.valor.comparacion.filas.first { it.metodo == MetodoId.MATRICES_CHOLESKY }.exito)
    }

    // ---------- estadísticas (mapa de calor y patrón de dispersión) ----------

    @Test
    fun `el patron de la tridiagonal, la identidad y una llena y el ruido de redondeo no cuenta como no nulo`() {
        val t = exito(Estadisticas.de(Generadores.tridiagonal(6, -1.0, 2.0, -1.0)))
        assertEquals(16L, t.noNulos); assertEquals(1, t.bandaInferior); assertEquals(1, t.bandaSuperior); assertTrue(t.simetrica)
        assertEquals(16.0 / 36.0, t.densidad, 1e-15)
        assertEquals(-1.0, t.minimo); assertEquals(2.0, t.maximo)
        val i = exito(Estadisticas.de(Generadores.identidad(5)))
        assertEquals(5L, i.noNulos); assertEquals(0, i.bandaInferior); assertEquals(0, i.bandaSuperior)
        val llena = exito(Estadisticas.de(Generadores.aleatoria(4, 5, 1L)))
        assertEquals(20L, llena.noNulos); assertTrue(!llena.simetrica)
        // un 1e-17 junto a un 1 es ruido de redondeo: nulo
        val ruido = exito(Estadisticas.de(m(listOf(1.0, 1e-17), listOf(1e-17, 1.0))))
        assertEquals(2L, ruido.noNulos)
        val tri = exito(Estadisticas.de(m(listOf(1.0, 2.0, 3.0), listOf(0.0, 4.0, 5.0), listOf(0.0, 0.0, 6.0))))
        assertEquals(0, tri.bandaInferior); assertEquals(2, tri.bandaSuperior)
    }
}
