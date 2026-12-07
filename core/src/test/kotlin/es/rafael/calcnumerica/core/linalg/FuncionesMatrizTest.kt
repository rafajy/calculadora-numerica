package es.rafael.calcnumerica.core.linalg

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.expr.Interprete
import java.util.Random
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * Fase 28D: sqrtm (Denman–Beavers escalada) y logm (escalado inverso y cuadrado). Referencias independientes: en las SPD, la descomposición espectral
 * de Jacobi (6C), V·f(Λ)·Vᵀ; en las demás, las identidades sqrtm(A)² = A, expm(logm(A)) = A y logm(expm(B)) = B, y los casos cerrados
 * (diagonal, rotación de 90°, bloque de Jordan).
 */
class FuncionesMatrizTest {
    private fun m(vararg filas: DoubleArray) = Valor.Matriz(filas.size, filas[0].size, filas.flatMap { it.toList() }.toDoubleArray())

    private fun dif(a: Valor.Matriz, b: Valor.Matriz): Double {
        var d = 0.0
        for (i in 0 until a.filas) for (j in 0 until a.columnas) d = max(d, abs(a[i, j] - b[i, j]))
        return d
    }

    private fun cerca(esperado: Valor.Matriz, real: Valor.Matriz, tol: Double, que: String) =
        assertTrue(dif(esperado, real) <= tol, "$que: diferencia ${dif(esperado, real)}, ${real.aArray().toList()}")

    private fun escala(a: Valor.Matriz): Double = (0 until a.filas).maxOf { i -> (0 until a.columnas).maxOf { j -> abs(a[i, j]) } }

    private fun producto(a: Valor.Matriz, b: Valor.Matriz) = MatrizDensa.producto(MatrizDensa.de(a), MatrizDensa.de(b)).aValor()

    private fun sqrtm(a: Valor.Matriz) = assertIs<Resultado.Exito<ResultadoFuncionMatriz>>(FuncionesMatriz.sqrtm(a)).also { assertEquals(MetodoId.MATRICES_SQRTM, it.metodo) }.valor.valor
    private fun logm(a: Valor.Matriz) = assertIs<Resultado.Exito<ResultadoFuncionMatriz>>(FuncionesMatriz.logm(a)).also { assertEquals(MetodoId.MATRICES_LOGM, it.metodo) }.valor.valor
    private fun expm(a: Valor.Matriz) = (Expm.de(a) as Resultado.Exito).valor.exponencial

    private fun aleatoria(r: Random, n: Int, desplazamiento: Double) = Valor.Matriz(n, n, DoubleArray(n * n) { k -> r.nextDouble() * 2 - 1 + if (k % (n + 1) == 0) desplazamiento else 0.0 })

    @Test
    fun `casos cerrados`() {
        cerca(m(doubleArrayOf(2.0, 0.0), doubleArrayOf(0.0, 3.0)), sqrtm(m(doubleArrayOf(4.0, 0.0), doubleArrayOf(0.0, 9.0))), 1e-15, "sqrtm")
        cerca(m(doubleArrayOf(ln(4.0), 0.0), doubleArrayOf(0.0, ln(9.0))), logm(m(doubleArrayOf(4.0, 0.0), doubleArrayOf(0.0, 9.0))), 1e-15, "logm")
        // la rotación de 90°: su raíz es la de 45° y su logaritmo, el generador (π/2)·[[0, −1], [1, 0]]
        val giro = m(doubleArrayOf(0.0, -1.0), doubleArrayOf(1.0, 0.0))
        val h = sqrt(0.5)
        cerca(m(doubleArrayOf(h, -h), doubleArrayOf(h, h)), sqrtm(giro), 1e-15, "sqrtm")
        cerca(m(doubleArrayOf(0.0, -PI / 2), doubleArrayOf(PI / 2, 0.0)), logm(giro), 1e-14, "logm")
        // un bloque de Jordan (no diagonalizable): √J = [[1, ½], [0, 1]], log J = [[0, 1], [0, 0]]
        val jordan = m(doubleArrayOf(1.0, 1.0), doubleArrayOf(0.0, 1.0))
        cerca(m(doubleArrayOf(1.0, 0.5), doubleArrayOf(0.0, 1.0)), sqrtm(jordan), 1e-15, "sqrtm")
        cerca(m(doubleArrayOf(0.0, 1.0), doubleArrayOf(0.0, 0.0)), logm(jordan), 1e-15, "logm")
    }

