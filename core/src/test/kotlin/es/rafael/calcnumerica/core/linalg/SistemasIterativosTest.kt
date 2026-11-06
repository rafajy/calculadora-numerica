package es.rafael.calcnumerica.core.linalg

import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Rng
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.testutil.CasosDeEscala
import es.rafael.calcnumerica.core.testutil.ReferenciasMatrices
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** Jacobi, Gauss-Seidel, SOR (con barrido de ω) y gradiente conjugado (SPEC §10). */
class SistemasIterativosTest {
    private fun <V : ConSalidas> exito(r: Resultado<V>): Resultado.Exito<V> = assertIs<Resultado.Exito<V>>(r, r.toString())

    private fun fallo(r: Resultado<*>): ErrorNumerico = assertIs<Resultado.Fallo>(r, r.toString()).error

    private fun m(vararg filas: DoubleArray) = Valor.Matriz(filas.size, filas[0].size, filas.flatMap { it.toList() }.toDoubleArray())

    private fun a(nombre: String): Valor.Matriz = m(*ReferenciasMatrices.SISTEMAS_A.getValue(nombre))

    private val dominanteA get() = a("dominante4")
    private val dominanteB get() = ReferenciasMatrices.SISTEMAS_B.getValue("dominante4")
    private val dominanteX get() = ReferenciasMatrices.SISTEMAS_X.getValue("dominante4")

    private fun escalada(a: Valor.Matriz, s: Double) = Valor.Matriz(a.filas, a.columnas, a.aArray().map { it * s }.toDoubleArray())

    private fun errorRelativo(x: DoubleArray, ref: DoubleArray): Double {
        var d = 0.0
        var n = 0.0
        for (i in x.indices) { d = max(d, abs(x[i] - ref[i])); n = max(n, abs(ref[i])) }
        return d / n
    }

    /** El error hacia atrás ‖b − A·x‖∞ / (‖A‖∞‖x‖∞ + ‖b‖∞) calculado aparte, sin fiarse del método. */
    private fun etaAtras(a: Valor.Matriz, x: DoubleArray, b: DoubleArray): Double {
        var r = 0.0
        var an = 0.0
        for (i in 0 until a.filas) {
            var s = b[i]
            var fila = 0.0
            for (j in 0 until a.columnas) { s -= a[i, j] * x[j]; fila += abs(a[i, j]) }
            r = max(r, abs(s)); an = max(an, fila)
        }
        return r / (an * x.maxOf { abs(it) } + b.maxOf { abs(it) })
    }

    private val poisson = { n: Int -> Generadores.tridiagonal(n, -1.0, 2.0, -1.0) }

    // ---------- Jacobi, Gauss-Seidel y SOR ----------

    @Test
    fun `con dominancia diagonal los tres convergen a la solucion de mpmath y traen traza, criterio y radio espectral`() {
        val jac = exito(Jacobi.resolver(dominanteA, dominanteB))
        val gs = exito(GaussSeidel.resolver(dominanteA, dominanteB))
        val sor = exito(SOR.resolver(dominanteA, dominanteB, 1.1))
        for ((r, id) in listOf(jac to MetodoId.SISTEMAS_JACOBI, gs to MetodoId.SISTEMAS_GAUSS_SEIDEL, sor to MetodoId.SISTEMAS_SOR)) {
            assertEquals(id, r.metodo)
            assertTrue(errorRelativo(r.valor.x.aArray(), dominanteX) < 1e-8, "$id: ${r.valor.x.aArray().toList()}")
            assertIs<CriterioParada.ResiduoPequeno>(r.criterioParada)
            assertTrue(r.iteraciones in 1..200, "$id: ${r.iteraciones}")
            assertEquals(r.iteraciones, assertNotNull(r.traza).filas.last()[0].toInt())
            assertTrue(etaAtras(dominanteA, r.valor.x.aArray(), dominanteB) <= 1e-10 * 1.0000001, "el residuo verdadero cumple la tolerancia")
            assertTrue(r.comprobacion!!.superada)
        }
        assertTrue(gs.iteraciones <= jac.iteraciones, "Gauss-Seidel no necesita más pasos que Jacobi aquí: ${gs.iteraciones} frente a ${jac.iteraciones}")
        val rJ = assertNotNull(jac.valor.radioEspectral)
        val rGS = assertNotNull(gs.valor.radioEspectral)
        assertTrue(rJ < 1.0 && rGS < rJ, "ρ(T_GS) = ρ(T_J)² en consistentemente ordenadas; en general menor")
    }

