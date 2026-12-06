package es.rafael.calcnumerica.nativa.ui.matrices

import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.Nivel
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.nativa.dominio.Modulo
import es.rafael.calcnumerica.nativa.dominio.Niveles
import es.rafael.calcnumerica.nativa.sesion.SesionCalculo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Before
import org.junit.Test
import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * Los ejemplos de Matrices, Sistemas y Álgebra + (pedido tras la prueba de uniformidad: al menos cinco en cada módulo). Cada uno se calcula y,
 * cuando el valor se conoce, se compara con su referencia (los libros citados en cada línea).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class EjemplosMatricesTest {
    @Before
    fun antes() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun despues() = Dispatchers.resetMain()

    private val modulos = mapOf(
        Modulo.MATRICES to METODOS_MATRICES_PUBLICOS,
        Modulo.SISTEMAS to METODOS_SISTEMAS_PUBLICOS,
        Modulo.ALGEBRA_MAS to METODOS_ALGEBRA_MAS_PUBLICOS,
    )

    private fun salidas(s: SalidaMatrices, ej: EjemploMatrices): List<es.rafael.calcnumerica.core.common.Salida> {
        val t = assertIs<SalidaMatrices.Terminada>(s, "$ej")
        return assertIs<Resultado.Exito<ConSalidas>>(t.resultado, "$ej: ${t.resultado}").valor.salidas()
    }

    private fun calcular(ej: EjemploMatrices): List<es.rafael.calcnumerica.core.common.Salida> = runBlocking {
        val vm = MatricesViewModel(SesionCalculo())
        vm.ejemplo(ej)
        assertEquals(ej.operacion, vm.estado.value.entrada.operacion, "$ej")
        assertIs<SalidaMatrices.Nada>(vm.estado.value.salida, "$ej: por omisión el ejemplo solo rellena")
        vm.calcular()
        salidas(withTimeout(60_000) { vm.estado.first { !it.enCurso && it.salida != SalidaMatrices.Nada }.salida }, ej)
    }

    private fun casi(a: DoubleArray, b: DoubleArray, tol: Double) = a.size == b.size && a.indices.all { abs(a[it] - b[it]) <= tol * (1 + abs(b[it])) }

    private fun vectores(s: List<es.rafael.calcnumerica.core.common.Salida>) = s.mapNotNull { (it.valor as? Valor.Vector)?.let { v -> DoubleArray(v.tamano) { k -> v[k] } } }

    private fun matrices(s: List<es.rafael.calcnumerica.core.common.Salida>) = s.mapNotNull { (it.valor as? Valor.Matriz)?.let { m -> DoubleArray(m.filas * m.columnas) { k -> m[k / m.columnas, k % m.columnas] } } }

    private fun escalares(s: List<es.rafael.calcnumerica.core.common.Salida>) = s.mapNotNull { (it.valor as? Valor.Escalar)?.valor }

    /** Algún vector del resultado vale [esperado] (ordenado, si [ordenar]: los valores propios). */
    private fun hayVector(ej: EjemploMatrices, esperado: DoubleArray, ordenar: Boolean = false) {
        val s = calcular(ej)
        assertTrue(vectores(s).any { casi(if (ordenar) it.sortedArray() else it, esperado, 1e-9) }, "$ej: ${vectores(s).map { it.toList() }}")
    }

    private fun hayMatriz(ej: EjemploMatrices, vararg esperado: Double) {
        val s = calcular(ej)
        assertTrue(matrices(s).any { casi(it, esperado, 1e-12) }, "$ej: ${matrices(s).map { it.toList() }}")
    }

    @Test
    fun `cada modulo tiene al menos cinco ejemplos en todos los niveles en que se ve, y de sus operaciones`() {
        for ((m, operaciones) in modulos) {
            val propios = EjemploMatrices.de(m)
            for (ej in propios) assertTrue(ej.operacion in operaciones, "$ej no es una operación de $m")
            for (nivel in Nivel.entries.filter { Niveles.ve(it, m) }) {
                val vistos = propios.filter { Niveles.ve(nivel, it.operacion) }
                assertTrue(vistos.size >= 5, "$m en $nivel: solo ${vistos.size} ejemplos")
            }
        }
        assertEquals(EjemploMatrices.entries.size, EjemploMatrices.entries.map { it.etiqueta }.toSet().size)
    }

    @Test
    fun `todos los ejemplos se calculan sin error`() {
        for (ej in EjemploMatrices.entries) calcular(ej)
    }

    @Test
    fun `los ejemplos de Matrices dan sus valores de referencia`() {
        // Kreyszig, Advanced Engineering Mathematics, §7.7: det [[6,1,1],[4,−2,5],[2,8,7]] = −306
        assertEquals(-306.0, escalares(calcular(EjemploMatrices.DETERMINANTE)).first(), 1e-12)
        // la inversa de [[4,7],[2,6]] es (1/10)·[[6,−7],[−2,4]]
        hayMatriz(EjemploMatrices.INVERSA, 0.6, -0.7, -0.2, 0.4)
        hayMatriz(EjemploMatrices.PRODUCTO, 58.0, 64.0, 139.0, 154.0)
        // [[1,1],[1,0]]¹⁰ = [[F₁₁, F₁₀],[F₁₀, F₉]]
        hayMatriz(EjemploMatrices.FIBONACCI, 89.0, 55.0, 55.0, 34.0)
        // la tridiagonal (−1, 2, −1) de orden 3 tiene valores propios 2 − √2, 2 y 2 + √2 (Strang, Linear Algebra, §6.4)
        hayVector(EjemploMatrices.AUTOVALORES, doubleArrayOf(2 - sqrt(2.0), 2.0, 2 + sqrt(2.0)), ordenar = true)
        // Cholesky de [[4,12,−16],[12,37,−43],[−16,−43,98]]: L = [[2,0,0],[6,1,0],[−8,5,3]]
        hayMatriz(EjemploMatrices.CHOLESKY, 2.0, 0.0, 0.0, 6.0, 1.0, 0.0, -8.0, 5.0, 3.0)
        // κ₁ de la matriz de Hilbert de orden 4: 28 375 (Higham, Accuracy and Stability, §28.1)
        assertEquals(28375.0, escalares(calcular(EjemploMatrices.HILBERT)).first(), 28375.0 * 1e-9)
    }

    @Test
    fun `los ejemplos de Sistemas dan su solucion`() {
        hayVector(EjemploMatrices.TRES_INCOGNITAS, doubleArrayOf(2.0, 3.0, -1.0))
        // la recta de mínimos cuadrados por (1,6), (2,5), (3,7), (4,10): y = 3,5 + 1,4·x
        hayVector(EjemploMatrices.RECTA, doubleArrayOf(3.5, 1.4))
        // Burden y Faires, Numerical Analysis, §7.3, ejemplo 1: x = (1, 2, −1, 1)
        hayVector(EjemploMatrices.JACOBI, doubleArrayOf(1.0, 2.0, -1.0, 1.0))
        hayVector(EjemploMatrices.GAUSS_SEIDEL, doubleArrayOf(1.0, 2.0, 3.0))
        // el ejemplo del gradiente conjugado de [[4,1],[1,3]]·x = (1, 2): x = (1/11, 7/11)
        hayVector(EjemploMatrices.GRADIENTE, doubleArrayOf(1.0 / 11, 7.0 / 11))
        // las corrientes del circuito: I₁ = I₂ + I₃, 2·I₁ + 3·I₂ = 12, 3·I₂ = 6·I₃ → (3, 2, 1) A
        hayVector(EjemploMatrices.CIRCUITO, doubleArrayOf(3.0, 2.0, 1.0))
        // la parábola por (1, 2), (2, 3), (3, 6): y = 3 − 2x + x²
        hayVector(EjemploMatrices.PARABOLA, doubleArrayOf(3.0, -2.0, 1.0))
        calcular(EjemploMatrices.RECOMENDAR)
        // Lay, Linear Algebra, §2.6: producción (6100/27, 3200/27, 700/9)
        hayVector(EjemploMatrices.LEONTIEF, doubleArrayOf(6100.0 / 27, 3200.0 / 27, 700.0 / 9))
    }

    @Test
    fun `los ejemplos de Algebra mas dan sus valores de referencia`() {
        // Strang, Linear Algebra, §4.2: la proyección de (6, 0, 0) sobre las columnas de [[1,0],[1,1],[1,2]] es (5, 2, −1)
        hayVector(EjemploMatrices.PROYECCION, doubleArrayOf(5.0, 2.0, -1.0))
        // la solución de norma mínima de x + 2y + 3z = 14 es (1, 2, 3)
        hayVector(EjemploMatrices.MINIMA_NORMA, doubleArrayOf(1.0, 2.0, 3.0))
        // [[1,2,3],[4,5,6],[7,8,9]] tiene rango 2
        assertTrue(calcular(EjemploMatrices.ESPACIOS).any { it.nombre.contains("rango") && (it.valor as? Valor.Escalar)?.valor == 2.0 })
    }
}