    @Test
    fun `SPD por sus identidades y simetricas`() {
        val r = Random(28_004L)
        for (n in 2..10) {
            val b = aleatoria(r, n, 0.0)
            val a = producto(b, Valor.Matriz(n, n, DoubleArray(n * n) { k -> b[k % n, k / n] })) // B·Bᵀ
            val spd = Valor.Matriz(n, n, DoubleArray(n * n) { k -> a.aArray()[k] + if (k % (n + 1) == 0) 0.5 else 0.0 })
            // las SPD van por la descomposición espectral: se comprueban con las identidades y con la simetría exacta
            val x = sqrtm(spd)
            assertTrue(dif(producto(x, x), spd) <= 1e-13 * escala(spd), "sqrtm² n = $n: ${dif(producto(x, x), spd)}")
            for (i in 0 until n) for (j in 0 until n) assertEquals(x[i, j], x[j, i])
            val l = logm(spd)
            assertTrue(dif(expm(l), spd) <= 1e-12 * escala(spd), "expm(logm) n = $n: ${dif(expm(l), spd)}")
            // la iteración (con una perturbación antisimétrica diminuta que la saca de la rama simétrica) da lo mismo
            val casi = Valor.Matriz(n, n, DoubleArray(n * n) { k -> spd.aArray()[k] + if (k / n < k % n) 1e-12 else if (k / n > k % n) -1e-12 else 0.0 })
            assertTrue(dif(sqrtm(casi), x) <= 1e-11 * escala(x), "sqrtm por Denman–Beavers n = $n: ${dif(sqrtm(casi), x)}")
        }
    }

    @Test
    fun `no simetricas por sus identidades`() {
        val r = Random(28_040L)
        for (n in listOf(2, 3, 5, 8, 12)) {
            val a = aleatoria(r, n, n.toDouble()) // Gershgorin: valores propios con parte real > 0
            val x = sqrtm(a)
            assertTrue(dif(producto(x, x), a) <= 1e-13 * escala(a), "sqrtm² n = $n")
            val l = logm(a)
            assertTrue(dif(expm(l), a) <= 1e-12 * escala(a), "expm(logm) n = $n: ${dif(expm(l), a)}")
            val b = Valor.Matriz(n, n, DoubleArray(n * n) { (r.nextDouble() * 2 - 1) / n }) // ‖B‖ < 1: espectro con |Im| < π
            assertTrue(dif(logm(expm(b)), b) <= 1e-13, "logm(expm(B)) n = $n")
            assertTrue(FuncionesMatriz.sqrtm(a).let { (it as Resultado.Exito).comprobacion!!.superada })
            assertTrue(FuncionesMatriz.logm(a).let { (it as Resultado.Exito).comprobacion!!.superada })
        }
    }

    @Test
    fun `escala 1e-8 y 1e8`() {
        val a = aleatoria(Random(7L), 4, 4.0)
        val x = sqrtm(a)
        val l = logm(a)
        for (c in listOf(1e-8, 1e8)) {
            val ca = Valor.Matriz(4, 4, DoubleArray(16) { c * a.aArray()[it] })
            val xc = sqrtm(ca)
            assertTrue(dif(Valor.Matriz(4, 4, DoubleArray(16) { sqrt(c) * x.aArray()[it] }), xc) <= 1e-13 * sqrt(c) * escala(x), "sqrtm(c·A), c = $c")
            val lc = logm(ca)
            assertTrue(dif(Valor.Matriz(4, 4, DoubleArray(16) { l.aArray()[it] + if (it % 5 == 0) ln(c) else 0.0 }), lc) <= 1e-12 * max(1.0, abs(ln(c))), "logm(c·A), c = $c")
        }
    }

    @Test
    fun `sin funcion principal real da error tipado`() {
        val negativa = m(doubleArrayOf(-1.0, 0.0), doubleArrayOf(0.0, 4.0))
        assertIs<ErrorNumerico.ProblemaIncompatible>((FuncionesMatriz.sqrtm(negativa) as Resultado.Fallo).error)
        assertIs<ErrorNumerico.ProblemaIncompatible>((FuncionesMatriz.logm(negativa) as Resultado.Fallo).error)
        val singular = m(doubleArrayOf(1.0, 2.0), doubleArrayOf(2.0, 4.0))
        assertIs<ErrorNumerico.MatrizSingular>((FuncionesMatriz.sqrtm(singular) as Resultado.Fallo).error)
        assertIs<Resultado.Fallo>(FuncionesMatriz.logm(Valor.Matriz(2, 3, DoubleArray(6) { 1.0 })))
    }

    @Test
    fun `en la calculadora`() {
        val i = Interprete()
        fun matriz(t: String) = (i.ejecutar(t) as Resultado.Exito).valor as Valor.Matriz
        assertTrue(dif(m(doubleArrayOf(2.0, 0.0), doubleArrayOf(0.0, 3.0)), matriz("sqrtm([[4, 0], [0, 9]])")) <= 1e-15)
        assertTrue(dif(m(doubleArrayOf(1.0, 0.0), doubleArrayOf(0.0, 2.0)), matriz("A = [[2, 1], [0, 3]]; expm(logm([[1, 0], [0, 2]]))")) <= 1e-14)
        assertTrue(dif(matriz("A"), matriz("sqrtm(A)^2")) <= 1e-14)
        val e = i.ejecutar("logm([[-1, 0], [0, 1]])")
        assertTrue("negativo" in (e as Resultado.Fallo).error.mensaje, e.error.mensaje)
    }
}