    @Test
    fun `SOR con omega 1 es Gauss-Seidel paso por paso`() {
        val gs = exito(GaussSeidel.resolver(dominanteA, dominanteB))
        val sor = exito(SOR.resolver(dominanteA, dominanteB, 1.0))
        assertEquals(gs.iteraciones, sor.iteraciones)
        assertEquals(gs.valor.x.aArray().toList(), sor.valor.x.aArray().toList())
    }

    @Test
    fun `con el omega optimo SOR necesita mucho menos que Gauss-Seidel en Poisson 1D`() {
        val n = 20
        val a = poisson(n)
        val b = DoubleArray(n) { 1.0 }
        val opciones = OpcionesIterativas(tolerancia = 1e-8, maxIteraciones = 5000)
        val gs = exito(GaussSeidel.resolver(a, b, opciones)).iteraciones
        val omegaOpt = 2.0 / (1.0 + sin(PI / (n + 1)))
        val sor = exito(SOR.resolver(a, b, omegaOpt, opciones)).iteraciones
        assertTrue(sor * 4 < gs, "SOR($omegaOpt): $sor frente a Gauss-Seidel: $gs")
    }

    @Test
    fun `Jacobi en un sistema que no domina diverge y es un fallo con el radio espectral, nunca un resultado`() {
        val r = Jacobi.resolver(m(doubleArrayOf(1.0, 2.0), doubleArrayOf(2.0, 1.0)), doubleArrayOf(3.0, 3.0))
        val e = fallo(r)
        assertIs<ErrorNumerico.NoConverge>(e)
        assertTrue("diverge" in e.mensaje && "ρ" in e.mensaje, e.mensaje)
    }

    @Test
    fun `agotar las iteraciones es un fallo con la mejor aproximacion como parcial`() {
        val r = GaussSeidel.resolver(poisson(20), DoubleArray(20) { 1.0 }, OpcionesIterativas(maxIteraciones = 3))
        val e = fallo(r)
        assertIs<ErrorNumerico.NoConverge>(e)
        assertEquals(3, e.maxIteraciones)
        assertNotNull((r as Resultado.Fallo).mejorParcial)
    }

    @Test
    fun `una diagonal nula es una ruptura del metodo y los parametros mal puestos son errores tipados`() {
        val ceroDiag = m(doubleArrayOf(0.0, 1.0), doubleArrayOf(1.0, 0.0))
        for (r in listOf(Jacobi.resolver(ceroDiag, doubleArrayOf(1.0, 1.0)), GaussSeidel.resolver(ceroDiag, doubleArrayOf(1.0, 1.0)), SOR.resolver(ceroDiag, doubleArrayOf(1.0, 1.0), 1.2))) {
            assertIs<ErrorNumerico.RupturaMetodo>(fallo(r))
        }
        for (w in listOf(0.0, 2.0, 2.5, -0.3, Double.NaN)) assertIs<ErrorNumerico.ParametroInvalido>(fallo(SOR.resolver(dominanteA, dominanteB, w)), "ω = $w")
        for (t in listOf(0.0, -1e-3, 1.0, 1e-17, Double.NaN)) assertIs<ErrorNumerico.ParametroInvalido>(fallo(Jacobi.resolver(dominanteA, dominanteB, OpcionesIterativas(tolerancia = t))), "tol = $t")
        assertIs<ErrorNumerico.ParametroInvalido>(fallo(Jacobi.resolver(dominanteA, dominanteB, OpcionesIterativas(maxIteraciones = 0))))
        assertIs<ErrorNumerico.ProblemaIncompatible>(fallo(Jacobi.resolver(dominanteA, dominanteB, OpcionesIterativas(x0 = doubleArrayOf(1.0)))))
        assertIs<ErrorNumerico.ProblemaIncompatible>(fallo(Jacobi.resolver(dominanteA, doubleArrayOf(1.0, 2.0))))
        assertIs<ErrorNumerico.ProblemaIncompatible>(fallo(Jacobi.resolver(a("ajuste6x3"), DoubleArray(6) { 1.0 })))
    }

    @Test
    fun `b nulo da x nulo exacto, y empezar en la solucion termina enseguida`() {
        val cero = exito(GaussSeidel.resolver(dominanteA, DoubleArray(4)))
        assertEquals(0, cero.iteraciones)
        assertTrue(cero.valor.x.aArray().all { it == 0.0 })
        assertEquals(CriterioParada.Exacto, cero.criterioParada)
        val exacto = exito(GaussSeidel.resolver(dominanteA, dominanteB, OpcionesIterativas(x0 = dominanteX)))
        assertTrue(exacto.iteraciones <= 1, "iteraciones = ${exacto.iteraciones}")
    }

    @Test
    fun `el numero de pasos no depende de la escala de A y b y x se escala con b`() {
        val base = exito(GaussSeidel.resolver(dominanteA, dominanteB)).iteraciones
        CasosDeEscala.paraCadaEscala { s ->
            val r = exito(GaussSeidel.resolver(escalada(dominanteA, s), dominanteB.map { it * s }.toDoubleArray()))
            assertTrue(abs(r.iteraciones - base) <= 1, "escala $s: ${r.iteraciones} frente a $base")
            assertTrue(errorRelativo(r.valor.x.aArray(), dominanteX) < 1e-8)
            val rb = exito(GaussSeidel.resolver(dominanteA, dominanteB.map { it * s }.toDoubleArray()))
            assertTrue(errorRelativo(rb.valor.x.aArray(), dominanteX.map { it * s }.toDoubleArray()) < 1e-8, "solo b a escala $s")
        }
    }

    @Test
    fun `el residuo verdadero cumple la tolerancia en cincuenta sistemas dominantes aleatorios`() {
        val rng = Rng(11L)
        repeat(50) { k ->
            val n = 3 + rng.siguienteInt(8)
            val base = Generadores.aleatoria(n, n, 500L + k)
            val a = Valor.Matriz(n, n, DoubleArray(n * n) { i -> if (i / n == i % n) 2.0 * n else base[i / n, i % n] })
            val b = DoubleArray(n) { rng.siguienteDouble(-3.0, 3.0) }
            for (r in listOf(Jacobi.resolver(a, b), GaussSeidel.resolver(a, b), SOR.resolver(a, b, 1.05))) {
                val x = exito(r).valor.x.aArray()
                assertTrue(etaAtras(a, x, b) <= 1e-10 * 1.001, "n=$n η=${etaAtras(a, x, b)}")
            }
        }
    }

    // ---------- barrido de ω ----------

    @Test
    fun `el barrido de omega encuentra el optimo cerca de la formula de Young en Poisson 1D`() {
        val n = 10
        val barrido = exito(SOR.barrido(poisson(n), DoubleArray(n) { 1.0 }, OpcionesIterativas(tolerancia = 1e-8, maxIteraciones = 2000))).valor
        val young = 2.0 / (1.0 + sin(PI / (n + 1)))
        assertEquals(young, barrido.omegaTeorico!!, 1e-6, "Young: ω = 2/(1 + √(1 − ρ_J²)) con ρ_J = cos(π/(n+1))")
        assertTrue(abs(barrido.mejorOmega - young) <= 0.1, "mejor ω = ${barrido.mejorOmega} frente a $young")
        val tabla = barrido.salidas().first { it.valor is Valor.Tabla }.valor as Valor.Tabla
        assertEquals(listOf("ω", "iteraciones", "error hacia atrás", "convergió"), tabla.columnas)
        val en1 = barrido.iteracionesEn(1.0)!!
        assertTrue(barrido.mejorIteraciones * 3 < en1, "el óptimo ${barrido.mejorIteraciones} frente a Gauss-Seidel $en1")
    }

    @Test
    fun `si ningun omega converge el barrido es un fallo`() {
        val e = fallo(SOR.barrido(m(doubleArrayOf(1.0, 3.0), doubleArrayOf(3.0, 1.0)), doubleArrayOf(1.0, 1.0)))
        assertIs<ErrorNumerico.NoConverge>(e)
    }

    // ---------- gradiente conjugado ----------

    @Test
    fun `CG resuelve una SPD en como mucho n pasos aproximadamente y coincide con Cholesky`() {
        val rng = Rng(3L)
        repeat(20) { k ->
            val n = 3 + rng.siguienteInt(7)
            val a = Generadores.spd(n, 40L + k)
            val b = DoubleArray(n) { rng.siguienteDouble(-2.0, 2.0) }
            val r = exito(GradienteConjugado.resolver(a, b))
            assertTrue(r.iteraciones <= 3 * n, "n=$n: ${r.iteraciones} iteraciones")
            val ref = exito(SistemasLineales.lu(a, b)).valor.x.aArray()
            assertTrue(errorRelativo(r.valor.x.aArray(), ref) < 1e-6, "n=$n")
            assertTrue(etaAtras(a, r.valor.x.aArray(), b) <= 1e-10 * 1.001)
            assertEquals(MetodoId.SISTEMAS_GRADIENTE_CONJUGADO, r.metodo)
        }
    }

    @Test
    fun `CG exige una matriz simetrica definida positiva y lo dice`() {
        for (no in listOf(m(doubleArrayOf(1.0, 2.0), doubleArrayOf(3.0, 4.0)), m(doubleArrayOf(1.0, 2.0), doubleArrayOf(2.0, 1.0)), m(doubleArrayOf(1.0, 1.0), doubleArrayOf(1.0, 1.0)))) {
            assertIs<ErrorNumerico.NoSPD>(fallo(GradienteConjugado.resolver(no, doubleArrayOf(1.0, 1.0))), no.aArray().toList().toString())
        }
    }

    @Test
    fun `CG en la identidad acaba en un paso, con b nulo da cero y es invariante de escala`() {
        assertEquals(1, exito(GradienteConjugado.resolver(Generadores.identidad(4), doubleArrayOf(1.0, 2.0, 3.0, 4.0))).iteraciones)
        assertEquals(0, exito(GradienteConjugado.resolver(poisson(5), DoubleArray(5))).iteraciones)
        val a = poisson(6)
        val b = ReferenciasMatrices.SISTEMAS_B.getValue("tridiagonal6")
        val ref = ReferenciasMatrices.SISTEMAS_X.getValue("tridiagonal6")
        CasosDeEscala.paraCadaEscala { s ->
            val r = exito(GradienteConjugado.resolver(escalada(a, s), b.map { it * s }.toDoubleArray()))
            assertTrue(errorRelativo(r.valor.x.aArray(), ref) < 1e-6, "escala $s")
        }
    }

    @Test
    fun `en una SPD muy mal condicionada CG o cumple el residuo verdadero o falla, pero no inventa`() {
        val h = Generadores.hilbert(8)
        val b = DoubleArray(8) { i -> (0 until 8).sumOf { j -> h[i, j] } }
        when (val r = GradienteConjugado.resolver(h, b, OpcionesIterativas(maxIteraciones = 500))) {
            is Resultado.Exito -> assertTrue(etaAtras(h, r.valor.x.aArray(), b) <= 1e-10 * 1.001, "residuo verdadero")
            is Resultado.Fallo -> assertTrue(r.error is ErrorNumerico.NoConverge || r.error is ErrorNumerico.RupturaMetodo, r.error.mensaje)
        }
    }

    @Test
    fun `x0 de otro tamano en CG es un error y el punto inicial se respeta`() {
        assertIs<ErrorNumerico.ProblemaIncompatible>(fallo(GradienteConjugado.resolver(poisson(3), DoubleArray(3) { 1.0 }, OpcionesIterativas(x0 = DoubleArray(2)))))
        val a = poisson(6)
        val ref = ReferenciasMatrices.SISTEMAS_X.getValue("tridiagonal6")
        val r = exito(GradienteConjugado.resolver(a, ReferenciasMatrices.SISTEMAS_B.getValue("tridiagonal6"), OpcionesIterativas(x0 = ref)))
        assertTrue(r.iteraciones <= 1, "empezando en la solución: ${r.iteraciones}")
    }
}
